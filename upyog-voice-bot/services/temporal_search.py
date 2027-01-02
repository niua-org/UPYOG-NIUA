"""Reusable, config-driven temporal filter extraction and record search engine."""

import json
import logging
import re
from datetime import date
from typing import Any, Callable, Dict, List, Optional

from langchain_core.messages import AIMessage

from prompts.workflow_prompts import build_past_record_filter_prompt
from storage.qdrant_manager import MemoryManager
from storage.redis_manager import build_search_context_key, get_search_context, save_search_context

logger = logging.getLogger(__name__)


def check_temporal_clarification(payload: dict) -> Optional[str]:
    """Returns a clarification prompt if temporal extraction is ambiguous, invalid, or inverted."""
    if not isinstance(payload, dict):
        return None
    if payload.get("needs_clarification") or payload.get("temporal_state") in ("ambiguous", "unresolved"):
        return str(payload.get("clarification_question") or "Could you clarify the date or date range?").strip()
    for k in ("date_str", "date_from", "date_to"):
        if payload.get(k) is not None:
            try:
                if date.fromisoformat(payload[k]).isoformat() != payload[k]:
                    raise ValueError("Noncanonical date")
            except (ValueError, TypeError):
                return f"The date '{payload[k]}' doesn't look valid. Could you please share a valid date (YYYY-MM-DD)?"
    df, dt = payload.get("date_from"), payload.get("date_to")
    return f"The start date ({df}) is after the end date ({dt}). Could you please clarify the date range?" if (df and dt and str(df) > str(dt)) else None


def matches_record_filters(record: dict, filters: dict, id_key: str, date_extractor: Callable[[dict, Optional[str]], List[str]], id_field: str = "bookingNo", status_field: str = "status") -> bool:
    """Applies ID, exact status, and temporal date/range filters locally."""
    if filters.get(id_key):
        req_id = str(filters[id_key]).strip().lower()
        rec_id = str(record.get(id_field) or "").strip().lower()
        if req_id != rec_id:
            return False
    if filters.get("status"):
        req_st = str(filters["status"]).strip().lower()
        rec_st = str(record.get(status_field) or "").strip().lower()
        if req_st != rec_st:
            return False
    d_str, d_from, d_to = filters.get("date_str"), filters.get("date_from"), filters.get("date_to")
    if not (d_str or d_from or d_to):
        return True
    dates = [d for d in date_extractor(record, filters.get("date_attribute")) if re.fullmatch(r"\d{4}-\d{2}-\d{2}", d)]
    return (d_str in dates) if d_str else any((not d_from or d >= d_from) and (not d_to or d <= d_to) for d in dates)


def merge_search_filters(extracted: dict, previous_filters: dict, id_key: str, pending_clarify: bool = False) -> Dict[str, Any]:
    """Merges extracted filters with previous context without leaking stale IDs, statuses, or date boundaries."""
    date_keys = ("date_str", "date_from", "date_to")
    # A status-only reply can refine the previous search unless it asks for all or latest records.
    is_all_or_latest = any(bool(extracted.get(k)) for k in ("latest_only", "all_bookings", "all_complaints", "all_records"))
    is_refinement = pending_clarify or extracted.get("is_followup") is True or (bool(extracted.get("status") or extracted.get("date_attribute")) and not any(extracted.get(k) for k in date_keys) and not extracted.get(id_key) and not is_all_or_latest)
    if extracted.get("temporal_state") == "unfiltered" and not is_refinement:
        return {k: extracted[k] for k in (id_key, "status") if extracted.get(k)}
    active = dict(previous_filters) if is_refinement else {}
    # Replace the entire date window so a new bound cannot inherit an unrelated old bound.
    if any(extracted.get(k) for k in date_keys):
        for k in date_keys:
            active.pop(k, None)
        if not extracted.get("date_attribute"):
            active.pop("date_attribute", None)
    for k in (*date_keys, "date_attribute", id_key, "status"):
        if extracted.get(k) is not None:
            active[k] = extracted[k]
    # Exact date takes precedence over any inherited range bounds
    if active.get("date_str"):
        for k in ("date_from", "date_to"):
            active.pop(k, None)
    return active


def execute_temporal_search(
    *,
    state: dict,
    service_key: str,
    cfg: dict,
    llm: Any,
    fetch_page_fn: Callable[[str, dict, int, int, bool, bool], Any],
    date_extractor: Callable[[dict, Optional[str]], List[str]],
    draft: dict,
    draft_key: str,
    ui_tag: str,
    input_type: str,
    record_label: str,
    id_key: str = "booking_id",
    config_prefix: Optional[str] = None,
    fallback_id: Optional[str] = None,
    detail_formatter: Optional[Callable[[dict], Optional[str]]] = None,
) -> Dict[str, Any]:
    """Runs centralized temporal filter extraction, dynamic pagination, local filtering, and UI formatting."""
    messages = state.get("messages", [])
    phone_number, session_id = state.get("phone_number", "default"), state.get("session_id", "default")
    user_msg = messages[-1].content if messages else ""
    search_ctx_key = build_search_context_key(phone_number, session_id)
    existing_ctx = state.get("search_context") or get_search_context(search_ctx_key) or {}
    same_service = (existing_ctx.get("service") == service_key
                    and existing_ctx.get("session_id") == session_id)
    prev_filters = dict(existing_ctx.get("filters") or {}) if same_service else {}
    pending_clarify = bool(existing_ctx.get("pending_clarification")) and same_service

    # Step A: LLM filter extraction & temporal validation
    hist_snippets = [str(m.content) for m in messages[-5:-1] if getattr(m, "content", None)]
    prompt = build_past_record_filter_prompt(service_key=service_key, user_msg=user_msg, conversation_history=hist_snippets, previous_filters=prev_filters)

    prompt += ("\nReturn JSON with is_followup (boolean: true only for continuation/refinement of prior search), "
               "response_mode (list or detail), and summary_label (short heading in the user's language "
               "describing the final intended filters). For a fresh search do not inherit previous filters. "
               "For a follow-up return only changed filters; use temporal_state=resolved for retaining prior filters. "
               "Use unfiltered only when explicitly resetting filters or requesting a fresh unfiltered search. "
               "Do not invent festival dates; ask for clarification if uncertain.")
    extracted = None
    try:
        if llm:
            res = llm.invoke([{"role": "user", "content": prompt}])
            cleaned = res.content.strip().replace("```json", "").replace("```", "").strip()
            m = re.search(r"\{.*\}", cleaned, re.DOTALL)
            parsed = json.loads(m.group(0) if m else cleaned)
            if isinstance(parsed, dict):
                extracted = parsed
    except Exception as err:
        logger.error(f"[{service_key} search] LLM filter extraction error: {err}")

    if extracted is None:
        if fallback_id:
            extracted = {"temporal_state": "unfiltered", id_key: fallback_id}
        else:
            clarify_msg = f"I couldn't understand the search filter or date range. Could you please specify the date, {record_label} ID, or say 'all {record_label}s'?"
            save_search_context(search_ctx_key, {"service": service_key, "session_id": session_id, "pending_clarification": True, "filters": prev_filters})
            return {"messages": [AIMessage(content=clarify_msg)], draft_key: draft, "missing_fields": [], "input_type": "text", "options": []}

    clarify = check_temporal_clarification(extracted)
    active_filters = merge_search_filters(extracted, prev_filters, id_key, pending_clarify)
    if fallback_id and not active_filters.get(id_key):
        active_filters[id_key] = fallback_id
    clarify = clarify or check_temporal_clarification(active_filters)
    if clarify or extracted.get("temporal_state") in ("ambiguous", "unresolved"):
        preserved = {k: active_filters[k] for k in (id_key, "status", "date_attribute") if active_filters.get(k)}
        clarify_msg = clarify or "Could you please clarify the exact date or date range you want to search?"
        save_search_context(search_ctx_key, {"service": service_key, "session_id": session_id, "pending_clarification": True, "filters": preserved})
        return {"messages": [AIMessage(content=clarify_msg)], draft_key: draft, "missing_fields": [], "input_type": "text", "options": []}

    # Step B: Config-driven dynamic limits & conditional pagination
    sd_cfg = (cfg.get("upyog") or {}).get("search_defaults") or {}
    prefix = config_prefix or service_key
    recent_limit = int(sd_cfg.get(f"{prefix}_recent_limit") or 10)
    filtered_page_size = int(sd_cfg.get(f"{prefix}_filtered_page_size") or sd_cfg.get(f"{prefix}_filtered_limit") or 100)
    filtered_max_pages = int(sd_cfg.get(f"{prefix}_filtered_max_pages") or 2)
    max_cards = int(sd_cfg.get(f"{prefix}_max_cards") or 20)
    id_field = sd_cfg.get(f"{prefix}_id_field") or "bookingNo"
    status_field = sd_cfg.get(f"{prefix}_status_field") or "status"

    # A filtered latest search may need several pages before finding its first match.
    is_latest = bool(extracted.get("latest_only"))
    is_all = any(bool(extracted.get(k)) for k in ("all_bookings", "all_complaints", "all_records"))
    has_filters = any(active_filters.get(k) for k in ("date_str", "date_from", "date_to", id_key, "status"))
    if is_latest and not has_filters:
        page_size, max_pages = 1, 1
    elif has_filters or is_all:
        page_size, max_pages = filtered_page_size, filtered_max_pages
    else:
        page_size, max_pages = recent_limit, 1

    api_error, matched, incomplete, pages_fetched, total_fetched = None, [], False, 0, 0
    try:
        logger.info(f"[{service_key} search] Fetching (limit={page_size}, max_pages={max_pages})")
        for page_idx in range(max_pages):
            # The final argument enables verbose API logs only for page zero.
            parsed_page = fetch_page_fn(phone_number, active_filters, page_size, page_idx * page_size, (is_latest and not has_filters), page_idx == 0)
            if isinstance(parsed_page, dict) and parsed_page.get("error"):
                api_error = parsed_page.get("message") or parsed_page["error"]
                break
            if not isinstance(parsed_page, list):
                api_error = "Malformed API response"
                break
            if not parsed_page:
                break
            pages_fetched += 1
            total_fetched += len(parsed_page)
            matched.extend(rec for rec in parsed_page if matches_record_filters(rec, active_filters, id_key, date_extractor, id_field, status_field))
            if len(parsed_page) < page_size:
                break
            if len(matched) >= max_cards or (is_latest and matched) or page_idx == max_pages - 1:
                incomplete = not is_latest
                break
        logger.info(f"[{service_key} search] Summary: pages={pages_fetched}, fetched={total_fetched}, matched={len(matched)}, incomplete={incomplete}")
    except Exception as err:
        logger.error(f"[{service_key} search] Error: {err}")
        api_error = str(err)

    # Even an exception with an empty message must bypass the no-results response.
    if api_error is not None:
        message = (
            "I'm facing a temporary issue while fetching your booking. Please try again shortly."
            if service_key == "adv_booking"
            else f"I encountered a temporary issue while fetching your {record_label}s from UPYOG. Please try again shortly."
        )
        return {"messages": [AIMessage(content=message)], draft_key: draft, "missing_fields": []}

    incomplete = incomplete or (not is_latest and len(matched) > max_cards)
    matched = [matched[0]] if (is_latest and matched) else matched[:max_cards]
    save_search_context(search_ctx_key, {"service": service_key, "session_id": session_id, "pending_clarification": False, "filters": active_filters})

    if not matched:
        if incomplete:
            resp = f"I checked your most recent {total_fetched} {record_label}s and didn't find a match. Please narrow your search with a {record_label} ID or status."
        elif active_filters.get(id_key):
            resp = f"No {record_label} found matching ID **{active_filters[id_key]}**."
        else:
            resp = f"I couldn't find any {record_label}s matching your request."
        out_type, out_opts = "text", []
    else:
        detail_resp = detail_formatter(matched[0]) if detail_formatter and extracted.get("response_mode") == "detail" and len(matched) == 1 else None
        if detail_resp:
            resp = detail_resp
        else:
            summary_label = str(extracted.get("summary_label") or "").strip().rstrip(":")
            header = f"{summary_label}:" if summary_label else (f"Details for {record_label.title()} ID `{active_filters[id_key]}`:" if active_filters.get(id_key) else f"Matching {record_label}s:")
            resp = f"{header}\n<{ui_tag} data='{json.dumps(matched)}' />"
            if incomplete:
                resp += f"\n\nShowing {len(matched)} matching {record_label}s from your most recent {total_fetched} records."
        out_type, out_opts = input_type, matched

    MemoryManager.save_long_term_interaction(phone_number=phone_number, role="user", content=user_msg)
    MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp.split(f"<{ui_tag}", 1)[0].strip())
    return {"messages": [AIMessage(content=resp)], draft_key: draft, "missing_fields": [], "input_type": out_type, "options": out_opts}
