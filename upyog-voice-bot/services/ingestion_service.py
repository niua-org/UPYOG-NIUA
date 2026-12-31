"""Fetch MDMS documents at startup and rebuild the FAISS cache when records change."""
import hashlib
import json
import logging
import os
from pathlib import Path
from urllib.parse import urlencode, urlsplit

import requests
from dotenv import load_dotenv

logger = logging.getLogger(__name__)
MODEL = "all-mpnet-base-v2"


def read_records(items, tenant, master):
    """Read FAQ rows and module-level Knowledge lists from an MDMS master."""
    if not isinstance(items, list):
        raise ValueError(f"Invalid VoiceBot.{master} response")

    records = []
    for item in items:
        if not isinstance(item, dict) or not isinstance(item.get("active"), bool):
            raise ValueError("Expected an MDMS record with a boolean active field")
        if not item["active"]:
            continue

        module = item.get("module", item.get("moduleName", ""))
        source = item.get("source", f"{master}.json")
        if not isinstance(module, str) or not isinstance(source, str) or not source.strip():
            raise ValueError("Invalid MDMS module or source")

        knowledge_items = item.get("Knowledge")
        if knowledge_items is not None:
            if not isinstance(knowledge_items, list):
                raise ValueError("Knowledge must be a list")
            for knowledge_item in knowledge_items:
                if isinstance(knowledge_item, str):
                    knowledge_text = knowledge_item
                elif isinstance(knowledge_item, dict):
                    knowledge_text = knowledge_item.get("knowledge")
                else:
                    knowledge_text = None
                if not isinstance(knowledge_text, str) or not knowledge_text.strip():
                    raise ValueError("Each Knowledge item must contain non-empty text")
                records.append(dict(question="", answer=knowledge_text.strip(), module=module.strip(),
                                    source=f"{tenant}/voice-bot/{source}"))
            continue

        answer = item.get("answer")
        question = item.get("question", "")
        if not answer and not str(question).strip():
            answer = item.get("data")
        if not isinstance(answer, str) or not answer.strip():
            raise ValueError("Expected an inline MDMS record with answer or data text")
        if not isinstance(question, str):
            raise ValueError("Invalid MDMS question")
        records.append(dict(question=question.strip(), answer=answer.strip(), module=module.strip(),
                            source=f"{tenant}/voice-bot/{source}"))

    return sorted(records, key=lambda row: json.dumps(row, sort_keys=True, ensure_ascii=False))


def search_url():
    """Use the same configured MDMS endpoint as the other UPYOG services."""
    from clients.upyog_client import _ep, get_current_base_url

    base = get_current_base_url()
    path = _ep.get("mdms_search")
    url = f"{base.rstrip('/')}/{path.lstrip('/')}" if base and path else ""
    if url:
        parsed = urlsplit(url)
        if (parsed.scheme not in {"http", "https"} or not parsed.hostname
                or parsed.username is not None or parsed.query or parsed.fragment):
            raise ValueError("Invalid MDMS search URL in UPYOG configuration")
    return url


class Knowledge:
    """Manage the active FAISS snapshot and the outcome of the startup sync."""
    def __init__(self):
        """Select a cache path for this tenant, model and MDMS endpoint."""
        from clients.upyog_client import get_current_environment_config

        self.search_url = search_url()
        # Use the state tenant from the same environment as the dropdowns.
        env = get_current_environment_config()
        self.tenant = env.get("state_tenant") or str(env.get("tenant_id") or "pg").split(".")[0]
        directory = Path(os.getenv("RAG_CACHE_DIR", Path(__file__).resolve().parents[1] / ".rag_cache"))
        # scope identifies the tenant, model and MDMS URL that this cache belongs to.
        self.scope = hashlib.sha256(f"{self.tenant}|{MODEL}|{self.search_url}".encode()).hexdigest()[:16]
        self.path = directory
        self.current = None
        self.sync_state = "pending"

    def retrieval_status(self):
        """Describe the available knowledge source and last sync result for retrieval logs."""
        if self.current is None:
            return "No MDMS index available"
        if not self.current.count:
            return "Empty MDMS index"
        return {
            "pending": "FAISS cache (first MDMS sync pending)",
            "failed": "FAISS cache (last MDMS sync failed, changes may be missing)",
            "synced": "FAISS cache (last MDMS sync successful)",
        }[self.sync_state]

    def reload(self):
        """Open the saved snapshot, retaining the current one if loading fails."""
        from services.faiss_cache import cache_lock
        if self.path.is_dir():
            with cache_lock(self.path):
                self._load_cache()

    def _load_cache(self):
        """Called with the directory locked for reading or writing."""
        from services.faiss_cache import FILENAME, Snapshot
        if not (self.path / FILENAME).exists():
            return
        self.current = Snapshot(self.path, self.scope)
        logger.info("[RAG] Loaded %s | records=%d | saved on %s",
                    os.path.relpath(self.path / "knowledge.faiss"), self.current.count, self.current.saved_at)

    def fetch_records(self):
        """Fetch all knowledge text in one MDMS search request, without file downloads."""
        if not self.search_url:
            raise ValueError("Configure the UPYOG base URL and endpoints.mdms_search in config.yml")
        # Fetch all configured JSON masters in one request.
        configured = os.getenv("MDMS_KNOWLEDGE_MASTERS", "UpyogFAQ,frs_knowledge,frs_smart_faq")
        masters = sorted({name.strip() for name in configured.split(",") if name.strip()})
        if not masters:
            raise ValueError("Set at least one MDMS_KNOWLEDGE_MASTERS name")
        from clients.upyog_client import api_client

        url = f"{self.search_url}?{urlencode({'tenantId': self.tenant})}"
        payload = {
            "RequestInfo": api_client.get_system_request_info(),
            "MdmsCriteria": {
                "tenantId": self.tenant,
                "moduleDetails": [{
                    "moduleName": "VoiceBot",
                    "masterDetails": [{"name": name} for name in masters],
                }],
            },
        }
        data = api_client.post(url, payload, timeout=(5, 30), allow_redirects=False)
        try:
            module = data["MdmsRes"]["VoiceBot"]
        except (KeyError, TypeError) as exc:
            raise ValueError("Missing VoiceBot module in MDMS") from exc
        rows = []
        summary = []
        # Keep the old cache if MDMS leaves out a requested master.
        for name in masters:
            if not isinstance(module, dict) or name not in module:
                raise ValueError(f"Missing VoiceBot.{name} in MDMS. Reload the masters")
            records = read_records(module[name], self.tenant, name)
            summary.append(f"{name}.json ({len(records)})")
            rows.extend(records)
        logger.info("[MDMS] _search | %d active records | %s", len(rows), ", ".join(summary))
        return rows

    def publish(self, load_model):
        """Reuse unchanged embeddings or publish a complete replacement from the search result."""
        rows = self.fetch_records()
        # Compare record content to detect changes.
        content = json.dumps(rows, sort_keys=True, ensure_ascii=False)
        # version is a fingerprint of the records. Matching versions let us reuse the vectors.
        version = hashlib.sha256(content.encode()).hexdigest()
        if self.current and self.current.version == version:
            logger.info("[MDMS] Content unchanged | Reusing %s | Embedding generation skipped",
                        os.path.relpath(self.path / "knowledge.faiss"))
            return
        if rows:
            reason = "Content changed" if self.current else "No usable cache"
            logger.info("[MDMS] %s | Generating embeddings and building FAISS index", reason)
        else:
            logger.info("[MDMS] No active knowledge records. Publishing an empty FAISS index.")
        # Manual ingestion only needs the model to generate new embeddings.
        encode = load_model().encode if rows else None
        from services.faiss_cache import write_snapshot
        self.current = write_snapshot(self.path, version, rows, encode, scope=self.scope)
        logger.info("[MDMS] Saved %s | embeddings=%d",
                    os.path.relpath(self.path / "knowledge.faiss"), self.current.index.ntotal)

    def sync_once(self, load_model):
        """Run one ingestion under an exclusive file lock shared by writers using this cache."""
        from services.faiss_cache import cache_lock
        with cache_lock(self.path, write=True):
            try:
                # Another worker may have updated the cache while we waited.
                self._load_cache()
            except Exception as exc:
                logger.warning("[MDMS] Cannot reuse cache (%s). Rebuilding from source.", exc)
            self.publish(load_model)

    def startup(self, model):
        """Sync once under the application startup lock and keep any usable cache on failure."""
        # Check MDMS once when this process starts.
        if self.sync_state != "pending":
            return
        try:
            logger.info("[MDMS] Startup sync | tenant=%s", self.tenant)
            self.sync_once(lambda: model)
            self.sync_state = "synced"
            logger.debug("[MDMS] Startup sync complete. Next check on restart.")
        except Exception as exc:
            self.sync_state = "failed"
            if isinstance(exc, (requests.ConnectionError, requests.Timeout)):
                reason = "Service unavailable (" + type(exc).__name__ + ")"
            elif isinstance(exc, requests.HTTPError) and exc.response is not None:
                reason = f"HTTP {exc.response.status_code}"
            else:
                reason = type(exc).__name__ if isinstance(exc, requests.RequestException) else str(exc)
            logger.warning("[MDMS] Startup sync failed. %s. Next check on restart.", reason.rstrip("."))
            if self.current is None:
                # Try reading the cache even if we cannot write to it.
                try:
                    self.reload()
                except Exception:
                    logger.warning("[RAG] Cannot open the saved FAISS cache.")
            if self.current is None:
                logger.warning("[MDMS] No cached index available. Document retrieval is unavailable.")
            else:
                logger.warning("[RAG] Using last FAISS cache | records=%d | saved on %s",
                               self.current.count, self.current.saved_at)


def main():
    """Run a one-time ingestion with python -m services.ingestion_service."""
    load_dotenv()
    logging.basicConfig(level=logging.INFO)
    # Load PyTorch before FAISS, just as the server does.
    from sentence_transformers import SentenceTransformer
    knowledge = Knowledge()
    knowledge.sync_once(lambda: SentenceTransformer(MODEL))
    print(f"{knowledge.current.count} records ready at {knowledge.path}")


if __name__ == "__main__":
    main()
