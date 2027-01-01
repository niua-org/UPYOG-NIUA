import os
import re
import json
import time
import logging
import threading
from collections import OrderedDict, deque
from concurrent.futures import ThreadPoolExecutor
from typing import Dict, Any, Optional
from flask import Blueprint, request, jsonify, Response, stream_with_context
from dotenv import load_dotenv

from services.llm_client import get_llm_client
from services.constants import (
    DEFAULT_SESSION_ID,
    DEFAULT_BHASHINI_ASR_CONFIG,
    DEFAULT_TTS_CONFIG,
    DEFAULT_GROQ_MODEL,
    MEMORY_SUMMARY_MAX_TOKENS,
    MEMORY_SUMMARY_TEMPERATURE,
    RAG_WARMUP_WAIT_TIMEOUT_SEC,
    CHAT_HISTORY_SUMMARY_TRIGGER,
    CHAT_HISTORY_SUMMARY_BATCH,
    RATE_LIMIT_WINDOW_SEC,
    RATE_LIMIT_MAX_KEYS,
    WAV_HEADER_BYTES,
    MAX_SESSION_ID_LEN,
    ASR_MAX_REQUEST_OVERHEAD_BYTES,
    TTS_MAX_WORKERS_CAP,
    TTS_FIRST_PACKET_MIN_CHARS,
    TTS_STREAM_LOOKAHEAD_WINDOW,
    MAX_SENTENCE_CHARS,
    PREROLL_DEFAULT_MAX_B64_CHARS,
)

load_dotenv()

logger = logging.getLogger(__name__)

chat_bp = Blueprint("chat_routes", __name__)

GROQ_API_KEY = os.environ.get("GROQ_API_KEY")
GROQ_MODEL = os.environ.get("GROQ_MODEL", DEFAULT_GROQ_MODEL)
groq_client = None

# Import modular handlers from chat_handlers
from services.chat_handlers import (
    resolve_auth_and_profile,
    dispatch_chat_request,
    build_chat_error_response,
    detect_active_workflow
)


# Summarizes a block of older chat messages and archives them in Qdrant long-term memory
def summarize_and_store_memory(phone_anchor, messages_to_summarize):
    global groq_client
    try:
        from storage.qdrant_manager import MemoryManager
        from services.rag_service import model

        convo_text = ""
        for msg in messages_to_summarize:
            role = "User" if msg.get("role") == "user" else "Assistant"
            convo_text += f"{role}: {msg.get('content')}\n"

        client = get_llm_client()
        if not client.is_configured():
            return

        from prompts.memory_prompts import build_memory_summary_prompt
        prompt = build_memory_summary_prompt(convo_text=convo_text)

        response = client.chat.completions.create(
            messages=[{"role": "user", "content": prompt}],
            model=GROQ_MODEL,
            max_tokens=MEMORY_SUMMARY_MAX_TOKENS,
            temperature=MEMORY_SUMMARY_TEMPERATURE
        )
        summary_text = response.choices[0].message.content.strip()

        embedding = model.encode([summary_text])[0].tolist()

        success = MemoryManager.save_long_term_interaction(
            phone_number=phone_anchor,
            role="system_summary",
            content=summary_text,
            embedding=embedding
        )
        if success:
            logger.info(f"Successfully summarized and stored memory for {phone_anchor}")
    except Exception as e:
        logger.error(f"Error in summarize_and_store_memory: {e}")



def _is_barge_in_v2_enabled(system_config: dict) -> bool:
    """Checks barge_in_v2.enabled flag from loaded system_config or config.yml."""
    if isinstance(system_config, dict) and "barge_in_v2" in system_config:
        return bool((system_config.get("barge_in_v2") or {}).get("enabled", False))
    return False


def _attach_sentence_audio_chunks(resp_payload: dict, lang: str, session_id: str) -> dict:
    """Splits response text into sentences and synthesizes sequential audio_chunks with per-session stop checks."""
    from services.voice_service import (
        split_into_sentences,
        synthesize_sentence_chunk,
        is_stop_requested,
    )

    if resp_payload.get("stopped") or is_stop_requested(session_id):
        resp_payload["audio"] = None
        resp_payload["audio_chunks"] = []
        resp_payload["stopped"] = True
        return resp_payload

    text = (resp_payload.get("response") or "").strip()
    if not text:
        resp_payload["audio"] = None
        resp_payload["audio_chunks"] = []
        return resp_payload

    sentences = split_into_sentences(text)
    chunks = []
    for sent in sentences:
        if is_stop_requested(session_id):
            logger.info(f"[CHAT TTS] Stop requested mid-synthesis for session={session_id}; discarding partial audio.")
            resp_payload["audio"] = None
            resp_payload["audio_chunks"] = []
            resp_payload["stopped"] = True
            resp_payload["mode"] = "stopped"
            return resp_payload

        audio_b64 = synthesize_sentence_chunk(sent, lang, session_id=session_id)
        if is_stop_requested(session_id):
            logger.info(f"[CHAT TTS] Stop requested after chunk synthesis for session={session_id}; discarding partial audio.")
            resp_payload["audio"] = None
            resp_payload["audio_chunks"] = []
            resp_payload["stopped"] = True
            resp_payload["mode"] = "stopped"
            return resp_payload

        if audio_b64:
            chunks.append({
                "sentence_index": len(chunks),
                "text": sent,
                "audio_base64": audio_b64,
                "is_last": False,
            })

    if chunks:
        chunks[-1]["is_last"] = True
        resp_payload["audio"] = chunks[0]["audio_base64"]
    else:
        resp_payload["audio"] = None
    resp_payload["audio_chunks"] = chunks
    return resp_payload

"""
Main chat endpoint — three route aliases registered:
  /chat                  → direct local access (localhost:8090)
  /upyog-voice-bot/chat  → production via niautt EKS ingress
  /upyog-voice/chat      → backward compatibility with old deployment path
GET requests return a health check response for Kubernetes liveness probes.
"""
@chat_bp.route("/chat", methods=["GET", "POST"])
@chat_bp.route("/upyog-voice-bot/chat", methods=["GET", "POST"])
@chat_bp.route("/upyog-voice/chat", methods=["GET", "POST"])
def chat():
    """Handles citizen chat/voice turns, auth resolution, document uploads, intent dispatch, and TTS chunking."""
    if request.method == "GET":
        logger.info("[ENDPOINT /chat GET] Health check ping")
        return jsonify({"status": "ok", "message": "UPYOG Voice Bot Chat Endpoint"}), 200

    import services.rag_service as rag_service
    from services.rag_service import is_hard_blocked
    from services.voice_service import (
        text_to_speech,
        register_stop_event,
        clear_stop,
        is_stop_requested,
    )
    from services.intent_service import (
        detect_language, _SERVICES_REGISTRY, _SYSTEM_CONFIG, workflows
    )
    from storage.redis_manager import get_chat_history

    user_data = request.json or {}
    session_id = str(user_data.get("session_id") or DEFAULT_SESSION_ID).strip() or DEFAULT_SESSION_ID
    barge_in_v2_enabled = _is_barge_in_v2_enabled(_SYSTEM_CONFIG)
    user_language = "en"
    skip_tts = bool(user_data.get("skip_tts", False))
    register_stop_event(session_id)

    try:
        t0 = time.perf_counter()
        # 1. Warm-up wait for RAG models
        if not rag_service.resources_ready_event.is_set() or any(x is None for x in [rag_service.model, rag_service.data, rag_service.index]):
            logger.warning(f"[ENDPOINT /chat POST] Resources still warming up — waiting up to {RAG_WARMUP_WAIT_TIMEOUT_SEC}s...")
            rag_service.resources_ready_event.wait(timeout=RAG_WARMUP_WAIT_TIMEOUT_SEC)
            if any(x is None for x in [rag_service.model, rag_service.data, rag_service.index]):
                rag_service.load_resources()
            if any(x is None for x in [rag_service.model, rag_service.data, rag_service.index]):
                logger.error("[ENDPOINT /chat POST] Resources unavailable (503 Service Unavailable)")
                return jsonify({"error": "Loading resources..."}), 503

        # 2. Extract request parameters
        user_input = user_data.get("query") or user_data.get("user_input") or ""
        request_info = user_data.get("request_info") or user_data.get("RequestInfo", {})
        file_name = user_data.get("file_name")
        file_data = user_data.get("file_data")
        skip_tts = bool(user_data.get("skip_tts", False))

        # 3. Dynamic Authentication & Identity Resolution
        phone_anchor, token, cached_info, is_authenticated = resolve_auth_and_profile(session_id, request_info, user_data)
        history_key = phone_anchor if (phone_anchor and phone_anchor != "default") else session_id
        history = get_chat_history(history_key) if history_key else []
        if not history and user_data.get("history"):
            raw_hist = user_data.get("history")
            if isinstance(raw_hist, list):
                history = [h for h in raw_hist if isinstance(h, dict) and "role" in h and "content" in h]

        # 4. Handle Document Uploads if attached (validate format: JPG, PNG, PDF and size < 2 MB)
        if file_name:
            from services.validator import validate_document
            req_lang = (user_data.get("lang") or user_data.get("language") or "").strip().lower()
            if req_lang in ("en", "hi"):
                doc_lang = req_lang
            elif user_input:
                doc_lang = detect_language(user_input).get("lang", "en")
            elif any(any('\u0900' <= c <= '\u097f' for c in str(h.get("content", ""))) for h in history[-3:]):
                doc_lang = "hi"
            else:
                doc_lang = "en"

            is_valid_doc, doc_err, _ = validate_document(file_name, file_data)
            if not is_valid_doc:
                err_payload = {"response": f"⚠️ {doc_err}", "lang": doc_lang, "mode": "validation_error"}
                if barge_in_v2_enabled and not skip_tts:
                    _attach_sentence_audio_chunks(err_payload, doc_lang, session_id)
                elif not skip_tts and not is_stop_requested(session_id):
                    err_payload["audio"] = text_to_speech(doc_err, doc_lang)
                else:
                    err_payload["audio"] = None
                return jsonify(err_payload)

            if file_data and token:
                from mcp_tools import upload_to_filestore
                file_store_id = upload_to_filestore(file_name, file_data, token)
                if file_store_id:
                    user_input = json.dumps({"document": file_store_id})
                    file_name = None
                else:
                    cfg_du = _SYSTEM_CONFIG.get("system_messages", {}).get("document_upload", {})
                    tmpl = cfg_du.get(f"upload_failed_{doc_lang}") or cfg_du.get("upload_failed_en", "")
                    upload_err = tmpl.format(file_name=file_name)
                    err_payload = {"response": f"⚠️ {upload_err}", "lang": doc_lang, "mode": "validation_error"}
                    if barge_in_v2_enabled and not skip_tts:
                        _attach_sentence_audio_chunks(err_payload, doc_lang, session_id)
                    elif not skip_tts and not is_stop_requested(session_id):
                        err_payload["audio"] = text_to_speech(upload_err, doc_lang)
                    else:
                        err_payload["audio"] = None
                    return jsonify(err_payload)
            elif not user_input:
                user_input = json.dumps({"document": file_name})
                file_name = None

        if not user_input and not file_name:
            return jsonify({"response": "", "lang": "en", "audio": ""})

        # 5. Language detection
        lang_info = detect_language(user_input)
        user_language = lang_info['lang']
        detected_script = lang_info['script']

        logger.info(f"━━━ REQUEST [Session: {session_id}] ━━━")
        logger.info(f"Query: '{user_input}' | Lang: {user_language} | Script: {detected_script}")
        logger.info(f"━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

        # 6. Hard-block check for out-of-domain topics (only when NOT actively filling a workflow form)
        phone = phone_anchor if (phone_anchor and phone_anchor != "default") else session_id
        active_wf = detect_active_workflow(phone, workflows)
        has_active_wf = bool(active_wf)

        if not has_active_wf and is_hard_blocked(user_input):
            logger.info(f"[CHAT FLOW] Query hard-blocked for out-of-domain topic.")
            sys_blocked = _SYSTEM_CONFIG.get("system_messages", {}).get("blocked", {})
            msg = (sys_blocked.get("response_hi", "मैं केवल UPYOG और शहरी सरकारी सेवाओं के बारे में सहायता कर सकता हूँ।")
                   if user_language == 'hi' else
                   sys_blocked.get("response_en", "I can only help with UPYOG and urban government services."))
            blocked_payload = {"response": msg, "lang": user_language, "mode": "blocked"}
            if barge_in_v2_enabled and not skip_tts:
                _attach_sentence_audio_chunks(blocked_payload, user_language, session_id)
            elif not skip_tts and not is_stop_requested(session_id):
                blocked_payload["audio"] = text_to_speech(msg, user_language)
            else:
                blocked_payload["audio"] = None
            return jsonify(blocked_payload)

        # 7. Unified Intent & Workflow Execution Dispatcher
        chat_resp = dispatch_chat_request(
            user_input=user_input,
            user_language=user_language,
            detected_script=detected_script,
            history=history,
            session_id=session_id,
            phone_anchor=phone_anchor,
            is_authenticated=is_authenticated,
            cached_info=cached_info,
            workflows=workflows,
            services_registry=_SERVICES_REGISTRY,
            system_config=_SYSTEM_CONFIG,
            skip_tts=True if barge_in_v2_enabled else skip_tts,
        )
        chat_resp["total_ms"] = round((time.perf_counter() - t0) * 1000)

        if is_stop_requested(session_id) or chat_resp.get("stopped"):
            logger.info(f"[ENDPOINT /chat POST] Stopped before sending response for session={session_id}")
            return jsonify({
                "response": "",
                "lang": chat_resp.get("lang", user_language),
                "mode": "stopped",
                "audio": None,
                "audio_chunks": [] if barge_in_v2_enabled else None,
                "stopped": True,
            }), 200

        if barge_in_v2_enabled and not skip_tts:
            resp_lang = chat_resp.get("lang") or user_language
            _attach_sentence_audio_chunks(chat_resp, resp_lang, session_id)

        return jsonify(chat_resp), 200

    except Exception as e:
        logger.error(f"[ENDPOINT /chat ERROR] Exception: {e}", exc_info=True)
        err_skip_tts = True if (barge_in_v2_enabled or skip_tts) else False
        err_resp = build_chat_error_response(e, user_language, session_id=session_id, skip_tts=err_skip_tts)
        if barge_in_v2_enabled and not skip_tts and not err_resp.get("stopped"):
            _attach_sentence_audio_chunks(err_resp, user_language, session_id)
        return jsonify(err_resp), 200
    finally:
        clear_stop(session_id)


@chat_bp.after_app_request
def log_chat_to_redis(response):
    """Persists completed /chat turns into Redis history and triggers Qdrant summarization every 20 messages."""
    if not request.path.endswith("/chat"):
        return response

    try:
        if response.status_code == 200:
            req_data = request.get_json(silent=True) or {}
            session_id = req_data.get("session_id")
            user_input = req_data.get("query", "").strip()

            file_name = req_data.get("file_name")
            if not user_input and file_name:
                user_input = json.dumps({"document": file_name})

            res_data = response.get_json(silent=True) or {}
            if res_data.get("stopped"):
                return response
            response_text = res_data.get("response", "").strip()

            if session_id and user_input and response_text:
                from services.user_service import extract_phone_from_session
                phone_anchor = extract_phone_from_session(session_id)
                storage_key = phone_anchor if (phone_anchor and phone_anchor != DEFAULT_SESSION_ID) else session_id
                if storage_key:
                    from storage.redis_manager import get_chat_history, save_chat_history
                    redis_chat = get_chat_history(storage_key) or []
                    if not redis_chat or redis_chat[-1].get("content") != response_text or (len(redis_chat) >= 2 and redis_chat[-2].get("content") != user_input):
                        redis_chat.append({"role": "user", "content": user_input})
                        redis_chat.append({"role": "assistant", "content": response_text})

                        if len(redis_chat) >= CHAT_HISTORY_SUMMARY_TRIGGER:
                            messages_to_summarize = redis_chat[:CHAT_HISTORY_SUMMARY_BATCH]
                            redis_chat = redis_chat[CHAT_HISTORY_SUMMARY_BATCH:]
                            threading.Thread(target=summarize_and_store_memory, args=(storage_key, messages_to_summarize)).start()
                            logger.info(f"Summarization Triggered for {storage_key}. Truncating Redis chat.")

                        save_chat_history(storage_key, redis_chat)
    except Exception as e:
        logger.error(f"Error logging chat to Redis after_request: {e}")

    return response


"""
Streaming SSE endpoint — two route aliases:
  /stream                  → direct local access
  /upyog-voice-bot/stream  → production via niautt EKS ingress
GET requests return a health check response for Kubernetes liveness probes.
"""
@chat_bp.route("/stream", methods=["GET", "POST"])
@chat_bp.route("/upyog-voice-bot/stream", methods=["GET", "POST"])
@chat_bp.route("/upyog-voice/stream", methods=["GET", "POST"])
def stream():
    """Streams SSE RAG token/audio events for a query with per-session stop-event cleanup."""
    if request.method == "GET":
        logger.info("[ENDPOINT /stream GET] Health check ping")
        return jsonify({"status": "ok", "message": "UPYOG Voice Bot Stream Endpoint"}), 200

    import services.rag_service as rag_service
    from services.rag_service import retrieve_document_stream
    from services.intent_service import detect_language_per_turn
    from services.user_service import extract_phone_from_session
    from storage.redis_manager import get_chat_history

    try:
        if not rag_service.resources_ready_event.is_set() or any(x is None for x in [rag_service.model, rag_service.data, rag_service.index]):
            rag_service.resources_ready_event.wait(timeout=RAG_WARMUP_WAIT_TIMEOUT_SEC)
            if any(x is None for x in [rag_service.model, rag_service.data, rag_service.index]):
                rag_service.load_resources()
            if any(x is None for x in [rag_service.model, rag_service.data, rag_service.index]):
                return Response("data: {\"error\": \"Loading resources...\"}\n\n", mimetype='text/event-stream'), 503

        user_data = request.json or {}
        user_input = user_data.get("query", "")
        session_id = user_data.get("session_id", DEFAULT_SESSION_ID)
        phone_anchor = extract_phone_from_session(session_id)
        history_key = phone_anchor if (phone_anchor and phone_anchor != "default") else session_id
        history = get_chat_history(history_key) if history_key else []
        if not history and user_data.get("history"):
            raw_hist = user_data.get("history")
            if isinstance(raw_hist, list):
                history = [h for h in raw_hist if isinstance(h, dict) and "role" in h and "content" in h]

        user_language, detected_script = detect_language_per_turn(user_input)
        logger.info(f"[ENDPOINT /stream POST] Stream request: '{user_input}' -> lang={user_language} (script: {detected_script})")

        from services.voice_service import register_stop_event, clear_stop
        register_stop_event(session_id)

        def _guarded_stream():
            try:
                yield from retrieve_document_stream(user_input, user_language, history, phone_anchor=history_key, session_id=session_id)
            finally:
                clear_stop(session_id)

        return Response(_guarded_stream(), mimetype='text/event-stream')

    except Exception as e:
        logger.error(f"[ENDPOINT /stream ERROR] Exception: {e}")
        return Response(f"data: {json.dumps({'type': 'error', 'error': str(e)})}\n\n", mimetype='text/event-stream')


"""
Stop endpoint — called when the user interrupts (barges in) while the bot is speaking.
"""
# NOTE: Unauthenticated prototype endpoints (/stop, /transcribe_preroll, /tts) rely on
# dummy-instance deployment isolation for now.
# TODO(prod-readiness): Enforce auth/session-ownership verification and per-IP/session
# rate limiting on /stop, /transcribe_preroll, and /tts before public production rollout.
@chat_bp.route("/stop", methods=["POST"])
@chat_bp.route("/upyog-voice-bot/stop", methods=["POST"])
@chat_bp.route("/upyog-voice/stop", methods=["POST"])
def stop():
    """Stop endpoint - called when user barges in or cancels a turn.

    NOTE: Currently accepts session_id from an unauthenticated dummy-instance client.
    TODO(prod-readiness): Bind session_id to verified auth identity and rate-limit /stop.
    """
    from services.voice_service import request_stop, redact_session_id
    data = request.get_json(silent=True) or {}
    session_id = data.get("session_id")
    if not session_id or not str(session_id).strip():
        return jsonify({"ok": False, "error": "session_id is required"}), 400
    session_id = str(session_id).strip()
    request_stop(session_id)
    logger.info(f"[ENDPOINT /stop POST] Stop signal set for sid={redact_session_id(session_id)}")
    return jsonify({"ok": True, "session_id": session_id}), 200


class _SlidingWindowRateLimiter:
    """Thread-safe, bounded-memory per-key sliding-window rate limiter."""

    def __init__(self, max_keys: int = RATE_LIMIT_MAX_KEYS):
        self._buckets: "OrderedDict[str, deque]" = OrderedDict()
        self._lock = threading.Lock()
        self._max_keys = max_keys

    def allow(self, key: str, limit: int, window_sec: float = RATE_LIMIT_WINDOW_SEC) -> bool:
        """Returns True if key is under limit within window_sec, recording the request."""
        if limit <= 0:
            return True
        now = time.monotonic()
        cutoff = now - window_sec
        with self._lock:
            dq = self._buckets.get(key)
            if dq is not None:
                while dq and dq[0] < cutoff:
                    dq.popleft()
                if not dq:
                    self._buckets.pop(key, None)
                    dq = None
            if dq is None:
                if len(self._buckets) >= self._max_keys:
                    # Prune expired buckets first, then evict oldest
                    stale = [k for k, q in self._buckets.items() if not q or q[-1] < cutoff]
                    for k in stale:
                        self._buckets.pop(k, None)
                    while len(self._buckets) >= self._max_keys:
                        self._buckets.popitem(last=False)
                dq = deque()
                self._buckets[key] = dq
            else:
                self._buckets.move_to_end(key)

            if len(dq) >= limit:
                return False
            dq.append(now)
            return True


_ENDPOINT_RATE_LIMITER = _SlidingWindowRateLimiter()
_TTS_POOL_LOCK = threading.Lock()
_TTS_SHARED_POOL: Optional[ThreadPoolExecutor] = None
_TTS_SHARED_POOL_WORKERS: int = 0


def _get_tts_executor(max_workers: int) -> ThreadPoolExecutor:
    """Returns the shared bounded ThreadPoolExecutor used across streaming /tts requests."""
    global _TTS_SHARED_POOL, _TTS_SHARED_POOL_WORKERS
    workers = max(1, min(int(max_workers), TTS_MAX_WORKERS_CAP))
    with _TTS_POOL_LOCK:
        if _TTS_SHARED_POOL is None or _TTS_SHARED_POOL_WORKERS != workers:
            old_pool = _TTS_SHARED_POOL
            _TTS_SHARED_POOL = ThreadPoolExecutor(max_workers=workers, thread_name_prefix="tts-worker")
            _TTS_SHARED_POOL_WORKERS = workers
            if old_pool is not None:
                old_pool.shutdown(wait=False, cancel_futures=False)
        return _TTS_SHARED_POOL


def _rate_limit_key(namespace: str, session_id: str) -> str:
    """Computes rate-limit key using session_id when non-default, else client IP."""
    if session_id and session_id != DEFAULT_SESSION_ID:
        return f"{namespace}:sid:{session_id}"
    xff = (request.headers.get("X-Forwarded-For") or "").split(",")[0].strip()
    ip = xff or request.remote_addr or "unknown"
    return f"{namespace}:ip:{ip}"


def _is_valid_wav_header(wav_bytes: bytes) -> bool:
    """Returns True when wav_bytes starts with a valid RIFF/WAVE header (>= WAV_HEADER_BYTES bytes)."""
    return (
        isinstance(wav_bytes, (bytes, bytearray))
        and len(wav_bytes) >= WAV_HEADER_BYTES
        and wav_bytes[:4] == b"RIFF"
        and wav_bytes[8:12] == b"WAVE"
    )


@chat_bp.route("/asr", methods=["POST"])
@chat_bp.route("/upyog-voice-bot/asr", methods=["POST"])
@chat_bp.route("/upyog-voice/asr", methods=["POST"])
def transcribe_asr():
    """Transcribes raw browser 16kHz WAV audio using a single multilingual Bhashini ASR model.

    NOTE: Unauthenticated prototype endpoint allowing rate-limited guest access.
    TODO(prod-readiness): Add gateway/auth session verification before public rollout.
    """
    import base64
    from services.voice_service import (
        transcribe_bhashini_asr,
        _get_bhashini_asr_config,
        redact_session_id,
    )

    asr_cfg = _get_bhashini_asr_config()
    if not bool(asr_cfg.get("enabled", False)):
        return jsonify({"text": "", "lang": "en", "error": "ASR_DISABLED"}), 403

    max_wav_bytes = int(os.environ.get("ASR_MAX_WAV_BYTES", str(asr_cfg.get("max_wav_bytes", DEFAULT_BHASHINI_ASR_CONFIG["max_wav_bytes"]))))
    max_b64_chars = ((max_wav_bytes + 2) // 3) * 4 + 16
    max_request_bytes = max_b64_chars + ASR_MAX_REQUEST_OVERHEAD_BYTES
    if request.content_length is not None and request.content_length > max_request_bytes:
        return jsonify({"text": "", "lang": "en", "error": "PAYLOAD_TOO_LARGE"}), 400

    content_type = (request.content_type or "").lower()
    is_multipart = "multipart/form-data" in content_type or bool(request.files)

    lang = None
    session_id = DEFAULT_SESSION_ID
    wav_bytes = b""

    if is_multipart:
        raw_sid = request.form.get("session_id")
        raw_lang = request.form.get("language") or request.form.get("lang")
        if raw_sid is not None:
            session_id = raw_sid.strip() or DEFAULT_SESSION_ID
        if raw_lang is not None:
            lang = raw_lang.strip() or None
        if len(session_id) > MAX_SESSION_ID_LEN or any(ord(c) < 32 for c in session_id):
            return jsonify({"text": "", "lang": "en", "error": "INVALID_SESSION_ID"}), 400

        asr_limit = int(os.environ.get("ASR_RATE_LIMIT_PER_MIN", str(asr_cfg.get("rate_limit_per_min", DEFAULT_BHASHINI_ASR_CONFIG["rate_limit_per_min"]))))
        if not _ENDPOINT_RATE_LIMITER.allow(_rate_limit_key("asr", session_id), asr_limit, RATE_LIMIT_WINDOW_SEC):
            return jsonify({"text": "", "lang": "en", "error": "RATE_LIMIT_EXCEEDED"}), 429

        if "audio" not in request.files:
            return jsonify({"text": "", "lang": "en", "asr_ms": 0}), 200
        file_storage = request.files["audio"]
        wav_bytes = file_storage.stream.read(max_wav_bytes + 1)
        if len(wav_bytes) > max_wav_bytes:
            return jsonify({"text": "", "lang": "en", "error": "PAYLOAD_TOO_LARGE"}), 400
        if not _is_valid_wav_header(wav_bytes):
            return jsonify({"text": "", "lang": "en", "error": "INVALID_WAV_AUDIO"}), 400
    else:
        raw_body = request.get_data()
        if raw_body:
            data = request.get_json(silent=True)
            if data is None or not isinstance(data, dict):
                return jsonify({"text": "", "lang": "en", "error": "INVALID_JSON_BODY"}), 400
        else:
            data = {}

        for field_name in ("audio_wav_base64", "language", "lang", "session_id"):
            if field_name in data and data[field_name] is not None and not isinstance(data[field_name], str):
                return jsonify({"text": "", "lang": "en", "error": "INVALID_FIELD_TYPE"}), 400

        raw_sid = data.get("session_id")
        session_id = (raw_sid.strip() if isinstance(raw_sid, str) else "") or DEFAULT_SESSION_ID
        if len(session_id) > MAX_SESSION_ID_LEN or any(ord(c) < 32 for c in session_id):
            return jsonify({"text": "", "lang": "en", "error": "INVALID_SESSION_ID"}), 400

        asr_limit = int(os.environ.get("ASR_RATE_LIMIT_PER_MIN", str(asr_cfg.get("rate_limit_per_min", DEFAULT_BHASHINI_ASR_CONFIG["rate_limit_per_min"]))))
        if not _ENDPOINT_RATE_LIMITER.allow(_rate_limit_key("asr", session_id), asr_limit, RATE_LIMIT_WINDOW_SEC):
            return jsonify({"text": "", "lang": "en", "error": "RATE_LIMIT_EXCEEDED"}), 429

        raw_lang = data.get("language") if data.get("language") is not None else data.get("lang")
        lang = (raw_lang.strip() or None) if isinstance(raw_lang, str) else None
        audio_b64 = data.get("audio_wav_base64") or ""

        if not audio_b64:
            return jsonify({"text": "", "lang": "en", "asr_ms": 0}), 200
        if len(audio_b64) > max_b64_chars:
            return jsonify({"text": "", "lang": "en", "error": "PAYLOAD_TOO_LARGE"}), 400
        try:
            wav_bytes = base64.b64decode(audio_b64, validate=True)
        except Exception as e:
            logger.warning(f"[ENDPOINT /asr] Invalid base64 audio sid={redact_session_id(session_id)}: {e}")
            return jsonify({"text": "", "lang": "en", "error": "INVALID_BASE64"}), 400
        if len(wav_bytes) > max_wav_bytes:
            return jsonify({"text": "", "lang": "en", "error": "PAYLOAD_TOO_LARGE"}), 400
        if not _is_valid_wav_header(wav_bytes):
            return jsonify({"text": "", "lang": "en", "error": "INVALID_WAV_AUDIO"}), 400

    t0 = time.perf_counter()
    res = transcribe_bhashini_asr(wav_bytes, language=lang)
    asr_ms = round((time.perf_counter() - t0) * 1000)
    transcript_len = len(res.get("text") or "")
    logger.info(
        f"[ENDPOINT /asr POST] sid={redact_session_id(session_id)} asr_ms={asr_ms} lang={res.get('lang')} "
        f"service_id={res.get('service_id')} text_len={transcript_len} wav_bytes={len(wav_bytes)} err={res.get('error')}"
    )
    if bool(asr_cfg.get("debug_log_transcript", False)) and not res.get("error"):
        logger.debug(f"[ENDPOINT /asr DEBUG] sid={redact_session_id(session_id)} text='{res.get('text')}'")
    res["asr_ms"] = asr_ms
    if res.get("error"):
        return jsonify(res), 502
    return jsonify(res), 200


@chat_bp.route("/transcribe_preroll", methods=["POST"])
@chat_bp.route("/upyog-voice-bot/transcribe_preroll", methods=["POST"])
@chat_bp.route("/upyog-voice/transcribe_preroll", methods=["POST"])
def transcribe_preroll():
    """Transcribes short mic pre-roll WAV captured during barge-in onset so opening words aren't lost.

    NOTE: Unauthenticated prototype endpoint intended for dummy-instance testing.
    TODO(prod-readiness): Enforce auth/session binding, rate limiting, and stricter payload quotas.
    """
    import base64
    from services.voice_service import transcribe_preroll_audio

    data = request.get_json(silent=True) or {}
    audio_b64 = data.get("audio_wav_base64") or ""
    if not audio_b64:
        return jsonify({"text": ""}), 200

    max_b64_chars = int(os.environ.get("PREROLL_MAX_B64_CHARS", PREROLL_DEFAULT_MAX_B64_CHARS))
    if not isinstance(audio_b64, str) or len(audio_b64) > max_b64_chars:
        logger.warning(f"[ENDPOINT /transcribe_preroll] Rejected oversized payload (len={len(audio_b64) if isinstance(audio_b64, str) else 'invalid'})")
        return jsonify({"text": "", "error": "PAYLOAD_TOO_LARGE"}), 413

    try:
        wav_bytes = base64.b64decode(audio_b64, validate=True)
        max_wav_bytes = (max_b64_chars * 3) // 4 + 4
        if len(wav_bytes) > max_wav_bytes:
            return jsonify({"text": "", "error": "PAYLOAD_TOO_LARGE"}), 413
        text = transcribe_preroll_audio(wav_bytes)
        return jsonify({"text": text}), 200
    except Exception as e:
        logger.warning(f"[ENDPOINT /transcribe_preroll] Failed: {e}")
        return jsonify({"text": ""}), 200


@chat_bp.route("/tts", methods=["POST"])
@chat_bp.route("/upyog-voice-bot/tts", methods=["POST"])
@chat_bp.route("/upyog-voice/tts", methods=["POST"])
def synthesize_tts():
    """Synthesizes TTS audio separately so the UI can show distinct thinking vs voice-generation progress.

    Supports both full JSON responses and NDJSON sentence-by-sentence streaming (stream=True)
    so playback starts as soon as the first sentence completes TTS.

    NOTE: Unauthenticated prototype endpoint intended for dummy-instance testing.
    TODO(prod-readiness): Require auth/session binding on /tts before public rollout.
    """
    from services.voice_service import (
        text_to_speech,
        split_into_sentences,
        synthesize_sentence_chunk,
        register_stop_event,
        is_stop_requested,
        clear_stop,
        _get_tts_config,
        redact_session_id,
    )

    data = request.get_json(silent=True) or {}
    text = (data.get("text") or "").strip()
    lang = (data.get("lang") or "en").strip().lower()
    gender = (data.get("gender") or "female").strip().lower()
    session_id = str(data.get("session_id") or DEFAULT_SESSION_ID).strip() or DEFAULT_SESSION_ID
    chunked = bool(data.get("chunked", False))
    stream = bool(data.get("stream", False))

    if not text:
        return jsonify({"audio": None, "audio_chunks": [] if (chunked or stream) else None, "tts_ms": 0}), 200

    tts_cfg = _get_tts_config()
    tts_rate_limit = int(tts_cfg.get("rate_limit_per_min", DEFAULT_TTS_CONFIG["rate_limit_per_min"]))
    if not _ENDPOINT_RATE_LIMITER.allow(_rate_limit_key("tts", session_id), tts_rate_limit, RATE_LIMIT_WINDOW_SEC):
        return jsonify({"error": "RATE_LIMIT_EXCEEDED", "audio": None, "audio_chunks": [] if (chunked or stream) else None}), 429

    tts_max_chars = int(tts_cfg.get("max_chars", DEFAULT_TTS_CONFIG["max_chars"]))
    if tts_max_chars > 0 and len(text) > tts_max_chars:
        logger.warning(f"[ENDPOINT /tts POST] Text exceeded cap ({len(text)} > {tts_max_chars}) sid={redact_session_id(session_id)}")
        return jsonify({
            "error": "TEXT_TOO_LONG",
            "max_chars": tts_max_chars,
            "audio": None,
            "audio_chunks": [] if (chunked or stream) else None,
        }), 413

    if is_stop_requested(session_id):
        return jsonify({"audio": None, "audio_chunks": [] if (chunked or stream) else None, "stopped": True, "tts_ms": 0}), 200

    if stream:
        sentences = split_into_sentences(text)
        if not sentences:
            return jsonify({"audio": None, "audio_chunks": [], "tts_ms": 0}), 200

        # Keep packet 0 small for instant time-to-first-audio; group tiny fragments afterwards (<= MAX_SENTENCE_CHARS)
        # so playback doesn't have choppy silences between short labels/list markers.
        packets = []
        first_pkt = sentences[0]
        s_idx = 1
        while s_idx < len(sentences) and len(first_pkt) < TTS_FIRST_PACKET_MIN_CHARS and len(first_pkt) + 1 + len(sentences[s_idx]) <= MAX_SENTENCE_CHARS:
            first_pkt = f"{first_pkt} {sentences[s_idx]}"
            s_idx += 1
        packets.append(first_pkt)

        buf = ""
        while s_idx < len(sentences):
            sent = sentences[s_idx]
            if not buf:
                buf = sent
            elif len(buf) + 1 + len(sent) <= MAX_SENTENCE_CHARS:
                buf = f"{buf} {sent}"
            else:
                packets.append(buf)
                buf = sent
            s_idx += 1
        if buf:
            packets.append(buf)

        pool_workers = int(tts_cfg.get("max_concurrent_workers", DEFAULT_TTS_CONFIG["max_concurrent_workers"]))

        def _stream_ndjson():
            """Streams NDJSON sentence audio chunks sequentially as parallel workers finish synthesis."""
            t0 = time.perf_counter()
            emitted = 0
            failed_chunks = 0
            total = len(packets)
            stream_stop_ev = register_stop_event(session_id)
            futures = {}

            def _stopped_now() -> bool:
                return stream_stop_ev.is_set() or is_stop_requested(session_id)

            try:
                # Packet 0 runs immediately on this thread so the first voice chunk yields ASAP.
                if _stopped_now():
                    logger.info(f"[ENDPOINT /tts STREAM] Stop requested before chunk 0/{total} sid={redact_session_id(session_id)}")
                    yield json.dumps({"event": "stopped", "stopped": True}) + "\n"
                    return
                first_audio = synthesize_sentence_chunk(packets[0], lang, session_id=session_id, gender=gender)
                if _stopped_now():
                    logger.info(f"[ENDPOINT /tts STREAM] Stop requested after chunk 0/{total} sid={redact_session_id(session_id)}")
                    yield json.dumps({"event": "stopped", "stopped": True}) + "\n"
                    return
                if first_audio:
                    emitted += 1
                    yield json.dumps({
                        "sentence_index": emitted - 1,
                        "text": packets[0],
                        "audio_base64": first_audio,
                        "is_last": total == 1,
                    }) + "\n"
                else:
                    failed_chunks += 1

                remaining = packets[1:]
                if remaining:
                    window_size = min(TTS_STREAM_LOOKAHEAD_WINDOW, len(remaining))
                    pool = _get_tts_executor(pool_workers)
                    next_submit = 0
                    next_emit = 0

                    def _fill_window():
                        """Tops up the sliding lookahead synthesis window up to window_size concurrent futures."""
                        nonlocal next_submit
                        while next_submit < len(remaining) and len(futures) < window_size:
                            if _stopped_now():
                                break
                            p_idx = next_submit
                            futures[p_idx] = pool.submit(
                                synthesize_sentence_chunk,
                                remaining[p_idx],
                                lang,
                                session_id=session_id,
                                gender=gender,
                            )
                            next_submit += 1

                    _fill_window()
                    while next_emit < len(remaining):
                        if _stopped_now():
                            logger.info(f"[ENDPOINT /tts STREAM] Stop requested before chunk {next_emit + 1}/{total} sid={redact_session_id(session_id)}")
                            yield json.dumps({"event": "stopped", "stopped": True}) + "\n"
                            return
                        fut = futures.pop(next_emit, None)
                        if fut is None:
                            break
                        audio_b64 = fut.result()
                        if _stopped_now():
                            logger.info(f"[ENDPOINT /tts STREAM] Stop requested after chunk {next_emit + 1}/{total} sid={redact_session_id(session_id)}")
                            yield json.dumps({"event": "stopped", "stopped": True}) + "\n"
                            return
                        _fill_window()
                        if audio_b64:
                            emitted += 1
                            yield json.dumps({
                                "sentence_index": emitted - 1,
                                "text": remaining[next_emit],
                                "audio_base64": audio_b64,
                                "is_last": next_emit == len(remaining) - 1,
                            }) + "\n"
                        else:
                            failed_chunks += 1
                        next_emit += 1

                tts_ms = round((time.perf_counter() - t0) * 1000)
                logger.info(
                    f"[ENDPOINT /tts STREAM] Streamed {emitted}/{total} chunks (failed={failed_chunks}) in {tts_ms}ms (lang={lang}, sid={redact_session_id(session_id)})"
                )
                if failed_chunks > 0 and emitted == 0:
                    yield json.dumps({
                        "event": "error",
                        "error": "TTS_FAILED",
                        "failed_chunks": failed_chunks,
                        "total_chunks": total,
                        "tts_ms": tts_ms,
                    }) + "\n"
                elif failed_chunks > 0:
                    yield json.dumps({
                        "event": "partial",
                        "emitted_chunks": emitted,
                        "failed_chunks": failed_chunks,
                        "total_chunks": total,
                        "tts_ms": tts_ms,
                    }) + "\n"
                    yield json.dumps({"event": "done", "total_chunks": emitted, "failed_chunks": failed_chunks, "tts_ms": tts_ms}) + "\n"
                else:
                    yield json.dumps({"event": "done", "total_chunks": emitted, "tts_ms": tts_ms}) + "\n"
            except GeneratorExit:
                logger.info(f"[ENDPOINT /tts STREAM] Client disconnected sid={redact_session_id(session_id)}")
                return
            except Exception as e:
                tts_ms = round((time.perf_counter() - t0) * 1000)
                logger.error(f"[ENDPOINT /tts STREAM ERROR] Voice stream failed after {tts_ms}ms: {e}", exc_info=True)
                yield json.dumps({"event": "error", "error": "TTS_FAILED", "tts_ms": tts_ms}) + "\n"
            finally:
                for pending in futures.values():
                    pending.cancel()
                futures.clear()
                clear_stop(session_id, expected_event=stream_stop_ev)

        resp = Response(stream_with_context(_stream_ndjson()), mimetype="application/x-ndjson")
        resp.headers["Cache-Control"] = "no-cache, no-store, must-revalidate"
        resp.headers["X-Accel-Buffering"] = "no"
        return resp

    t0 = time.perf_counter()
    turn_stop_ev = register_stop_event(session_id) if chunked else None
    try:
        if chunked:
            payload = {"response": text, "lang": lang}
            _attach_sentence_audio_chunks(payload, lang, session_id)
            tts_ms = round((time.perf_counter() - t0) * 1000)
            logger.info(
                f"[ENDPOINT /tts POST] Synthesized {len(payload.get('audio_chunks') or [])} chunks in {tts_ms}ms (lang={lang}, sid={redact_session_id(session_id)})"
            )
            return jsonify({
                "audio": payload.get("audio"),
                "audio_chunks": payload.get("audio_chunks") or [],
                "stopped": bool(payload.get("stopped", False)),
                "tts_ms": tts_ms,
            }), 200

        audio_b64 = text_to_speech(text, lang, gender=gender)
        tts_ms = round((time.perf_counter() - t0) * 1000)
        logger.info(f"[ENDPOINT /tts POST] Synthesized voice in {tts_ms}ms (lang={lang}, text_len={len(text)})")
        return jsonify({"audio": audio_b64, "tts_ms": tts_ms}), 200
    except Exception as e:
        tts_ms = round((time.perf_counter() - t0) * 1000)
        logger.error(f"[ENDPOINT /tts ERROR] Voice synthesis failed after {tts_ms}ms: {e}", exc_info=True)
        return jsonify({"error": "TTS_FAILED", "audio": None}), 200
    finally:
        if chunked:
            clear_stop(session_id, expected_event=turn_stop_ev)


def register_chat_routes(app):
    """Registers chat Blueprint with the Flask app."""
    app.register_blueprint(chat_bp)
