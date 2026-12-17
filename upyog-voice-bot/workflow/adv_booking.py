import json
import logging
import re
from typing import Dict, Any, List, Optional
import os
import yaml

from langchain_core.messages import SystemMessage, AIMessage, HumanMessage
from langgraph.graph import StateGraph, END, START
from services.llm_client import get_unified_chat_model


from storage.qdrant_manager import MemoryManager, shared_memory
from prompts.workflow_prompts import (
    build_adv_extract_prompt,
    build_adv_question_prompt,
    build_adv_past_booking_filter_prompt,
)
from services.nlu_lexicon import (
    is_bare_negation,
    is_start_new_workflow,
    is_generic_service_initiation,
    is_explicit_cancel,
    EXCLUDED_FIELD_WORDS,
    NIGHTLIGHT_YES_VALUES,
    NIGHTLIGHT_NO_VALUES
)

from services.validator import validate_field

from workflow.base_state import BaseAgentState
from workflow.workflow_helper import (
    parse_consent_response,
    make_consent_node,
    consent_router,
    build_consent_node,
    is_workflow_initiation,
)
# BaseAgentState = The universal "ID Card" (TypedDict) for all modules. Contains messages, phone, session_id etc.

logger = logging.getLogger(__name__)

llm = get_unified_chat_model(temperature=0)

# ==========================================
# STATE
# ==========================================
class AdvBookingState(BaseAgentState):
    # Extends BaseAgentState (adds 2 new fields specific to Advertisement booking)

    draft_booking: Dict[str, Any]
    # draft_booking = Temporary storage for all collected form data during the conversation.
    # Example: {"addType": "Hoarding", "location": "Jor Bagh", "start_date": "2026-08-01"}
    # It starts empty {} and gets filled field by field as user answers questions.

    missing_fields: List[str]
    # missing_fields = List of field names not yet collected from the user.
    # Example: ["faceArea", "start_date", "end_date"] means these 3 are still needed.

from mcp_tools import create_booking, mdms_get, slot_search, search_ads


def get_adv_cancellation_message(user_language: str = "en") -> str:
    """Returns localized advertisement booking cancellation confirmation message."""
    from services.chat_handlers import _load_system_messages
    sys_msgs = _load_system_messages()
    cfg = sys_msgs.get("cancellation", {}).get("adv_booking", {})
    if user_language == "hi":
        return cfg.get("hi", "आपकी विज्ञापन बुकिंग रद्द कर दी गई है। पोर्टल पर कोई आवेदन दर्ज नहीं किया गया है।\n\nयदि आप किसी अन्य सेवा में सहायता चाहते हैं, तो कृपया मुझे बताएं।")
    return cfg.get("en", "Your advertisement booking has been cancelled. No submission was made to the portal.\n\nIf you would like help with any other service, please let me know.")


def match_option(user_text: str, options_list: list) -> Optional[str]:
    """
    Matches user input deterministically against a candidate list of options.

    Evaluation order:
    1. Digit/index references (e.g., '1', 'Option 2').
    2. Exact case-insensitive match or whitespace/underscore normalized match.
    3. Whole-word regex match (e.g. option appears as a distinct word in user input).
    4. Substring fallback: Requires minimum length of 3 characters, must match
       options uniquely. If multiple options match or text is too short, returns None
       to avoid ambiguous or false positive extractions.
    """
    if not options_list or not user_text:
        return None
    clean_t = user_text.strip().lower()
    norm_t = re.sub(r'[\s_]+', '', clean_t)

    # 1. Digit / option index match (e.g. "1", "Option 1")
    idx_match = re.match(r'^(?:option\s*)?(\d+)$', clean_t)
    if idx_match:
        idx = int(idx_match.group(1)) - 1
        if 0 <= idx < len(options_list):
            return options_list[idx]

    # 2. Exact text or normalized match
    for opt in options_list:
        clean_opt = str(opt).strip().lower()
        if clean_t == clean_opt or norm_t == re.sub(r'[\s_]+', '', clean_opt):
            return opt

    # 3. Whole-word regex match if option appears as a distinct word in user input
    word_matches = [
        opt for opt in options_list
        if re.search(rf'\b{re.escape(str(opt).strip().lower())}\b', clean_t)
    ]
    if len(word_matches) == 1:
        return word_matches[0]

    # 4. Substring match fallback: require at least 3 characters and unique match
    if len(clean_t) >= 3 and len(clean_t.split()) <= 4:
        candidates = [
            opt for opt in options_list
            if clean_t in str(opt).strip().lower() or re.sub(r'[\s_]+', '', str(opt).strip().lower()) in norm_t
        ]
        if len(candidates) == 1:
            return candidates[0]

    return None

_match_option = match_option

# Fetches dropdown options (like AdType or Location) directly from the UPYOG master database
def _mdms_get(module_name: str, master_name: str) -> List[str]:
    try:
        result = mdms_get(module_name, master_name)
        return result if result else []
    except Exception as e:
        logger.error(f"mdms_get({module_name},{master_name}) failed: {e}")
        return []

# Checks with the UPYOG API to see which dates and spaces are actually available for booking
def _slot_search(draft: dict, phone_number: str = "default") -> list:
    if not isinstance(draft, dict):
        draft = {}
    from mcp_tools import slot_search
    from datetime import datetime
    start = draft.get("start_date", "")
    end = draft.get("end_date") or start
    try:
        raw = slot_search(
            addType=draft.get("addType", ""),
            faceArea=draft.get("faceArea", ""),
            location=draft.get("location", ""),
            start_date=start,
            end_date=end,
            nightLight=str(draft.get("nightLight", "No")).lower() == "yes",
            phone_anchor=phone_number if (phone_number and phone_number != "default") else None
        )
        data = json.loads(raw) if isinstance(raw, str) else raw
        if not data:
            raise ValueError("Empty slot result from API")
        
        today_str = datetime.now().strftime("%Y-%m-%d")

        # Normalize to frontend field names: type, area, light, date, status
        normalized = []
        seen = set()
        for slot in data:
            s_date = slot.get("fromDate") or slot.get("bookingStartDate") or slot.get("date") or start
            if not s_date or str(s_date).strip() <= today_str:
                # Exclude today's slot and past dates
                continue
            if s_date in seen:
                continue
            seen.add(s_date)
            normalized.append({
                "type": slot.get("addType") or slot.get("type") or draft.get("addType", ""),
                "area": slot.get("faceArea") or slot.get("area") or draft.get("faceArea", ""),
                "light": slot.get("nightLight") or slot.get("light") or draft.get("nightLight", "No"),
                "date": s_date,
                "status": slot.get("status", "Available")
            })
        return normalized
    except Exception as e:
        logger.error(f"slot_search failed: {e}")
        return []

# ==========================================
_this_dir = os.path.dirname(os.path.abspath(__file__)) 
config_path = os.path.join(os.path.dirname(_this_dir), "config.yml")
if not os.path.exists(config_path):
    config_path = os.path.join(_this_dir, "config.yml")

try:
    with open(config_path, "r", encoding="utf-8") as f:
        _raw_cfg = yaml.safe_load(f)
except Exception as e:
    logger.error(f"Failed to load config.yml: {e}")
    _raw_cfg = {}

adv_form_cfg = _raw_cfg.get("forms", {}).get("adv_booking", {})
FORM_FIELDS = adv_form_cfg.get("fields", [])

ALL_FIELDS = [f["id"] for f in FORM_FIELDS]
SEARCH_FIELDS = ["addType", "location", "faceArea", "start_date", "end_date", "nightLight"]
FIELD_HINTS = {f["id"]: f.get("label", f["id"]) for f in FORM_FIELDS}

# Looks at what we have so far, and figures out the very next question we need to ask the user
def get_next_step(draft: dict) -> dict:
    if not isinstance(draft, dict):
        draft = {}

    # If a field just failed validation, ask for that field first before moving to the other missing fields.
    for f_id in draft.get("_failed_fields", []):
        if not draft.get(f_id):
            failed_step = next((f for f in FORM_FIELDS if f["id"] == f_id), None)
            if failed_step:
                return failed_step
        
    for field in FORM_FIELDS:
        if not draft.get(field["id"]):
            return field
    return {}


# ==========================================
# MULTI-NODE LANGGRAPH REFACTOR
# ==========================================

# Checks if the user is clicking UI buttons (canceling, resuming, or uploading documents) before talking to the AI
def intent_and_ui_node(state: AdvBookingState) -> dict:
    """Processes incoming UI actions, slot choices, file uploads, and control commands.

    Inspects the latest user message for structured JSON payloads (slot reservations,
    uploaded document identifiers), UI control tags (cancel/resume), and user inputs,
    updating the draft booking state and routing indicators accordingly.

    Args:
        state (AdvBookingState): The current LangGraph state dictionary containing messages,
            draft_booking, phone_number, and missing_fields.

    Returns:
        dict: State updates containing modified messages, draft_booking, and control flags.
    """
    # 1. Fetch current chat history and user's phone number from the state memory
    messages = state.get("messages", [])
    phone_number = state.get("phone_number", "default")
    
    # 2. Get the current draft booking data (if any), ensuring it's a valid dictionary
    raw_draft = state.get("draft_booking")
    draft_booking = dict(raw_draft) if isinstance(raw_draft, dict) else {}
    draft_booking.pop("_cancelled", None)
    draft_booking.pop("_confirmed", None)
    if not all(draft_booking.get(f) for f in ALL_FIELDS):
        draft_booking.pop("_awaiting_confirm", None)
        
    # 3. Extract the very last message sent by the user
    user_msg = messages[-1].content if messages else ""
    
    # 7. Check if the frontend UI sent us a hidden JSON payload containing Slot selections (starts with [ )
    if user_msg.strip().startswith("[") and user_msg.strip().endswith("]"):
        try:
            parsed = json.loads(user_msg.strip())
            if isinstance(parsed, list) and len(parsed) > 0:
                # 8. Normalize the field names in case the frontend sent capitalized keys
                for slot in parsed:
                    if "Ad Type" in slot and "type" not in slot: slot["type"] = slot["Ad Type"]
                    if "Face Area" in slot and "area" not in slot: slot["area"] = slot["Face Area"]
                    if "Night Light" in slot and "light" not in slot: slot["light"] = slot["Night Light"]
                    if "Booking Date" in slot and "date" not in slot: slot["date"] = slot["Booking Date"]
                
                # 9. Save the selected slots into our temporary draft booking memory
                draft_booking["selected_slots"] = parsed
                selected_dates = sorted({
                    str(slot.get("date", "")).strip()
                    for slot in parsed
                    if isinstance(slot, dict) and slot.get("date")
                })
                if selected_dates:
                    draft_booking["start_date"] = selected_dates[0]
                    draft_booking["end_date"] = selected_dates[-1]
                # 10. Replace the ugly JSON message with a clean text message so the bot understands what happened
                user_msg = "I have selected a slot."
        except Exception as e:
            logger.error(f"Failed to parse slot payload: {e}")
            
    # 11. Check if the frontend UI sent us a hidden JSON payload for Forms or Document Uploads (starts with { )
    # Check if the user uploaded a document (can be JSON or a text tag)
    uploaded_doc = None
    if user_msg.strip().startswith("{") and user_msg.strip().endswith("}"):
        try:
            parsed = json.loads(user_msg.strip())
            if "document" in parsed and isinstance(parsed["document"], str):
                # 13. Extract the unique fileStoreId of the uploaded document
                uploaded_doc = parsed["document"]
        except Exception as e:
            logger.debug(f"[adv_booking] Failed to parse document payload: {e}")
    elif user_msg.strip().startswith("[Uploaded Document:"):
        uploaded_doc = user_msg.strip()

    # 14. If a document was successfully uploaded
    if uploaded_doc:
        # 15. Find the first empty document field in our draft memory (like doc_sample or doc_address)
        next_doc_field = next((f for f in ALL_FIELDS if f.startswith("doc_") and not draft_booking.get(f)), None)
        if next_doc_field:
            # 16. Save the uploaded file's ID into that empty field
            draft_booking[next_doc_field] = uploaded_doc
            logger.info(f"[adv_booking] Assigned document to {next_doc_field}: {uploaded_doc}")
            # 17. Replace the user's message with "continue" to auto-trigger the next question
            user_msg = "continue"

    clean_um = user_msg.strip().lower()
     # 18. UI-triggered draft cancellation: resets all fields when the frontend sends the [CANCEL_DRAFT] control message
    if user_msg.strip() == "[CANCEL_DRAFT]":
        logger.info(f"[adv_booking.intent_and_ui] Received UI [CANCEL_DRAFT] for phone={phone_number}")
        reset_draft = {f: None for f in ALL_FIELDS}
        reset_draft["selected_slots"] = None
        reset_draft["applicant_details"] = None
        reset_draft.pop("_awaiting_confirm", None)
        reset_draft["_consent_pending"] = False
        reset_draft["_consent_granted"] = False
        reset_draft["_steps_communicated"] = False
        reset_draft["_profile_handled"] = None
        try:
            MemoryManager.delete_draft_state(phone_number, "adv_booking")
        except Exception as e:
            logger.warning(f"[adv_booking] Qdrant delete draft failed: {e}")
        return {"draft_booking": reset_draft, "missing_fields": ALL_FIELDS}

    # 19. Start fresh / new booking: "new booking", "start over", "start new"
    # Wipes draft and routes straight to ask_next_node to ask for Advertisement Type
    if is_start_new_workflow(clean_um):
        logger.info(f"[adv_booking.intent_and_ui] Citizen requested fresh booking: '{user_msg}'. Discarding old draft.")
        reset_draft = {f: None for f in ALL_FIELDS}
        reset_draft["selected_slots"] = None
        reset_draft["applicant_details"] = None
        reset_draft.pop("_awaiting_confirm", None)
        reset_draft["_consent_pending"] = False
        reset_draft["_consent_granted"] = False
        reset_draft["_steps_communicated"] = False
        reset_draft["_profile_handled"] = None
        try:
            MemoryManager.delete_draft_state(phone_number, "adv_booking")
        except Exception as e:
            logger.warning(f"[adv_booking] Qdrant delete draft failed: {e}")
        return {"draft_booking": reset_draft, "missing_fields": ALL_FIELDS}

    # 20. Natural language cancellation: "cancel", "abort", "leave it", "rehne do"
    # Skip when awaiting final confirmation (handled by router) or initial consent (handled by consent_node).
    if is_explicit_cancel(clean_um) and not draft_booking.get("_awaiting_confirm") and not draft_booking.get("_consent_pending"):
        logger.info(f"[adv_booking.intent_and_ui] Explicit cancel command '{user_msg}' for phone={phone_number}")
        reset_draft = {f: None for f in ALL_FIELDS}
        reset_draft["selected_slots"] = None
        reset_draft["applicant_details"] = None
        reset_draft.pop("_awaiting_confirm", None)
        reset_draft["_consent_pending"] = False
        reset_draft["_consent_granted"] = False
        reset_draft["_steps_communicated"] = False
        reset_draft["_profile_handled"] = None
        reset_draft["_cancelled"] = True

        try:
            MemoryManager.delete_draft_state(phone_number, "adv_booking")
        except Exception as e:
            logger.warning(f"[adv_booking] Qdrant delete draft failed: {e}")

        user_lang = state.get("user_language") or ("hi" if any('ऀ' <= c <= 'ॿ' for c in user_msg) else "en")
        msg = get_adv_cancellation_message(user_lang)
        return {"messages": [AIMessage(content=msg)], "draft_booking": reset_draft, "missing_fields": []}    

    # 3. Resume logic — 'continue' alone (sent by draft switcher) always resumes
    resume_keywords = ["resume", "proceed", "continue", "previous left", "start with previous"]
    is_pure_continue = user_msg.strip().lower() == "continue"
    is_resume_with_booking = any(w in user_msg.lower() for w in resume_keywords) and "booking" in user_msg.lower()
    if is_pure_continue or is_resume_with_booking:
        if draft_booking:  # Only resume if there IS an existing incomplete draft
            user_msg = "continue"  # Signal to ask_next_node to pick up from where we left off
        else:
            resp = "I don't see any incomplete bookings in progress. Would you like to start a new advertisement booking instead?"
            MemoryManager.save_long_term_interaction(phone_number=phone_number, role="user", content=user_msg)
            MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)
            return {"messages": [AIMessage(content=resp)], "draft_booking": {}, "missing_fields": ALL_FIELDS}

    # 4. Past Bookings Shortcut
    ui_msg = user_msg.lower()
    is_past_booking = False
    
    # Check for direct ADV- ID
    if "adv-" in ui_msg:  # Direct booking ID. e.g. user typed "status of ADV-1013-0001?"
        is_past_booking = True
    elif any(w in ui_msg for w in ["past", "history", "previous", "status", "track", "my advertisement", "my ads", "my application", "specific"]):
        # e.g. "show my previous bookings" or "track my ad status"
        is_past_booking = True
    elif (("my" in ui_msg or "show" in ui_msg or "fetch" in ui_msg or "find" in ui_msg) and "booking" in ui_msg):
        # e.g. "show my booking" / "find my latest booking" -- combined keyword trigger
        is_past_booking = True

    if user_msg != "continue" and is_past_booking:
        try:
            logger.info(f"=====> [PLUGIN: ADV_BOOKING] CALLING LIVE UPYOG API (search_ads) for phone {phone_number} <=====")
            raw = search_ads(phone_number)
            
            # Step C: Extract filters from user text via LLM
            prompt = build_adv_past_booking_filter_prompt(user_msg=user_msg)
            
            try:
                if llm:
                    res = llm.invoke([HumanMessage(content=prompt)])
                    extracted = json.loads(res.content.strip().replace("```json", "").replace("```", "").strip())
                else:
                    extracted = {}
            except Exception as e:
                logger.error(f"LLM extraction error: {e}")
                extracted = {}
            
            if not isinstance(extracted, dict):
                extracted = {}
            date_str = extracted.get("date_str")
            booking_id = extracted.get("booking_id")
            
            # Step D: Filter by date/ID in Python
            # e.g. If user asked for bookings on "2026-07-15", we keep only bookings where that date appears
            if raw and raw != "[]":
                bookings = json.loads(raw)
                if date_str or booking_id:
                    filtered = []
                    for b in bookings:
                        b_str = json.dumps(b)
                        if booking_id and booking_id in b_str:
                            filtered.append(b)
                            continue
                        if date_str and date_str in b_str:
                            filtered.append(b)
                            continue
                    
                    if not filtered:
                        raw = "[]"
                    else:
                        # Slice to max 5 to prevent token limits
                        raw = json.dumps(filtered[:5])
                else:
                    # User asked for all past bookings without a specific ID/date
                    # MUST slice to max 5 to prevent crashing the React UI with 50+ bookings!
                    raw = json.dumps(bookings[:5])
            
        except Exception as e:
            logger.error(f"Past booking filter error: {e}")
            raw = "[]"
            
        if raw == "[]" or not raw:
            resp = "I couldn't find any recent advertisement bookings matching your request."
        else:
            if "detail" in ui_msg.lower():
                try:
                    b = json.loads(raw)[0]
                    resp = f"**Booking No**: {b.get('bookingNo') or b.get('applicationNo') or 'N/A'}\n"
                    
                    app_detail = b.get('applicantDetail', {})
                    resp += f"**Applicant Name**: {app_detail.get('applicantName', 'N/A')}\n"
                    resp += f"**Mobile No**: {app_detail.get('applicantMobileNo', 'N/A')}\n"
                    
                    resp += f"**Booking Date**: {b.get('bookingDate', 'N/A')}\n"
                    resp += f"**Status**: {b.get('status', 'N/A')}\n"
                    
                    addr = b.get('address', {})
                    addr_str = f"{addr.get('houseNo') or addr.get('doorNo', '')}, {addr.get('streetName','')}, {addr.get('city','')}".strip(', ')
                    resp += f"**Address**: {addr_str}\n"
                    
                    docs = b.get('documents', [])
                    doc_types = [d.get('documentType', '').split('.')[-1] for d in docs if d.get('documentType')]
                    resp += f"**Documents Uploaded**: {', '.join(doc_types) if doc_types else 'None'}"
                except Exception:
                    resp = f"Here are your recent advertisement bookings:\n<ui-booking-history data='{raw}' />"
            else:
                resp = f"Here are your recent advertisement bookings:\n<ui-booking-history data='{raw}' />"
        MemoryManager.save_long_term_interaction(phone_number=phone_number, role="user", content=user_msg)
        MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)
        return {"messages": [AIMessage(content=resp)], "draft_booking": draft_booking, "missing_fields": []}

    # Pass the state forward without adding any new AIMessages
    return {"draft_booking": draft_booking}


# Decides if the bot should stop here (because a UI action was handled) or send the message to the AI for extraction
def intent_router(state: AdvBookingState) -> str:
    messages = state.get("messages", [])  # All messages in conversation so far
    if messages and isinstance(messages[-1], AIMessage):
        # The last message is from the AI (bot already responded in intent_and_ui_node).
        # e.g. Bot sent back a booking history table. No more processing needed this turn.
        return END      
    return "consent"


def extract_date_range_from_text(text: str) -> tuple[Optional[str], Optional[str]]:
    """Extracts start and end dates from user message (e.g. 'from 19th nov to 20th nov', '19/11/2026 to 20/11/2026')."""
    try:
        from datetime import datetime
        from dateutil import parser
        now = datetime.now()
        m_iso = re.search(r"(\d{4}[-/]\d{1,2}[-/]\d{1,2})\s+(?:to|till|-)\s+(\d{4}[-/]\d{1,2}[-/]\d{1,2})", text, re.IGNORECASE)
        if m_iso:
            return parser.parse(m_iso.group(1), default=now).strftime("%Y-%m-%d"), parser.parse(m_iso.group(2), default=now).strftime("%Y-%m-%d")
        m = re.search(
            r"(?:from\s+)?(\d{1,2}(?:st|nd|rd|th)?(?:\s+[a-zA-Z]+|\s*[-/]\s*\d{1,2}(?:[-/]\s*\d{2,4})?)?)\s+(?:to|till|-)\s+(\d{1,2}(?:st|nd|rd|th)?(?:\s+[a-zA-Z]+|\s*[-/]\s*\d{1,2}(?:[-/]\s*\d{2,4})?)(?:\s+\d{2,4})?)",
            text,
            re.IGNORECASE,
        )
        if m:
            s1 = m.group(1).strip()
            s2 = m.group(2).strip()
            if not re.search(r"[a-zA-Z]{3,}", s1) and re.search(r"[a-zA-Z]{3,}", s2):
                month_match = re.search(r"[a-zA-Z]{3,}(?:\s+\d{2,4})?", s2)
                if month_match:
                    s1 = f"{s1} {month_match.group(0)}"
            d1 = parser.parse(s1, default=now, dayfirst=True).strftime("%Y-%m-%d")
            d2 = parser.parse(s2, default=now, dayfirst=True).strftime("%Y-%m-%d")
            return d1, d2
    except Exception:
        pass
    return None, None


# Uses LLM (AI) to read the user's English sentence and extract the actual data (like Date or Location) into our draft memory
def extraction_node(state: AdvBookingState):
    """Extract booking details and handle profile-confirmation choices.

    Structured UI payloads and the message that granted consent are not sent
    through ordinary field extraction. Profile confirmation and edit choices
    update the booking draft before normal extraction continues.

    Args:
        state: Current advertisement-booking state, including messages and
            draft data.

    Returns:
        State updates containing the booking draft and any related flags.
    """
    draft_booking = state.get("draft_booking") or {}
    if not isinstance(draft_booking, dict):
        draft_booking = {}
    messages = state.get("messages", [])
    if not messages:
        return {"draft_booking": draft_booking}

    user_msg = messages[-1].content
    last_assistant_msg = ""
    if len(messages) >= 2 and isinstance(messages[-2], AIMessage):
        last_assistant_msg = messages[-2].content

    if user_msg.strip().startswith("[") and user_msg.strip().endswith("]"):
        return {"draft_booking": draft_booking}
    if user_msg.strip().startswith("{") and user_msg.strip().endswith("}"):
        return {"draft_booking": draft_booking}

    if draft_booking.pop("_just_consented", False):
        logger.info(f"[adv_booking extract_node] User message '{user_msg}' was consent approval; skipping field extraction.")
        return {"draft_booking": draft_booking}

    # Handle citizen response to profile details confirmation dynamically
    if draft_booking.get("_profile_prompt"):
        prof_data = draft_booking.pop("_profile_prompt")
        opts = prof_data.get("options", [])
        matched = match_option(user_msg, opts)
        consent = parse_consent_response(user_msg)

        draft_booking["_profile_handled"] = True
        if (opts and matched == opts[0]) or consent is True:
            draft_booking["applicantName"] = prof_data.get("name")
            draft_booking["mobileNumber"] = prof_data.get("mobile")
            draft_booking["emailId"] = prof_data.get("email") or ""
            filled = [f for f in ("applicantName", "mobileNumber", "emailId") if draft_booking.get(f)]
            logger.info(f"[adv_booking] Auto-populated profile details: fields={filled}")
            return {"draft_booking": draft_booking}
        elif (opts and len(opts) > 1 and matched == opts[1]) or consent is False:
            # Citizen chose "Edit Details" -> pre-fill profile data so they don't have to re-enter all fields
            draft_booking["applicantName"] = prof_data.get("name")
            draft_booking["mobileNumber"] = prof_data.get("mobile")
            draft_booking["emailId"] = prof_data.get("email") or ""
            draft_booking["_profile_edit_pending"] = True
            logger.info("[adv_booking] Citizen selected 'Edit Details'. Preparing to ask which detail to change.")
            return {"draft_booking": draft_booking}
        else:
            draft_booking["_profile_prompt"] = prof_data
            draft_booking["_profile_handled"] = False
            logger.info("[adv_booking] Unrecognized reply to profile prompt; re-prompting citizen.")
            return {"draft_booking": draft_booking}

    # Handle citizen choice of which profile detail to edit
    if draft_booking.get("_awaiting_profile_field_choice"):
        fields_map = draft_booking.pop("_awaiting_profile_field_choice")
        if isinstance(fields_map, dict):
            matched_label = match_option(user_msg, list(fields_map.keys()))
            if matched_label and matched_label in fields_map:
                target_field = fields_map[matched_label]
                draft_booking[target_field] = None
                logger.info(f"[adv_booking] Citizen chose to edit {matched_label} -> cleared {target_field}")
                return {"draft_booking": draft_booking}

    generic_confirmations = ["yes", "yeah", "sure", "ok", "okay", "yep", "start", "begin", "y"]
    if not draft_booking and user_msg.strip().lower() in generic_confirmations:
        user_msg = ""
        
    # Navigation / resume commands should NEVER be extracted as form field values
    meta_commands = ["continue", "proceed", "next", "resume", "aage", "aage badho", "jaari", "start", "begin"]
    if user_msg.strip().lower() in meta_commands or is_generic_service_initiation(user_msg):
        logger.info(f"[adv_booking extract_node] User message '{user_msg}' is a navigation command; skipping extraction.")
        return {"draft_booking": draft_booking}

    # Detect if user's message is a question/FAQ query rather than a form answer
    question_triggers = ["?", "what is", "what does", "explain", "meaning", "kya hai", "kaise", "kyun", "tell me about"]
    is_question = any(q in user_msg.lower() for q in question_triggers)
    if is_question:
        logger.info(f"[extract_node] User asked a question ('{user_msg}'), skipping field extraction.")
        return {"draft_booking": draft_booking}
        
    # Check if the user is attempting to edit or update an existing field
    is_edit_query = any(w in user_msg.lower() for w in ["change", "update", "edit", "modify", "set", "correct", "instead of"])
    
    missing_fields = [f for f in ALL_FIELDS if not draft_booking.get(f)]
    # Use the form config to decide which fields the LLM is allowed to extract.
    extractable_fields = [field for field in FORM_FIELDS if field.get("extractable", False)]
    
    # Edits can update any extractable field; normal collection targets only missing fields.
    if is_edit_query or draft_booking.get("_awaiting_confirm"):
        llm_extractable_fields = [field["id"] for field in extractable_fields]
    else:
        llm_extractable_fields = [
            field["id"] for field in extractable_fields
            if field["id"] in missing_fields
        ]

    # Deterministic fast-path extraction for the active or missing fields
    next_step = get_next_step(draft_booking)
    curr_field = next_step.get("id") if next_step else None
    ui_clean = user_msg.strip().lower()
    cleaned_input = re.sub(r'^\d+[\.\)]\s*', '', user_msg).strip()

    did_fast_extract = False

    if curr_field and curr_field in llm_extractable_fields:
        field_def = next((item for item in FORM_FIELDS if item["id"] == curr_field), None)
        if field_def and field_def.get("mdms"):
            opts = _mdms_get(*field_def["mdms"])
            matched = match_option(cleaned_input, opts)
            if matched:
                draft_booking[curr_field] = matched
                did_fast_extract = True
                logger.info(f"[extract_node] Fast-path exact option match for {curr_field}: {matched}")
        elif curr_field == "nightLight":
            if ui_clean in NIGHTLIGHT_YES_VALUES:
                draft_booking["nightLight"] = "Yes"
                did_fast_extract = True
                logger.info("[extract_node] Citizen selected 'Yes' for nightLight facility.")
            elif ui_clean in NIGHTLIGHT_NO_VALUES or is_bare_negation(ui_clean):
                draft_booking["nightLight"] = "No"
                did_fast_extract = True
                logger.info("[extract_node] Citizen selected 'No' for nightLight facility.")
        elif curr_field in ["start_date", "end_date"]:
            f_def = next((item for item in FORM_FIELDS if item["id"] == curr_field), {"id": curr_field, "type": "date"})
            is_valid, _, clean_d = validate_field(f_def, user_msg.strip(), draft=draft_booking)
            if is_valid and clean_d:
                draft_booking[curr_field] = clean_d
                did_fast_extract = True
                logger.info(f"[extract_node] Fast-path valid date match for {curr_field}: {clean_d}")

    # Refusal guard: If citizen entered a refusal / bare negation ("no", "nahi") for a mandatory field
    # Note: nightLight is handled above and will have did_fast_extract=True for "no".
    if not did_fast_extract and curr_field and (is_bare_negation(ui_clean) or ui_clean in EXCLUDED_FIELD_WORDS):
        field_def = next((item for item in FORM_FIELDS if item["id"] == curr_field), {})
        field_name = field_def.get("label", curr_field)
        draft_booking.setdefault("_failed_fields", [])
        if curr_field not in draft_booking["_failed_fields"]:
            draft_booking["_failed_fields"].append(curr_field)
        draft_booking.setdefault("_field_errors", {})[curr_field] = (
            f"**{field_name} is required** to search and book advertisement slots. "
            "Please select an option from the list below, or type **'cancel'** to exit."
        )
        logger.info(f"[extract_node] Refusal detected for mandatory field '{curr_field}'. Prompting with required warning.")
        return {"draft_booking": draft_booking}

    # Deterministic date-range extraction if dates are mentioned anywhere in user message
    if ("start_date" in llm_extractable_fields or "end_date" in llm_extractable_fields) and not draft_booking.get("selected_slots"):
        d_start, d_end = extract_date_range_from_text(user_msg)
        if d_start and d_end:
            s_field = next((item for item in FORM_FIELDS if item["id"] == "start_date"), {"id": "start_date", "type": "date"})
            e_field = next((item for item in FORM_FIELDS if item["id"] == "end_date"), {"id": "end_date", "type": "date"})
            is_valid_s, _, clean_s = validate_field(s_field, d_start, draft=draft_booking)
            is_valid_e, _, clean_e = validate_field(e_field, d_end, draft={"start_date": clean_s or d_start})
            if is_valid_s and is_valid_e:
                draft_booking["start_date"] = clean_s
                draft_booking["end_date"] = clean_e
                did_fast_extract = True
                logger.info(f"[extract_node] Fast-path date range match: {clean_s} to {clean_e}")


    # Recalculate remaining missing fields
    if not is_edit_query and not draft_booking.get("_awaiting_confirm"):
        llm_extractable_fields = [
            f for f in llm_extractable_fields
            if not draft_booking.get(f)
        ]
    draft_before_llm=dict(draft_booking)
    if user_msg and llm_extractable_fields and llm:
        schema_hints = {}
        for f in llm_extractable_fields:
            # Fully automated dynamic hint generation using config.yml definitions
            field_def = next((item for item in FORM_FIELDS if item["id"] == f), None)
            
            if field_def and field_def.get("mdms"):
                options = _mdms_get(*field_def["mdms"])
                if options:
                    schema_hints[f] = f"Extract whatever {field_def.get('label', f)} the user mentioned as text."
                else:
                    schema_hints[f] = FIELD_HINTS.get(f, "relevant value")
            elif field_def and field_def.get("extract_fields"):
                schema_hints[f] = (
                    "Return an object with these keys: "
                    + ", ".join(field_def["extract_fields"])
                )
            elif field_def and field_def.get("type") == "date":
                schema_hints[f] = "Return the date in YYYY-MM-DD format."
            elif f == "nightLight":
                schema_hints[f] = "Must be exactly 'Yes' or 'No'"
            else:
                schema_hints[f] = FIELD_HINTS.get(f, "relevant value")
        
        extract_prompt = build_adv_extract_prompt(
            llm_extractable_fields=llm_extractable_fields,
            schema_hints=schema_hints,
            draft_booking=draft_booking,
            last_assistant_msg=last_assistant_msg,
            user_msg=user_msg
        )
        try:
            ext = llm.invoke([SystemMessage(content=extract_prompt)])
            raw_text = ext.content.strip()
            m = re.search(r'\{.*\}', raw_text, re.DOTALL)
            if m:
                extracted_data = json.loads(m.group(0))
            else:
                raw_clean = raw_text.replace("```json", "").replace("```", "").strip()
                extracted_data = json.loads(raw_clean)
            if not isinstance(extracted_data, dict):
                raise ValueError("Extraction response must be a JSON object")
            for field in llm_extractable_fields:
                val = extracted_data.get(field)
                if val is not None and str(val).lower() not in ("null", "none", ""):
                    #1. Look up field configuration from config.yml to determine if it has predefined options
                    field_def = next((item for item in FORM_FIELDS if item["id"] == field), {})
                    options = _mdms_get(*field_def["mdms"]) if field_def.get("mdms") else None
                                      # Normalize LLM phrasing (e.g. "required") to canonical "Yes"/"No" before option validation
                    if field=="nightLight":
                        nl_norm=str(val).strip().lower()
                        if nl_norm in NIGHTLIGHT_YES_VALUES:
                            val="Yes"
                        elif nl_norm in NIGHTLIGHT_NO_VALUES or is_bare_negation(nl_norm):
                            val="No"
                    #2. Call Validator.py to check the value 
                    is_valid, err_msg, clean_val = validate_field(field_def, val, draft=draft_booking, valid_options=options)
                    if is_valid:
                        if isinstance(clean_val, dict) and isinstance(draft_booking.get(field), dict):
                            draft_booking[field].update(clean_val)
                        else:
                            draft_booking[field] = clean_val
                        logger.info(f"[extract_node] {field} validated = {clean_val}")

                        # If this field previously failed, remove it from the failed list
                        if field in draft_booking.get("_failed_fields", []):
                            draft_booking["_failed_fields"].remove(field)
                        draft_booking.get("_field_errors", {}).pop(field, None)  

                    else:
                        logger.warning(f"[extract_node] Validation failed for {field}: {err_msg}")
                        if not draft_booking.get(field):
                            draft_booking[field] = None

                        # Save each failed field and its specific error message
                        draft_booking.setdefault("_failed_fields", [])
                        if field not in draft_booking["_failed_fields"]:
                            draft_booking["_failed_fields"].append(field)
                        draft_booking.setdefault("_field_errors", {})[field] = err_msg

        except Exception as e:
            logger.error(f"Extraction error: {e}")
            # Robust error recovery: match against options for missing fields during LLM failure
            for f in llm_extractable_fields:
                if draft_booking.get(f):
                    continue
                f_def = next((item for item in FORM_FIELDS if item["id"] == f), None)
                if f_def and f_def.get("mdms"):
                    f_opts = _mdms_get(*f_def["mdms"])
                    fb_match = _match_option(user_msg, f_opts)
                    if fb_match:
                        draft_booking[f] = fb_match
                        logger.info(f"[extract_node fallback] Recovered {f} = {fb_match} during error")
                elif f == "nightLight":
                    if ui_clean in NIGHTLIGHT_YES_VALUES:
                        draft_booking["nightLight"] = "Yes"
                        logger.info("[extract_node fallback] Recovered nightLight = Yes during error")
                    elif ui_clean in NIGHTLIGHT_NO_VALUES:
                        draft_booking["nightLight"] = "No"
                        logger.info("[extract_node fallback] Recovered nightLight = No during error")

    # If the bot was waiting for a specific dropdown (MDMS) field and extraction left it empty,
    # run validate_field on the user's input: accepts similar/fuzzy matches or sets a clear warning.
    # Skip validation when the input is a service initiation phrase (e.g. "book an adv") so it
    # cleanly prompts for the dropdown instead of emitting "'book an adv' is not a valid type".
    if (
        curr_field
        and not draft_booking.get(curr_field)
        and user_msg.strip()
        and not is_edit_query
        and not draft_booking.get("_awaiting_confirm")
        and not is_workflow_initiation(user_msg, "adv_booking")
    ):
        curr_def = next((item for item in FORM_FIELDS if item["id"] == curr_field), None)
        if curr_def and curr_def.get("mdms"):
            curr_opts = _mdms_get(*curr_def["mdms"])
            is_valid, err_msg, clean_val = validate_field(
                curr_def, cleaned_input, draft=draft_booking, valid_options=curr_opts
            )
            if is_valid and clean_val:
                draft_booking[curr_field] = clean_val
                if curr_field in draft_booking.get("_failed_fields", []):
                    draft_booking["_failed_fields"].remove(curr_field)
                draft_booking.get("_field_errors", {}).pop(curr_field, None)
                logger.info(f"[extract_node] Matched similar/fuzzy option for '{curr_field}': {clean_val}")
                          # Roll back accidental side-extractions (e.g. address) when the prompted dropdown input was invalid
            elif err_msg:
                draft_booking.clear()
                draft_booking.update(draft_before_llm)
                draft_booking.setdefault("_failed_fields", [])
                if curr_field not in draft_booking["_failed_fields"]:
                    draft_booking["_failed_fields"].append(curr_field)
                draft_booking.setdefault("_field_errors", {})[curr_field] = err_msg
                logger.info(f"[extract_node] Invalid option '{user_msg}' for dropdown '{curr_field}': {err_msg}")
            
    # Date constraint enforcement: bookings cannot start today or in the past
    from datetime import datetime, timedelta
    today_str = datetime.now().strftime("%Y-%m-%d")
    tomorrow_str = (datetime.now() + timedelta(days=1)).strftime("%Y-%m-%d")
    if draft_booking.get("start_date"):
        s_date = str(draft_booking.get("start_date")).strip()
        if s_date <= today_str:
            draft_booking["start_date"] = tomorrow_str
            logger.info(f"[extract_node] start_date was today/past ({s_date}), updated to tomorrow ({tomorrow_str})")
    if draft_booking.get("end_date"):
        e_date = str(draft_booking.get("end_date")).strip()
        if e_date <= today_str:
            draft_booking["end_date"] = tomorrow_str
            logger.info(f"[extract_node] end_date was today/past ({e_date}), updated to tomorrow ({tomorrow_str})")

    # Auto-Save to Qdrant Disk Store on every turn if fields are present
    # Why this is required: Ensures that typing "show my drafts" at any point
    # immediately finds this active advertisement booking draft in Qdrant!
    phone_number = state.get("phone_number", "default")
    if draft_booking and any(v for k, v in draft_booking.items() if not k.startswith("_") and v is not None) and phone_number and phone_number != "default":
        try:
            MemoryManager.save_draft_state(phone_number, "adv_booking", draft_booking)
            logger.info(f"[adv_booking.extract_node] Auto-saved active draft to Qdrant for {phone_number}")
        except Exception as e:
            logger.warning(f"[adv_booking.extract_node] Qdrant auto-save draft failed: {e}")

    return {"draft_booking": draft_booking}


# Asks the user the next missing question (and shows UI dropdown buttons if it's a multiple-choice question)
def ask_next_node(state: AdvBookingState):
    phone_number = state.get("phone_number", "default")
    draft_booking = state.get("draft_booking") or {}
    if not isinstance(draft_booking, dict):
        draft_booking = {}
    messages = state.get("messages", [])
    user_msg = messages[-1].content if messages else ""
    is_hindi = any('ऀ' <= c <= 'ॿ' for c in user_msg)

    # If citizen chose to edit applicant details, ask which specific detail they want to change
    if draft_booking.get("_profile_edit_pending"):
        draft_booking["_profile_edit_pending"] = False
        user_lang = state.get("user_language") or ("hi" if is_hindi else "en")
        cfg_ap = _raw_cfg.get("system_messages", {}).get("applicant_profile", {})
        edit_prompt = cfg_ap.get(f"edit_prompt_{user_lang}") or cfg_ap.get("edit_prompt_en", "Which detail would you like to change?")
        fields_map = cfg_ap.get(f"edit_options_{user_lang}") or cfg_ap.get("edit_options_en", {})
        edit_opts = list(fields_map.keys())
        opts_str = ", ".join(f"'{o}'" for o in edit_opts)
        resp = f"{edit_prompt}\n<ui-dropdown options=[{opts_str}] />"
        draft_booking["_awaiting_profile_field_choice"] = fields_map

        if user_msg and user_msg not in ["continue", "hello"]:
            MemoryManager.save_long_term_interaction(phone_number=phone_number, role="user", content=user_msg)
        MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)

        return {
            "messages": [AIMessage(content=resp)],
            "draft_booking": draft_booking,
            "missing_fields": [f for f in ALL_FIELDS if not draft_booking.get(f)],
            "input_type": "dropdown",
            "options": edit_opts
        }
    
    next_step = get_next_step(draft_booking)
    if not next_step:
        return {} 

    options = []
    ui_type = next_step.get("type", "text")
    field_label = next_step.get("label", next_step["id"])

    if next_step.get("mdms"):
        options = _mdms_get(*next_step["mdms"])

    text = f"Please provide the {field_label}."
    is_hindi = any('ऀ' <= c <= 'ॿ' for c in user_msg)
    if llm:
        lang_rule = "Respond in Hindi." if is_hindi else "Respond in English. Do NOT output any Devanagari or Hindi text."
        ctx = build_adv_question_prompt(
            draft_booking=draft_booking,
            field_label=field_label,
            options=options,
            user_msg=user_msg,
            lang_rule=lang_rule
        )
        try:
            conv = llm.invoke([SystemMessage(content=ctx)])
            text = conv.content.strip()
        except Exception:
            pass

    # Show the error message for the specific field we are asking
    val_err = draft_booking.get("_field_errors", {}).pop(next_step.get("id"), None)
    if val_err:
        text = f"⚠️ {val_err}\n\n{text}"
    else:
        consent_resp = build_consent_node("adv_booking", draft_booking, "draft_booking", ALL_FIELDS, state)
        if consent_resp:
            return consent_resp

    # Dynamic profile details confirmation for applicant details
    cfg_ap = _raw_cfg.get("system_messages", {}).get("applicant_profile", {})
    profile_field_ids = set((cfg_ap.get("edit_options_en") or {}).values()) or {"applicantName", "mobileNumber", "emailId"}
    if next_step.get("id") in profile_field_ids and not draft_booking.get("_profile_handled"):
        from services.user_service import get_user_profile_info
        prof = get_user_profile_info(phone_number) or {}
        prof_name = (draft_booking.get("applicantName") or prof.get("name") or "").strip()
        fallback_phone = phone_number.strip() if re.fullmatch(r"[6-9][0-9]{9}", (phone_number or "").strip()) else ""
        prof_phone = (draft_booking.get("mobileNumber") or prof.get("mobileNumber") or fallback_phone).strip()
        prof_email = (draft_booking.get("emailId") or prof.get("emailId") or "").strip()

        if prof_name or prof_phone:
            user_lang = state.get("user_language") or ("hi" if is_hindi else "en")
            tmpl = cfg_ap.get(f"prompt_{user_lang}") or cfg_ap.get("prompt_en", "")
            opts = cfg_ap.get(f"options_{user_lang}") or cfg_ap.get("options_en", ["Use Profile Details", "Edit Details"])

            not_avail = "उपलब्ध नहीं" if user_lang == "hi" else "Not provided"
            profile_msg = tmpl.format(
                name=prof_name or not_avail,
                mobile=prof_phone or not_avail,
                email=prof_email or not_avail
            )
            draft_booking["_profile_prompt"] = {"name": prof_name, "mobile": prof_phone, "email": prof_email, "options": opts}
            opts_str = ", ".join(f"'{o}'" for o in opts)
            resp = f"{profile_msg}\n<ui-dropdown options=[{opts_str}] />"

            if user_msg and user_msg not in ["continue", "hello", "I have selected a slot."]:
                MemoryManager.save_long_term_interaction(phone_number=phone_number, role="user", content=user_msg)
            MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)

            return {
                "messages": [AIMessage(content=resp)],
                "draft_booking": draft_booking,
                "missing_fields": [f for f in ALL_FIELDS if not draft_booking.get(f)],
                "input_type": "dropdown",
                "options": opts
            }
        else:
            draft_booking["_profile_handled"] = True

    if ui_type == "dropdown" and options:
        opts_str = ", ".join(f"'{o}'" for o in options)
        resp = f"{text}\n<ui-dropdown options=[{opts_str}] />"
    elif ui_type == "date":
        if next_step.get("id") == "end_date" and draft_booking.get("start_date"):
            s_date = draft_booking.get("start_date")
            resp = f"{text}\n<ui-calendar mode=\"single\" minDate=\"{s_date}\" />"
        else:
            resp = f"{text}\n<ui-calendar mode=\"single\" minDate=\"tomorrow\" />"
    elif ui_type == "file" or next_step.get("id", "").startswith("doc_"):
        if not val_err:
            user_lang = state.get("user_language") or ("hi" if is_hindi else "en")
            cfg_du = _raw_cfg.get("system_messages", {}).get("document_upload", {})
            tmpl = cfg_du.get(f"prompt_{user_lang}") or cfg_du.get(
                "prompt_en",
                "Please upload your {field_label} in JPG, PNG, or PDF format (file size must be less than 2 MB).",
            )
            text = tmpl.format(field_label=field_label)
        resp = text
    else:
        resp = text

    if user_msg and user_msg not in ["continue", "hello", "I have selected a slot.", "I have submitted my details."]:
        MemoryManager.save_long_term_interaction(phone_number=phone_number, role="user", content=user_msg)
    MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)

    out_input_type = "dropdown" if (ui_type == "dropdown" and options) else ("date" if ui_type == "date" else ("file" if (ui_type == "file" or next_step.get("id", "").startswith("doc_")) else "text"))

    return {
        "messages": [AIMessage(content=resp)],
        "draft_booking": draft_booking,
        "missing_fields": [f for f in ALL_FIELDS if not draft_booking.get(f)], 
        "input_type": out_input_type,
        "options": options if ui_type == "dropdown" else []
    }


# Shows a beautiful UI table to the user displaying the available slots they can pick from
def slot_search_node(state: AdvBookingState):
    phone_number = state.get("phone_number", "default")
    messages = state.get("messages", [])
    user_msg = messages[-1].content if messages else ""
    logger.info(f"[adv_booking.slot_search_node] Entering for phone={phone_number}")
    
    draft_booking = dict(state.get("draft_booking", {}))
    slots = _slot_search(draft_booking, phone_number=phone_number)
    if not slots:
        logger.warning(f"[adv_booking.slot_search_node] No slots found for draft: {draft_booking}")
        # Clear selected dates in draft so the user can easily select a new date range
        draft_booking["start_date"] = None
        draft_booking["end_date"] = None
        resp = "Sorry, no available advertisement slots were found for your selected location and date range. Please select a new start date below:\n<ui-calendar mode=\"single\" minDate=\"tomorrow\" />"
        MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)
        return {
            "messages": [AIMessage(content=resp)],
            "draft_booking": draft_booking,
            "missing_fields": ["start_date", "end_date"],
            "input_type": "date",
            "min_date": "tomorrow",
            "options": []
        }

    slots_json = json.dumps(slots)
    logger.info(f"[adv_booking.slot_search_node] Found {len(slots)} slots. Presenting UI slot table.")
    resp = f"Great! Here are the available slots. Please select one or more:\n<ui-slot-table data={slots_json} />"
    MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)
    return {"messages": [AIMessage(content=resp)], "missing_fields": ["selected_slots"], "input_type": "text", "options": []}


# Shows a final summary "Receipt" of all the details entered and asks for final Confirmation
def confirm_booking_node(state: AdvBookingState):
    phone_number = state.get("phone_number", "default")
    draft_booking = dict(state.get("draft_booking") or {})
    draft_booking["_awaiting_confirm"] = True
    logger.info(f"[adv_booking.confirm_booking_node] Building booking summary for phone={phone_number}")

    name = draft_booking.get("applicantName", "N/A")
    mobile = draft_booking.get("mobileNumber") or (phone_number if phone_number != "default" else "N/A")
    email = draft_booking.get("emailId", "N/A")

    summary_text = (
        "### Advertisement Booking Summary\n\n"
        f"- **Advertisement Type:** {draft_booking.get('addType', 'N/A')}\n"
        f"- **Location:** {draft_booking.get('location', 'N/A')}\n"
        f"- **Face Area:** {draft_booking.get('faceArea', 'N/A')}\n"
        f"- **Start Date:** {draft_booking.get('start_date', 'N/A')}\n"
        f"- **End Date:** {draft_booking.get('end_date', 'N/A')}\n"
        f"- **Night Light:** {draft_booking.get('nightLight', 'No')}\n"
        f"- **Applicant Name:** {name}\n"
        f"- **Mobile:** {mobile}\n"
        f"- **Email:** {email}\n"
        f"- **Address:** {draft_booking.get('address', 'N/A')}\n"
        f"- **Sample Document:** Uploaded\n"
        f"- **Address Proof:** Uploaded\n"
        f"- **Identity Proof:** Uploaded\n\n"
        "Would you like to submit this advertisement booking?\n"
        "<ui-dropdown options=['Confirm & Submit', 'Edit Details'] />"
    )

    MemoryManager.save_long_term_interaction(phone_number=phone_number, role="user", content="Show summary")
    MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=summary_text)

    return {"messages": [AIMessage(content=summary_text)], "draft_booking": draft_booking, "missing_fields": [], "input_type": "text", "options": []}


# Sends the complete verified form to the UPYOG API to officially register the booking
def create_booking_node(state: AdvBookingState):
    phone_number = state.get("phone_number", "default")
    draft_booking = dict(state.get("draft_booking", {}))
    logger.info(f"[adv_booking.create_booking_node] Executing booking registration for phone={phone_number}")
    
    
    if not draft_booking.get("mobileNumber") and phone_number and phone_number != "default":
        phone_def = next((item for item in FORM_FIELDS if item["id"] == "mobileNumber"), {"id": "mobileNumber", "type": "mobile"})
        is_valid, _, clean_phone = validate_field(phone_def, phone_number)
        draft_booking["mobileNumber"] = clean_phone if is_valid else ""
    elif not draft_booking.get("mobileNumber"):
        draft_booking["mobileNumber"] = ""
    draft_booking["phone_number"] = phone_number
    
    raw_resp = create_booking(json.dumps(draft_booking))
    resp = f"{raw_resp}\n\nIs there anything else I can help you with?"
    logger.info(f"[adv_booking.create_booking_node] Booking API result: {raw_resp}")
    
    MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)
    
    # Reset draft cleanly
    reset_draft = {f: None for f in ALL_FIELDS}
    reset_draft["selected_slots"] = None
    reset_draft["applicant_details"] = None
    reset_draft["_awaiting_confirm"] = None
    reset_draft["_cancelled"] = False  # Must NOT be left True for future sessions!
    reset_draft["_steps_communicated"] = None
    reset_draft["_consent_granted"] = None
    reset_draft["_consent_pending"] = None
    reset_draft["_profile_handled"] = None

    
    # Delete from Qdrant since it's now a completed booking, no longer a draft
    MemoryManager.delete_draft_state(phone_number, "adv_booking")
    
    return {"messages": [AIMessage(content=resp)], "draft_booking": reset_draft, "missing_fields": ALL_FIELDS, "input_type": "text", "options": []}


# If the user clicks "Edit Details", this asks them what exactly they want to change
def edit_prompt_node(state: AdvBookingState):
    phone_number = state.get("phone_number", "default")
    draft_booking = dict(state.get("draft_booking") or {})
    logger.info(f"[adv_booking.edit_prompt_node] Prompting user for fields to edit for phone={phone_number}")
    
    resp = "Please tell me what details you would like to edit or change."
    MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=resp)
    return {"messages": [AIMessage(content=resp)], "draft_booking": draft_booking, "input_type": "text", "options": []}


# Cancels the current booking draft when user declines submission or asks to cancel
def cancel_booking_node(state: AdvBookingState):
    """
    Cancels the active advertisement booking draft, wipes saved state from Qdrant,
    and returns a localized cancellation confirmation message to the citizen.
    """
    phone_number = state.get("phone_number", "default")
    logger.info(f"[adv_booking.cancel_booking_node] Cancelling booking draft for phone={phone_number}")
    try:
        MemoryManager.delete_draft_state(phone_number, "adv_booking")
    except Exception as e:
        logger.warning(f"[adv_booking.cancel_booking_node] Qdrant delete draft failed: {e}")

    reset_draft = {f: None for f in ALL_FIELDS}
    reset_draft["selected_slots"] = None
    reset_draft["applicant_details"] = None
    reset_draft["_awaiting_confirm"] = None
    reset_draft["_steps_communicated"] = None
    reset_draft["_consent_granted"] = None
    reset_draft["_consent_pending"] = None
    reset_draft["_profile_handled"] = None
    reset_draft["_cancelled"] = True

    user_lang = state.get("user_language")
    if not user_lang:
        messages = state.get("messages", [])
        last_c = messages[-1].content if messages else ""
        user_lang = "hi" if any('ऀ' <= c <= 'ॿ' for c in last_c) else "en"

    msg = get_adv_cancellation_message(user_lang)
    try:
        MemoryManager.save_long_term_interaction(phone_number=phone_number, role="assistant", content=msg)
    except Exception as e:
        logger.warning(f"[adv_booking.cancel_booking_node] Memory save failed: {e}")

    return {"messages": [AIMessage(content=msg)], "draft_booking": reset_draft, "missing_fields": [], "input_type": "text", "options": []}


# The main traffic controller that checks the draft and routes the flow to the correct next step
def router(state: AdvBookingState) -> str:
    draft_booking = state.get("draft_booking", {})
    messages = state.get("messages", [])
    user_msg = messages[-1].content if messages else ""

    # DEFENSIVE GUARD: If form fields failed to load, cancel safely
    # instead of evaluating all([]) as True and jumping to confirmation
    if not ALL_FIELDS:
        logger.error("[adv_booking.router] Route -> cancel: ALL_FIELDS is empty")
        return "cancel"

    if draft_booking.get("_cancelled"):
        logger.info("[adv_booking.router] Route -> cancel")
        return "cancel"

    if draft_booking.get("_profile_edit_pending"):
        logger.info("[adv_booking.router] Route -> ask_next (_profile_edit_pending)")
        return "ask_next"

    if all(draft_booking.get(f) for f in SEARCH_FIELDS) and not draft_booking.get("selected_slots"):
        logger.info("[adv_booking.router] Route -> slot_search")
        return "slot_search"
        
    if all(draft_booking.get(f) for f in ALL_FIELDS):
        if draft_booking.get("_awaiting_confirm"):
            clean_msg = user_msg.strip().lower()
            cancel_pattern = r'\b(?:cancel|no|don\'t|dont|do not|nahi|nahin|rehne do|stop|abort)\b'
            confirm_pattern = r'\b(?:confirm|submit|yes|yeah|yup|ok|okay|confirm & submit)\b'
            negative_pattern = r'\b(?:don\'t|dont|do not|not|no|nahi|nahin)\b'

            has_cancel_kw = bool(re.search(cancel_pattern, clean_msg))
            has_confirm_kw = bool(re.search(confirm_pattern, clean_msg))
            has_negation = bool(re.search(negative_pattern, clean_msg))

            if has_negation and has_confirm_kw:
                logger.info("[adv_booking.router] Route -> cancel (Negated confirmation, e.g. don't submit)")
                return "cancel"

            if has_cancel_kw and not has_confirm_kw:
                logger.info("[adv_booking.router] Route -> cancel (User declined confirmation)")
                return "cancel"

            if has_confirm_kw and not has_negation:
                logger.info("[adv_booking.router] Route -> create_booking (Confirmed)")
                return "create_booking"

            edit_words = ["edit", "edit details", "modify", "correct", "update"]
            field_words = ["location", "address", "date", "type", "area"]
            has_edit_kw = any(re.search(rf'\b{re.escape(w)}\b', clean_msg) for w in edit_words)
            has_specific_field = any(re.search(rf'\b{re.escape(f)}\b', clean_msg) for f in field_words)
            if has_edit_kw and not has_specific_field:
                logger.info("[adv_booking.router] Route -> edit_prompt")
                return "edit_prompt"
        logger.info("[adv_booking.router] Route -> confirm_booking")
        return "confirm_booking"
        
    logger.info(f"[adv_booking.router] Route -> ask_next (missing fields: {[f for f in ALL_FIELDS if not draft_booking.get(f)]})")
    return "ask_next"

# ==========================================
# GRAPH
# ==========================================
workflow_graph = StateGraph(AdvBookingState)

workflow_graph.add_node("intent_and_ui", intent_and_ui_node)
workflow_graph.add_node(
    "consent",
    make_consent_node(
        "adv_booking",
        "draft_booking",
        ALL_FIELDS,
        get_adv_cancellation_message,
        extra_reset_keys=["selected_slots", "applicant_details", "_awaiting_confirm", "_profile_handled"],
    ),
)
workflow_graph.add_node("extraction", extraction_node)
workflow_graph.add_node("slot_search", slot_search_node)
workflow_graph.add_node("confirm_booking", confirm_booking_node)
workflow_graph.add_node("edit_prompt", edit_prompt_node)
workflow_graph.add_node("create_booking", create_booking_node)
workflow_graph.add_node("ask_next", ask_next_node)
workflow_graph.add_node("cancel", cancel_booking_node)

workflow_graph.add_edge(START, "intent_and_ui")
workflow_graph.add_conditional_edges(
    "intent_and_ui",
    intent_router,
    {
        "consent": "consent",
        END: END
    }
)
workflow_graph.add_conditional_edges(
    "consent",
    consent_router,
    {
        "extraction": "extraction",
        END: END
    }
)
workflow_graph.add_conditional_edges(
    "extraction",
    router,
    {
        "slot_search": "slot_search",
        "confirm_booking": "confirm_booking",
        "edit_prompt": "edit_prompt",
        "create_booking": "create_booking",
        "ask_next": "ask_next",
        "cancel": "cancel"
    }
)
workflow_graph.add_edge("slot_search", END)
workflow_graph.add_edge("confirm_booking", END)
workflow_graph.add_edge("edit_prompt", END)
workflow_graph.add_edge("create_booking", END)
workflow_graph.add_edge("ask_next", END)
workflow_graph.add_edge("cancel", END)

adv_booking_graph = workflow_graph.compile(checkpointer=shared_memory)
