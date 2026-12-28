import os
import re
import json
import logging
import glob
import ast
import importlib
import yaml
from datetime import datetime, timedelta
from typing import Dict, Any, Optional
from dotenv import load_dotenv
from langchain_core.messages import HumanMessage
from prompts.intent_prompts import build_intent_classifier_prompt

from services.llm_client import get_llm_client

load_dotenv()

logger = logging.getLogger(__name__)

GROQ_API_KEY = os.environ.get("GROQ_API_KEY")
GROQ_MODEL = os.environ.get("GROQ_MODEL", "openai/gpt-oss-20b")
groq_client = None


# ============== DYNAMIC PER-TURN LANGUAGE DETECTION ==============
from services.voice_service import (
    ENGLISH_IN_DEVANAGARI,
    detect_language,
    detect_language_per_turn
)


# ============== LLM INTENT CLASSIFIER ==============

def classify_intent(query: str, history: list, lang: str, search_context: Optional[dict] = None, active_workflow: Optional[str] = None) -> dict:
    """Classifies user intent, extracts citizen name, and detects explicit questions.

    Args:
        query (str): The raw text message entered by the user.
        history (list): List of previous chat message turn dicts (e.g. role, content).
        lang (str): ISO language code of the user (e.g. 'en', 'hi').

    Returns:
        dict: Intent classification payload containing:
            - intent (str): Recognized intent (e.g. 'greeting', 'faq', 'booking_candidate',
              'login_query', 'login_claim', 'out_of_domain', 'unknown').
            - service (str | None): Target service plugin key if matched, else None.
            - emotion (str): Detected user emotion/sentiment (e.g. 'neutral', 'frustrated').
            - extracted_name (str | None): Citizen name if introduced in query, else None.
            - is_question (bool): True if the query explicitly asks an informational/FAQ question.
            - reasoning (str | None): Explanation from LLM or error reason.
            - classifier_failed (bool, optional): Present and True if classification failed
              (LLM error, invalid JSON, or Groq unconfigured).
    """
    global groq_client
    logger.info(f"[INTENT CLASSIFIER] Classifying intent for query='{query}', lang='{lang}'")

    recent_history = history[-3:] if history else []
    history_text = "\n".join([
        f"{turn.get('role', 'user').upper()}: {turn.get('content', '')}"
        for turn in recent_history
    ])

    classifier_prompt = build_intent_classifier_prompt(
        query=query,
        history_text=history_text,
        lang=lang,
        search_context=search_context,
        active_workflow=active_workflow,
    )

    try:
        client = get_llm_client()
        if not client.is_configured():
            logger.warning("[INTENT CLASSIFIER] LLM client unconfigured — defaulting to 'unknown'")
            return {
                "intent": "unknown",
                "reasoning": "LLM client unconfigured",
                "service": None,
                "emotion": "neutral",
                "extracted_name": None,
                "is_question": False,
                "confidence": None,
                "needs_clarification": True,
                "clarification_scope": "routing",
                "clarification_question": None,
                "classifier_failed": True,
            }

        response = client.chat.completions.create(
            model=GROQ_MODEL,
            messages=[{"role": "user", "content": classifier_prompt}],
            max_tokens=600,
            temperature=0.1
        )

        raw = response.choices[0].message.content.strip()
        json_match = re.search(r'\{.*\}', raw, re.DOTALL)
        if json_match:
            result = json.loads(json_match.group(0))
        else:
            raw_clean = raw.replace("```json", "").replace("```", "").strip()
            result = json.loads(raw_clean)
        logger.info(f"[INTENT CLASSIFIER] Parsed response: {result}")

        valid_intents = [
            "greeting", "faq", "profile", "out_of_domain", "login_query", "login_claim",
            "grievance_candidate", "grievance_confirm", "grievance_cancel", "grievance_status_candidate",
            "booking_candidate", "booking_confirm", "booking_cancel",
            "adv_candidate", "adv_confirm", "adv_cancel", "adv_status_candidate",
            "draft_resume", "draft_delete", "draft_save", "draft_continue_application", "end_conversation"
        ]
       
        if result.get("intent") not in valid_intents:
            logger.warning(f"[INTENT CLASSIFIER] Invalid intent '{result.get('intent')}' returned — resetting to 'unknown'")
            result["intent"] = "unknown"

        if "extracted_name" not in result:
            result["extracted_name"] = None

        if "is_question" not in result:
            result["is_question"] = result.get("intent") in ["faq", "login_query"]
        else:
            result["is_question"] = bool(result["is_question"])

        # Route status questions to the record search even when phrased as general questions.
        if result.get("intent") in ("adv_status_candidate", "grievance_status_candidate"):
            result["operation"] = "search"
            result["is_question"] = False
        elif not result.get("operation"):
            if result.get("intent") in ("adv_candidate", "booking_candidate", "grievance_candidate", "adv_confirm", "booking_confirm", "grievance_confirm"):
                result["operation"] = "create"
            elif result.get("intent") == "faq":
                result["operation"] = "faq"
            else:
                result["operation"] = "other"

        confidence = result.get("confidence")
        result["confidence"] = (
            float(confidence)
            if type(confidence) in (int, float)
            and 0 <= confidence <= 1
            else None
        )
        # Default to routing clarification whenever confidence/scope is missing or inconsistent
        scope = result.get("clarification_scope")
        if (
            scope not in ("routing", "field", "none")
            or result["confidence"] is None
            or result["intent"] == "unknown"
            or type(result.get("needs_clarification")) is not bool
            or (
                scope == "none"
                and result.get("needs_clarification")
            )
        ):
            scope = "routing"
        result["clarification_scope"] = scope
        result["needs_clarification"] = scope != "none"
        question = result.get("clarification_question")
        result["clarification_question"] = (
            question.strip()
            if isinstance(question, str) and question.strip()
            else None
        )
        logger.info(
            "[INTENT CONFIDENCE] intent=%s | operation=%s | "
            "confidence=%s | needs_clarification=%s | scope=%s",
            result["intent"],
            result.get("operation"),
            result["confidence"],
            result["needs_clarification"],
            result["clarification_scope"],
        )

        result["classifier_failed"] = False
        return result

    except Exception as e:
        logger.error(f"[INTENT CLASSIFIER] Classifier exception: {e}")
        return {
            "intent": "unknown",
            "reasoning": "classifier failed",
            "service": None,
            "emotion": "neutral",
            "extracted_name": None,
            "is_question": False,
            "confidence": None,
            "needs_clarification": True,
            "clarification_scope": "routing",
            "clarification_question": None,
            "classifier_failed": True,
        }


# ─── Config-driven services and system messages loader ─────────────────────────

def _load_system_config() -> dict:
    """Loads configuration dictionary from config.yml once at startup.

    Lookup Order:
        1. Root directory: `<project_root>/config.yml`
        2. Workflow directory fallback: `<project_root>/workflow/config.yml`
        3. Hardcoded empty dict `{}` if no config file is found or parsing fails.

    Returns:
        dict: Parsed YAML dictionary containing system_messages, memory, and services registry.
    """
    base_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    cfg_path = os.path.join(base_dir, "config.yml")
    if not os.path.exists(cfg_path):
        cfg_path = os.path.join(base_dir, "workflow", "config.yml")
    try:
        with open(cfg_path, "r", encoding="utf-8") as f:
            return yaml.safe_load(f) or {}
    except Exception as e:
        logger.error(f"Failed to load config.yml in _load_system_config: {e}")
        return {}

_SYSTEM_CONFIG: dict = _load_system_config()
_SERVICES_REGISTRY: list = _SYSTEM_CONFIG.get("services", [])


def build_greeting_response(lang: str, active_workflows: dict = None) -> str:
    """
    Returns a short, polite, professional greeting loaded from config.yml.
    """
    greet_cfg = _SYSTEM_CONFIG.get("system_messages", {}).get("greeting", {})
    if lang == "hi":
        return greet_cfg.get("response_hi", "नमस्ते! मैं UPYOG AI हूँ। मैं आपकी क्या सहायता कर सकता हूँ?")
    return greet_cfg.get("response_en", "Hello! I'm UPYOG AI. How can I help you today?")


# ==========================================
# DYNAMIC PLUGIN LOADER & ROUTER
# ==========================================

workflows: Dict[str, Any] = {}


def load_plugins():
    """Dynamically loads and registers all LangGraph workflow plugins from workflow/ folder."""
    base_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    workflow_dir = os.path.join(base_dir, "workflow")
    logger.info(f"Scanning for plugins in {workflow_dir}")
    
    for file_path in glob.glob(os.path.join(workflow_dir, "*.py")):
        module_name = os.path.basename(file_path)[:-3]
        if module_name in ["__init__", "base_state"] or module_name.startswith("."):
            continue
            
        try:
            module = importlib.import_module(f"workflow.{module_name}")
            graph_var_name = f"{module_name}_graph"
            if hasattr(module, graph_var_name):
                workflows[module_name] = getattr(module, graph_var_name)
                logger.info(f"Successfully registered workflow plugin: {module_name}")
        except Exception as e:
            logger.error(f"Failed to load plugin '{module_name}': {e}")


# Load plugins immediately
load_plugins()


def process_user_message(
    user_input: str,
    phone_number: str,
    session_id: str,
    target_workflow: str = "adv_booking",
    user_language: str = "en",
    operation: Optional[str] = None,
    search_context: Optional[dict] = None,
) -> Dict[str, Any]:
    """Dispatches user input to the correct LangGraph plugin workflow (adv_booking, grievance, etc)."""
    intent = target_workflow
    if intent not in workflows:
        return {"response": "This service is currently unavailable. Please try again later.", "status": "ok"}

    target_graph = workflows[intent]
    thread_key = phone_number if (phone_number and phone_number != "default") else session_id
    config = {"configurable": {"thread_id": thread_key}}

    graph_payload = {
        "messages": [HumanMessage(content=user_input)],
        "phone_number": phone_number,
        "session_id": session_id,
        "active_service": intent,
        "user_language": user_language,
    }
    # Pass the resolved action separately from the message so each workflow can route it directly.
    if operation is not None:
        graph_payload["operation"] = operation
    if search_context is not None:
        graph_payload["search_context"] = search_context

    try:
        events = target_graph.stream(
            graph_payload,
            config,
            stream_mode="values"
        )
        event_list = list(events) if events else []
    except Exception as stream_err:
        logger.error(f"[process_user_message] Workflow error in '{intent}': {stream_err}", exc_info=True)
        return {
            "response": "I apologize, but I encountered a temporary technical issue while processing this request. Please try again or rephrase your input.",
            "status": "ok",
            "input_type": "text",
            "options": []
        }

    final_message = None
    graph_input_type = "text"
    graph_options = []
    if event_list:
        for ev in event_list:
            if isinstance(ev, dict) and ev.get("messages"):
                final_message = ev["messages"][-1]
            if isinstance(ev, dict):
                ev_type = ev.get("input_type")
                ev_opts = ev.get("options")
                if ev_type is not None:
                    graph_input_type = ev_type
                if ev_opts is not None:
                    graph_options = ev_opts

    response_text = final_message.content if hasattr(final_message, "content") else str(final_message)
    
    input_type = graph_input_type or "text"
    options = graph_options or []
    
    # Parse <ui-dropdown>, <ui-button>, <ui-checkbox-group> options=[...] />
    choice_match = re.search(r'<ui-(dropdown|button|checkbox-group) options=\[([^\]]*)\]\s*/>', response_text)
    if choice_match:
        tag_type = choice_match.group(1)
        input_type = "choice" if tag_type in ["dropdown", "button"] else "checkbox"
        raw_options = choice_match.group(2)
        try:
            options = ast.literal_eval(f"[{raw_options}]")
        except Exception:
            options = [opt.strip().strip('\'"') for opt in raw_options.split(',')]
        response_text = re.sub(r'<ui-(dropdown|button|checkbox-group)[^>]+>', '', response_text).strip()
        
    min_date = None
    # Parse <ui-calendar ... />
    cal_match = re.search(r'<ui-calendar([^>]*)>', response_text)
    if cal_match:
        input_type = "date"
        cal_attrs = cal_match.group(1)
        min_date_match = re.search(r'minDate="([^"]*)"', cal_attrs)
        tomorrow_str = (datetime.now() + timedelta(days=1)).strftime("%Y-%m-%d")
        if min_date_match:
            val = min_date_match.group(1)
            if val == "tomorrow" or str(val).strip() <= datetime.now().strftime("%Y-%m-%d"):
                min_date = tomorrow_str
            else:
                min_date = str(val).strip()
        else:
            min_date = tomorrow_str
        response_text = re.sub(r'<ui-calendar[^>]*>', '', response_text).strip()
        
    # Parse <ui-file ... />
    if re.search(r'<ui-file[^>]*>', response_text):
        input_type = "file"
        response_text = re.sub(r'<ui-file[^>]*>', '', response_text).strip()
        
    # Parse <ui-slot-table data=[...] />
    slot_tag_match = re.search(r'<ui-slot-table data=(\[.*?\])\s*/>', response_text, re.DOTALL)
    if slot_tag_match:
        input_type = "slot_table"
        try:
            options = json.loads(slot_tag_match.group(1))
        except Exception:
            pass
        response_text = re.sub(r'<ui-slot-table[^>]*>', '', response_text).strip()

    # Parse <ui-booking-history data='[...]' /> or <ui-complaint-history data='[...]' />
    history_match = re.search(r"<ui-(booking|complaint)-history data='(\[.*?\])'\s*/>", response_text, re.DOTALL)
    if not history_match:
        history_match = re.search(r'<ui-(booking|complaint)-history data=(\[.*?\])\s*/>', response_text, re.DOTALL)
    if history_match:
        tag_kind = history_match.group(1)
        input_type = "complaint_history" if tag_kind == "complaint" else "booking_history"
        try:
            options = json.loads(history_match.group(2))
        except Exception:
            pass
        response_text = re.sub(r'<ui-(booking|complaint)-history[^>]*/>', '', response_text).strip()
    
    messages_list = []
    if "\n\n**Continuing Your " in response_text:
        parts = response_text.split("\n\n**Continuing Your ", 1)
        msg1 = parts[0].strip()
        msg2 = ("**Continuing Your " + parts[1]).strip()
        messages_list = [msg1, msg2]
    
    return {
        "response": response_text,
        "messages_list": messages_list,
        "input_type": input_type,
        "options": options,
        "min_date": min_date,
        "status": "done"
    }


def handle_adv_turn(session_id: str, user_input: str, auth_token: Optional[str] = None,
                    workflow: str = "booking", reset: bool = False,
                    file_name: Optional[str] = None, file_data: Optional[str] = None) -> Dict[str, Any]:
    """Proxy conversation directly to Local LangGraph Agent."""
    try:
        from services.user_service import extract_phone_from_session
        phone_number = extract_phone_from_session(session_id)
    except Exception:
        phone_number = "default"
    
    logger.info(f"[AdAgent] Calling local dynamic plugin engine with phone: {phone_number}")
    
    try:
        result = process_user_message(user_input, phone_number, session_id, target_workflow=workflow)
        logger.info(f"[PluginAgent] Response status: {result.get('status')}")
        return result
    except Exception as e:
        import traceback
        error_details = traceback.format_exc()
        logger.error(f"[AdAgent] Error running LangGraph:\n{error_details}")
        return {
            "response": "Sorry, something went wrong while processing your request. Please try again.",
            "status": "error"
        }


adv_sessions: Dict[str, Any] = {}
