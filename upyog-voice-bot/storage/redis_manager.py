import os
import time
import redis
import json
import logging
import fnmatch
from typing import Optional
from dotenv import load_dotenv

# Load environment variables
load_dotenv(override=True)

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] [%(name)s:%(lineno)d] %(message)s"
)
logger = logging.getLogger(__name__)

# Redis Configuration with support for UPYOG / Spring / Kubernetes environment variables
REDIS_URL = os.getenv("REDIS_URL") or os.getenv("SPRING_REDIS_URL")

def _resolve_redis_host() -> str:
    # 1. Environment variables
    env_vars = [
        "REDIS_HOST",
        "SPRING_REDIS_HOST",
        "redis.backbone",
        "REDIS_BACKBONE",
        "REDIS_BACKBONE_HOST",
        "REDIS_SERVICE_HOST",
        "EGOV_REDIS_HOST",
        "CACHE_REDIS_HOST",
    ]
    for v in env_vars:
        val = os.getenv(v)
        if val and val.strip():
            return val.strip()

    # 2. Check if 'redis.backbone' or 'redis' is resolvable via environment DNS / /etc/hosts
    for candidate in ["redis.backbone", "redis", "redis-master", "redis.egov"]:
        try:
            import socket
            socket.gethostbyname(candidate)
            logger.info(f"[Redis] Successfully resolved backbone host '{candidate}' via DNS")
            return candidate
        except Exception:
            pass

    # 3. Default to localhost for local development
    return "127.0.0.1"

REDIS_HOST = _resolve_redis_host()
REDIS_PORT = int(
    os.getenv("REDIS_PORT") or 
    os.getenv("SPRING_REDIS_PORT") or 
    os.getenv("REDIS_SERVICE_PORT") or 
    6379
)
REDIS_PASSWORD = os.getenv("REDIS_PASSWORD") or os.getenv("SPRING_REDIS_PASSWORD") or None
REDIS_DB = int(os.getenv("REDIS_DB", 0))


class ResilientRedisClient:
    """
    Transparent Redis client proxy with high-speed in-memory fallback.
    - Connects to Redis using environment variables (or local default).
    - If Redis is unavailable or disconnected, operates smoothly using in-memory store
      without throwing unhandled ConnectionRefused errors or breaking workflows.
    """
    def __init__(self):
        self._memory_store = {}
        self._memory_expiry = {}
        self._redis = None
        self._is_connected = False
        self._last_connect_attempt = 0
        self._init_redis()

    # =========================================================================
    # Redis Protocol & Client Version Compatibility Layer
    # =========================================================================
    # PURPOSE & NEED:
    #   Ensures stable connectivity across heterogeneous environments where either
    #   the Redis server version (Redis <6.0 vs. Redis >=6.0) or the installed
    #   Python 'redis' library version (redis-py <4.2 vs. redis-py >=5.0) varies.
    #
    # WHY TWO VERSIONS ARE HANDLED:
    #   1. Protocol Level (RESP2 vs. RESP3):
    #      Modern redis-py clients negotiate RESP3 by default. However, legacy
    #      Redis servers (<6.0) and certain Redis proxies (e.g., Twemproxy, Envoy)
    #      only support RESP2. Explicitly specifying protocol=2 guarantees
    #      downward compatibility.
    #   2. Client Library Level (redis-py API Differences):
    #      The 'protocol' parameter was only introduced in newer redis-py releases.
    #      Older redis-py versions (<4.2) do not accept 'protocol' in their
    #      constructors and raise a TypeError (though they run RESP2 natively).
    #
    # HOW IT WORKS:
    #   - Step 1 (Primary): Attempt connection with explicit 'protocol=2' (RESP2).
    #   - Step 2 (Fallback): If a TypeError is encountered (indicating an older
    #     redis-py installation), retry connection omitting the 'protocol' argument,
    #     safely defaulting to the library's built-in RESP2 behavior.
    # =========================================================================
    def _init_redis(self):
        def _get_client(proto=2):
            kwargs = {
                "socket_connect_timeout": 2,
                "socket_timeout": 2,
                "decode_responses": False
            }
            if proto is not None:
                kwargs["protocol"] = proto
            if REDIS_URL:
                return redis.from_url(REDIS_URL, **kwargs)
            else:
                return redis.Redis(
                    host=REDIS_HOST,
                    port=REDIS_PORT,
                    password=REDIS_PASSWORD,
                    db=REDIS_DB,
                    **kwargs
                )

        try:
            try:
                # Use RESP2 (protocol=2) for broad compatibility with Redis < 6 and Redis proxies
                self._redis = _get_client(proto=2)
                self._redis.ping()
            except TypeError:
                # Older redis-py versions (< 4.2) do not accept the 'protocol' argument and use RESP2 natively
                logger.info("[Redis] Client does not accept 'protocol' parameter; retrying with default client kwargs...")
                self._redis = _get_client(proto=None)
                self._redis.ping()
            self._is_connected = True
            logger.info(f"[Redis] Connected successfully to {REDIS_HOST}:{REDIS_PORT}")
        except Exception as e:
            self._is_connected = False
            logger.warning(f"[Redis] Could not connect to Redis at {REDIS_HOST}:{REDIS_PORT} ({e}). Using resilient in-memory store.")

    def _ensure_connection(self):
        if not self._is_connected and (time.time() - self._last_connect_attempt > 30):
            self._last_connect_attempt = time.time()
            try:
                self._init_redis()
            except Exception:
                pass

    def _evict_if_expired(self, key) -> bool:
        """Evicts in-memory fallback keys whose monotonic TTL has elapsed."""
        exp = self._memory_expiry.get(key)
        if exp is not None and time.monotonic() >= exp:
            self._memory_store.pop(key, None)
            self._memory_expiry.pop(key, None)
            return True
        return False

    def get(self, key):
        self._ensure_connection()
        if self._is_connected and self._redis:
            try:
                # Read value and remaining lifetime atomically, including writes from other pods.
                # Start the local TTL clock before the request so network latency cannot extend expiry.
                started = time.monotonic()
                try:
                    with self._redis.pipeline(transaction=True) as pipe:
                        pipe.get(key)
                        pipe.pttl(key)
                        val, ttl_ms = pipe.execute()
                except redis.exceptions.ResponseError:
                    # Some proxies disallow transactions. Serve GET without caching an unknown TTL.
                    val, ttl_ms = self._redis.get(key), None

                # Drop the fallback copy when the TTL is unknown, the key is missing or time is up.
                if val is None or ttl_ms in (None, -2, 0):
                    self._memory_store.pop(key, None)
                    self._memory_expiry.pop(key, None)
                else:
                    self._memory_store[key] = val
                    if ttl_ms == -1:  # Persistent Redis key
                        self._memory_expiry.pop(key, None)
                    else:
                        self._memory_expiry[key] = started + ttl_ms / 1000
                return val
            except Exception as e:
                self._is_connected = False
                logger.warning(f"[Redis.get] Redis failed for key='{key}', fallback to memory store: {e}")

        if self._evict_if_expired(key):
            return None
        val = self._memory_store.get(key)
        return val.encode('utf-8') if isinstance(val, str) else val

    def set(self, key, value, ex=None):
        raw_val = value.encode('utf-8') if isinstance(value, str) else value
        self._memory_store[key] = raw_val
        if ex is not None:
            self._memory_expiry[key] = time.monotonic() + float(ex)
        else:
            self._memory_expiry.pop(key, None)

        self._ensure_connection()
        if self._is_connected and self._redis:
            try:
                return self._redis.set(key, value, ex=ex)
            except Exception as e:
                self._is_connected = False
                logger.warning(f"[Redis.set] Redis failed for key='{key}', saved to memory store: {e}")
        return True

    def setex(self, key, ttl, value):
        return self.set(key, value, ex=ttl)

    def delete(self, key):
        self._memory_store.pop(key, None)
        self._memory_expiry.pop(key, None)
        self._ensure_connection()
        if self._is_connected and self._redis:
            try:
                return self._redis.delete(key)
            except Exception as e:
                self._is_connected = False
                logger.warning(f"[Redis] delete('{key}') fallback to memory: {e}")
        return 1

    def scan_iter(self, match="*"):
        self._ensure_connection()
        if self._is_connected and self._redis:
            try:
                for k in self._redis.scan_iter(match=match):
                    yield k
                return
            except Exception as e:
                self._is_connected = False
                logger.warning(f"[Redis] scan_iter('{match}') fallback to memory: {e}")

        pattern = match or "*"
        for k in list(self._memory_store.keys()):
            if self._evict_if_expired(k):
                continue
            k_str = k.decode('utf-8') if isinstance(k, bytes) else str(k)
            if fnmatch.fnmatch(k_str, pattern):
                yield k_str.encode('utf-8')

    def incr(self, key):
        self._ensure_connection()
        self._evict_if_expired(key)
        current = 0
        val = self._memory_store.get(key)
        if val is not None:
            try:
                current = int(val)
            except Exception:
                current = 0
        current += 1
        self._memory_store[key] = str(current).encode('utf-8')

        if self._is_connected and self._redis:
            try:
                return self._redis.incr(key)
            except Exception as e:
                self._is_connected = False
                logger.warning(f"[Redis] incr('{key}') fallback to memory: {e}")
        return current

    def expire(self, key, ttl):
        if key in self._memory_store:
            self._memory_expiry[key] = time.monotonic() + float(ttl)
        self._ensure_connection()
        if self._is_connected and self._redis:
            try:
                return self._redis.expire(key, ttl)
            except Exception as e:
                self._is_connected = False
                logger.warning(f"[Redis] expire('{key}') fallback to memory: {e}")
        return key in self._memory_store

    def ping(self):
        self._ensure_connection()
        if self._is_connected and self._redis:
            try:
                return bool(self._redis.ping())
            except Exception:
                self._is_connected = False
                return False
        return False

    def close(self):
        if self._redis:
            try:
                self._redis.close()
            except Exception:
                pass


# Initialize resilient client proxy
r_client = ResilientRedisClient()


def verify_connection() -> bool:
    """Verify Redis is connected"""
    return r_client.ping()


def close_connection():
    """Close Redis connection"""
    r_client.close()


# --- SHORT-TERM MEMORY (DRAFTS) ---

def get_short_term_memory(phone_number: str, tenant_id: str = "pg.citya") -> dict:
    """Fetch active session state from Redis/memory using PHONE NUMBER."""
    try:
        data = r_client.get(f"draft_form:{phone_number}")
        if data:
            state = json.loads(data.decode('utf-8') if isinstance(data, bytes) else data)
            logger.info(f"[Redis] Loaded draft for {phone_number}: step={state.get('step')}")
            return state
    except Exception as e:
        logger.error(f"[Redis] Error fetching draft for {phone_number}: {e}")

    return {
        "active": True,
        "step": "AWAITING_AD_TYPE",
        "data": {
            "addType": "",
            "location": "",
            "faceArea": "",
            "bookingStartDate": "",
            "bookingEndDate": "",
            "nightLight": "false",
            "tenantId": tenant_id,
            "isTimerRequired": False,
            "bookingNo": ""
        }
    }


def save_short_term_memory(phone_number: str, state: dict, ttl: int = 3600) -> bool:
    """Save temporary form-filling state (Lives for 1 hour)."""
    try:
        r_client.setex(f"draft_form:{phone_number}", ttl, json.dumps(state))
        return True
    except Exception as e:
        logger.error(f"[Redis] Error saving draft for {phone_number}: {e}")
        return False


def clear_short_term_memory(phone_number: str):
    """Clear temporary form state."""
    try:
        r_client.delete(f"draft_form:{phone_number}")
    except Exception as e:
        logger.error(f"[Redis] Error clearing draft for {phone_number}: {e}")


# --- LONG-TERM MEMORY (BOOKINGS) ---

def save_long_term_memory(phone_number: str, booking_data: dict) -> bool:
    """SAVE PERMANENTLY: Anchors completed booking data to PHONE NUMBER."""
    try:
        existing = get_long_term_memory(phone_number) or []
        booking_no = booking_data.get("bookingNo")
        if booking_no:
            existing = [b for b in existing if b.get("bookingNo") != booking_no]
        existing.append(booking_data)
        r_client.set(f"long_term_bookings:{phone_number}", json.dumps(existing))
        return True
    except Exception as e:
        logger.error(f"[Redis] Error saving permanent booking for {phone_number}: {e}")
        return False


def get_long_term_memory(phone_number: str) -> list:
    """FETCH PERMANENTLY: Retrieves past records using PHONE NUMBER."""
    try:
        data = r_client.get(f"long_term_bookings:{phone_number}")
        if data:
            val = json.loads(data.decode('utf-8') if isinstance(data, bytes) else data)
            if isinstance(val, list):
                return val
            return [val]
    except Exception as e:
        logger.error(f"[Redis] Error fetching permanent booking for {phone_number}: {e}")
    return []


# --- USER PROFILE NAMES & SESSIONS ---

def get_any_user_profile_name() -> str:
    """Scan all keys matching user_profile_name:* to find any stored name (for RAG context)."""
    try:
        for key in r_client.scan_iter("user_profile_name:*"):
            val = r_client.get(key)
            if val:
                return val.decode('utf-8') if isinstance(val, bytes) else str(val)
    except Exception as e:
        logger.error(f"[Redis] Error scanning profile names: {e}")
    return "User"


def save_user_profile_name(phone_anchor: str, name: str) -> bool:
    """Store user profile name associated with phone number."""
    try:
        r_client.set(f"user_profile_name:{phone_anchor}", name)
        return True
    except Exception as e:
        logger.error(f"[Redis] Error saving profile name for {phone_anchor}: {e}")
        return False


def save_chat_history(phone_number: str, history: list) -> bool:
    """Save the chat conversation history permanently under the user's phone number."""
    try:
        r_client.set(f"chat_history:{phone_number}", json.dumps(history))
        return True
    except Exception as e:
        logger.error(f"[Redis] Error saving chat history for {phone_number}: {e}")
        return False


def get_chat_history(phone_number: str) -> list:
    """Retrieve the chat conversation history for the user's phone number."""
    try:
        data = r_client.get(f"chat_history:{phone_number}")
        if data:
            return json.loads(data.decode('utf-8') if isinstance(data, bytes) else data)
    except Exception as e:
        logger.error(f"[Redis] Error fetching chat history for {phone_number}: {e}")
    return []


def get_user_from_redis_token(token: str) -> Optional[dict]:
    """
    Directly retrieves citizen profile metadata from UPYOG user-service's Redis token store.
    egov-user stores token metadata under 'access_token:<token>' with a 'UserRequest' payload.
    """
    if not token or len(str(token)) < 10:
        return None
    try:
        raw = r_client.get(f"access_token:{token}")
        if raw:
            data = json.loads(raw.decode('utf-8') if isinstance(raw, bytes) else raw)
            if isinstance(data, dict):
                user_req = data.get("UserRequest") or data
                if isinstance(user_req, dict) and (user_req.get("mobileNumber") or user_req.get("userName")):
                    user_req["_auth_token"] = token
                    user_req["_verified_at"] = time.time()
                    return user_req
    except Exception as e:
        logger.warning(f"[Redis] Could not fetch user from access_token:{token[:8]}...: {e}")
    return None


def build_search_context_key(phone_or_user: str, session_id: str) -> str:
    """Builds a session-isolated search-context key."""
    sess = str(session_id or "default")
    if phone_or_user and phone_or_user != "default":
        return f"{phone_or_user}:{sess}"
    return sess


def save_search_context(session_key: str, ctx: dict, ttl: int = 1800) -> bool:
    """Stores session-scoped record search context separately from application drafts."""
    if not session_key or not isinstance(ctx, dict):
        return False
    try:
        r_client.setex(f"search_context:{session_key}", ttl, json.dumps(ctx))
        return True
    except Exception as e:
        logger.error(f"[Redis] Error saving search context for {session_key}: {e}")
        return False


def get_search_context(session_key: str) -> Optional[dict]:
    """Retrieves session-scoped record search context."""
    if not session_key:
        return None
    try:
        raw = r_client.get(f"search_context:{session_key}")
        if raw:
            parsed = json.loads(raw.decode("utf-8") if isinstance(raw, bytes) else raw)
            return parsed if isinstance(parsed, dict) else None
    except Exception as e:
        logger.error(f"[Redis] Error fetching search context for {session_key}: {e}")
    return None


def clear_search_context(session_key: str):
    """Deletes session-scoped record search context."""
    if session_key:
        try:
            r_client.delete(f"search_context:{session_key}")
        except Exception as e:
            logger.error(f"[Redis] Error clearing search context for {session_key}: {e}")
