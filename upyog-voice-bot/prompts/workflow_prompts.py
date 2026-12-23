# ============== WORKFLOW & FORM EXTRACTION PROMPTS ==============
import json
import re
from datetime import datetime, timedelta, timezone
from typing import List, Dict, Any, Optional
from zoneinfo import ZoneInfo


def get_timezone(tz_name: str = "Asia/Kolkata"):
    """Returns ZoneInfo for tz_name, falling back to IST (+05:30)."""
    try:
        return ZoneInfo(tz_name)
    except Exception:
        return timezone(timedelta(hours=5, minutes=30))


def build_temporal_understanding_section(
    active_service: str = "adv_booking",
    available_operations: Optional[List[str]] = None,
    draft: Optional[Dict[str, Any]] = None,
    conversation_history: Optional[List[str]] = None,
    previous_filters: Optional[Dict[str, Any]] = None,
    tz_name: Optional[str] = None,
) -> str:
    """Builds a compact, operation-aware Universal Temporal Understanding prompt block."""
    # Anchor relative dates (today, last week, etc.) to the configured local timezone
    timezone_name = tz_name or "Asia/Kolkata"
    current_dt = datetime.now(get_timezone(timezone_name))
    operations = set(available_operations or [])
    is_search = bool(operations & {"search", "filter", "track", "summarize"})

    context_lines = [f"- Ref: {current_dt.strftime('%Y-%m-%d %A %H:%M')} {timezone_name} | Service: {active_service}"]
    if not is_search and isinstance(draft, dict):
        draft_dates = {k: v for k, v in draft.items() if v and re.fullmatch(r"\d{4}-\d{2}-\d{2}", str(v).strip())}
        if draft_dates:
            context_lines.append(f"- Draft dates: {json.dumps(draft_dates)}")
    # Prior search dates should only influence record lookups, never a new application.
    if is_search and previous_filters:
        context_lines.append(f"- Prev filters: {json.dumps(previous_filters, ensure_ascii=False)}")
    if conversation_history:
        context_lines.append(f"- Recent: {json.dumps(conversation_history[-3:], ensure_ascii=False)}")

    if is_search:
        op_rules = (
            "- Search mode: set `date_str` or `date_from`/`date_to` (past or future dates/ranges allowed; "
            "`till now`->today, `since Jan`->Jan 1..today); distinguish calendar periods vs rolling durations; "
            "map status words/phrases (before or after 'booking'/'complaint', e.g. 'booking created') to `status`; "
            "always use `date_attribute='bookingDate'` unless explicitly asking for `startDate`/`endDate` or when submitted/filed/applied (`createdDate`, never from 'created'); "
            "reuse Prev filters ONLY for clarifications or refinements, never for new independent searches. "
            "`temporal_state`: `resolved` | `unfiltered` (`recent`->`latest_only:false,all_bookings:false`; "
            "`latest`->`latest_only:true`; `all`->`all_bookings:true`) | `ambiguous` | `unresolved`."
        )
    else:
        op_rules = (
            "- Create/update mode: map resolved `YYYY-MM-DD` dates to expected date fields; "
            "keep `selected_slots` dates if present. `temporal_state`: `resolved` | `ambiguous` | `unresolved`."
        )

    return "\n".join([
        "## Temporal Rules",
        *context_lines,
        "- Resolve absolute, relative, contextual, range, and duration expressions across EN/HI/Hinglish using Ref (never invent dates).",
        op_rules,
        (
            "- Ambiguity: queries may target past OR future dates; if an expression has multiple valid meanings "
            "without clear tense/context (e.g. yesterday vs. tomorrow, or modifier without a time unit), "
            "NEVER assume past—set `temporal_state`: `ambiguous`, `needs_clarification`: true, "
            "concise `clarification_question` in user's language (no known-info re-asks), date fields null."
        ),
        "- Preserve raw phrase in `temporal_expression` (or null).",
    ])


# ─── Advertisement Booking Prompts ───────────────────────────────────

def build_adv_extract_prompt(
    llm_extractable_fields: List[str],
    schema_hints: Dict[str, str],
    draft_booking: Dict[str, Any],
    last_assistant_msg: str,
    user_msg: str,
    conversation_history: Optional[List[str]] = None,
) -> str:
    """Builds prompt for extracting advertisement booking form fields from user messages."""
    has_extractable_date = (
        not draft_booking.get("selected_slots")
        and any(f in ("start_date", "end_date") or "YYYY-MM-DD" in str(schema_hints.get(f, "")) for f in llm_extractable_fields)
    )

    temporal_block = ""
    temporal_keys_note = ""
    if has_extractable_date:
        temporal_block = "\n" + build_temporal_understanding_section(
            active_service="adv_booking",
            available_operations=["create", "update"],
            draft=draft_booking,
            conversation_history=conversation_history,
        ) + "\n"
        temporal_keys_note = " (plus optional `temporal_state`, `temporal_expression`, `needs_clarification`, `clarification_question`)"

    return f"""Extract updated or newly specified UPYOG Advertisement Booking fields from the user message.
Target fields: {json.dumps(llm_extractable_fields)}
Hints: {json.dumps(schema_hints)}
Collected draft: {json.dumps(draft_booking, ensure_ascii=False)}
Last question: "{last_assistant_msg}"
User message: "{user_msg}"
{temporal_block}
Rules:
- Return null for any field not mentioned or unchanged.
- Use "Last question" to resolve short replies like "Yes"/"No" (e.g., `nightLight`).
- Return object-valued fields using the keys in Hints.
- For `addType`, extract only specific types (Hoarding, Unipole, Kiosk, Banner), never generic words like "ad"/"advertisement".
- NEVER extract temporal/date words in any language (e.g. tomorrow, today, kal, aaj, parso, कल, आज, परसों) as `location` or `addType`; always map them to date fields (`start_date`/`end_date`).

Reply ONLY with valid JSON for the target fields{temporal_keys_note}."""


def build_adv_question_prompt(
    draft_booking: Dict[str, Any],
    field_label: str,
    options: List[str],
    user_msg: str,
    lang_rule: str
) -> str:
    """Builds prompt for generating natural, conversational questions for the next missing ad booking field."""
    return f"""You are a conversational UPYOG advertisement booking concierge.
Collected so far: {json.dumps({k: v for k, v in draft_booking.items() if v})}
Your task: Ask the user to provide the next missing field: "{field_label}".
Available options for this field: {json.dumps(options) if options else "None (free text/date/upload)"}

User just said: "{user_msg}"

Instructions:
1. Language: {lang_rule}
2. Generate a natural, polite, conversational question asking for the "{field_label}".
3. Note: "Advertisement Type" refers to outdoor municipal advertising structure types (such as Hoarding, Unipole, Kiosk, Billboard, Banner, Poster, Digital Screen). NEVER ask about or refer to media file formats like videos, images, or audio formats.
4. Note: "Applicant Address" or "Address" refers to the citizen's personal communication or residential/office address, NOT the billboard or advertisement site location.
5. Do NOT say "Hello" unless the user explicitly greeted you.
6. NEVER repeat or confirm what the user just selected. 
7. DO NOT list the available options in the text (the UI will handle that).
8. Maintain a formal, polite, professional tone. Never use informal or familial terms of address.
9. Output ONLY the conversational question text."""


_SEARCH_FILTER_SPECS = {
    "adv_booking": {
        "label": "bookings",
        "id_key": "booking_id",
        "id_hint": "ADV-... or partial digits or null",
        "status_hint": "BOOKED (Advertisement Booked)|BOOKING_CREATED (Booking Created / Booking In Progress)|PENDING_FOR_PAYMENT|BOOKING_EXPIRED|CANCELLED|null",
        "all_key": "all_bookings",
        "date_attr_field": '"date_attribute": "bookingDate|startDate|endDate|createdDate|null", ',
    },
    "grievance": {
        "label": "complaints",
        "id_key": "complaint_id",
        "id_hint": "PG-PGR-... or PGR-... or null",
        "status_hint": "PENDINGFORASSIGNMENT|PENDINGATLME|RESOLVED|CLOSED|REJECTED|null",
        "all_key": "all_complaints",
        "date_attr_field": "",
    },
}


def build_past_record_filter_prompt(
    service_key: str,
    user_msg: str,
    conversation_history: Optional[List[str]] = None,
    previous_filters: Optional[Dict[str, Any]] = None,
) -> str:
    """Builds a generic temporal/status/ID filter extraction prompt for any UPYOG search service."""
    spec = _SEARCH_FILTER_SPECS.get(service_key, _SEARCH_FILTER_SPECS["adv_booking"])
    temporal_block = build_temporal_understanding_section(
        active_service=service_key,
        available_operations=["search", "filter", "track", "summarize"],
        conversation_history=conversation_history,
        previous_filters=previous_filters,
    )

    schema = {
        "temporal_state": "resolved|ambiguous|unresolved|unfiltered",
        "date_str": "YYYY-MM-DD or null",
        "date_from": "YYYY-MM-DD or null",
        "date_to": "YYYY-MM-DD or null",
    }
    if spec["date_attr_field"]:
        schema["date_attribute"] = "bookingDate|startDate|endDate|createdDate|null"
    schema.update({
        spec["id_key"]: spec["id_hint"],
        "status": spec["status_hint"],
        "latest_only": False,
        spec["all_key"]: False,
        "temporal_expression": "raw phrase or null",
        "summary_label": "short natural phrase in user's language for the applied filters (e.g. 'your bookings from last week') or null",
        "needs_clarification": False,
        "clarification_question": "concise question or null",
    })

    return f"""Extract temporal search filters, status, or IDs from this query to search {spec["label"]}.
Query: '{user_msg}'

{temporal_block}

Return ONLY valid JSON:
{json.dumps(schema)}"""

def build_grievance_extract_prompt(
    remaining_missing: List[str],
    schema_hints: Dict[str, str],
    collected_str: str,
    last_ai: str,
    user_msg: str
) -> str:
    """Builds prompt for extracting grievance form fields (category, locality, description)."""
    return f"""You are a data extraction AI for UPYOG Grievance filing.
Extract missing form field values from the user's message.

Missing fields: {json.dumps(remaining_missing)}
Field hints & valid options: {json.dumps(schema_hints)}
Already collected fields: {collected_str}
Bot's last question: "{last_ai}"
User's message: "{user_msg}"

Rules:
1. Extract every missing field that can be determined from this message, even when several details are given together.
2. Infer the complaint category from the meaning of the issue and return its exact name from the valid options. For example, water not reaching a home is a water-supply complaint if that option is available.
3. For 'sub_category', return a value only when it exactly matches an option valid for the selected category. Never invent category or subcategory options.
4. For 'locality', extract the clean base area or locality name without filler words or sub-block numbers (e.g. if the user says 'near Model Town block A' or 'Model Town phase 1', extract 'Model Town'). If the user mentions any other area (e.g. 'Sector 14'), extract the clean area name as text. Never return null if an area was mentioned.
5. For 'description', rewrite the reported issue as one concise, standalone sentence in the user's language. Remove filing instructions, use collected details when relevant, and never add facts.
6. Return null for a field that cannot be determined from the user's message.
7. NEVER extract meta or navigation words like 'continue', 'resume', 'draft', 'show drafts', 'my drafts' as any field value.

Return exactly one valid JSON object with only the requested fields. Do not include Markdown fences or other text.
{{{', '.join(f'"{f}": "extracted value or null"' for f in remaining_missing)}}}"""


def build_grievance_question_prompt(
    draft: Dict[str, Any],
    field_label: str,
    field_id: str,
    options: List[str],
    user_msg: str,
    lang_rule: str
) -> str:
    """Builds prompt for generating natural questions for the next missing grievance field."""
    return f"""You are a UPYOG grievance filing assistant collecting a specific form field.
Collected so far: {json.dumps({k: v for k, v in draft.items() if v and not k.startswith("_")})}
Next field to collect: "{field_label}" (field id: "{field_id}")
Available options: {json.dumps(options) if options else "Free text -- user can type anything"}
User's last message: "{user_msg}"

CRITICAL INSTRUCTIONS:
1. Language: {lang_rule}
2. Ask ONLY for the "{field_label}" field. Do NOT ask anything else.
3. Do NOT ask follow-up questions about duration, impact, or history.
4. Do NOT list the options in text (the UI dropdown will show them).
5. If field is 'description': ask the user to briefly describe the problem they are facing.
6. Keep it to 1-2 sentences. Output ONLY the question, nothing else.
7. Use **bold** for the field name when mentioning it.
8. Maintain a formal, polite, professional tone. Never use informal or familial terms of address."""


# ─── Address Parser Prompt ──────────────────────────────────────────

def build_address_parser_prompt(address_str: str) -> str:
    """Builds prompt for parsing full address strings into structured postal and locality attributes."""
    return f"""You are a strict data parser for UPYOG addresses.
Given this full address: "{address_str}"
Extract these fields as a JSON object:
- "pincode": 6-digit postal code (e.g. "110001", "180091")
- "city": city name
- "locality": locality name
- "streetName": street name
- "houseNo": house number or building number (e.g. "E-56", "23")
- "landmark": landmark if present, else null

Reply with ONLY the valid JSON object (no markdown, no other text)."""
