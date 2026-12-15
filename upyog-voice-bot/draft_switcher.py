"""
src/workflow/draft_switcher.py — Dynamic Multi-Draft Switcher Engine
======================================================================
Detects active drafts for a citizen across all UPYOG modules (Qdrant DB),
renders interactive multi-draft selection menus, and manages switching
between active form contexts seamlessly.
"""

import os
import yaml
import logging
from typing import List, Dict, Any, Optional
from storage.qdrant_manager import MemoryManager
import re
from services.nlu_lexicon import (
    DRAFT_CANCEL_KEYWORDS,
    contains_any_word,
    is_explicit_cancel,
    is_question_like,
    parse_menu_selection,
)

logger = logging.getLogger(__name__)

def _load_services_config() -> dict:
    """Loads services registry from config.yml to get localized module names."""
    config_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "config.yml")
    try:
        if os.path.exists(config_path):
            with open(config_path, "r", encoding="utf-8") as f:
                cfg = yaml.safe_load(f)
            return {s["key"]: s for s in cfg.get("services", [])}
    except Exception as e:
        logger.error(f"Failed to load services config in draft switcher: {e}")
    return {}

_SERVICES_MAP = _load_services_config()

class MultiDraftSwitcher:
    """
    Manages multi-draft discovery, interactive selection menu rendering,
    and workflow context switching.
    """

    @staticmethod
    def inspect_and_render_switcher(phone_number: str, user_input: str = "", user_language: str = "en", plugin_name: Optional[str]= None) -> Dict[str, Any]:
        """Inspect saved drafts and prepare the appropriate draft response.

            Args:
                phone_number: Citizen identifier used to look up saved drafts.
                user_input: Original message, used to choose the response wording.
                user_language: Citizen's language code.
                plugin_name: If provided, inspect only this service's draft. If None,
                    inspect all saved drafts.

            Returns:
                A dictionary containing has_drafts, count, and drafts. When a draft
                exists, menu contains its display text. A single result also includes
                single_draft; a multi-draft result includes selectable options.
        """
        logger.info(f"[MultiDraftSwitcher.inspect_and_render_switcher] Inspecting drafts for (plugin=%s, lang=%s)", plugin_name or "all", user_language,)

        if plugin_name:
            draft = MemoryManager.get_draft_state(phone_number, plugin_name)
            drafts = [draft] if draft else []
        else:
            drafts = MemoryManager.get_all_draft_states(phone_number)


        if not drafts:
            logger.info(f"[MultiDraftSwitcher.inspect_and_render_switcher] 0 active drafts found for  plugin=%s", plugin_name)
            return {
                "has_drafts": False,
                "count": 0,
                "menu": None,
                "drafts": []
            }

        is_hinglish = any(w in user_input.lower() for w in ["hai", "koi", "btao", "dikhao", "karo", "kya", "mera", "mere", "aap", "haan"]) or user_language == "hi"

        if len(drafts) == 1:
            draft = drafts[0]
            plugin_key = draft.get("plugin_name", "unknown")
            service_info = _SERVICES_MAP.get(plugin_key, {})
            module_title = service_info.get("name", plugin_key.replace("_", " ").title())
            logger.info(f"[MultiDraftSwitcher.inspect_and_render_switcher] 1 active draft found: plugin key=%s (module_title=%s)", plugin_key, module_title)

            if is_hinglish:
                msg = f"Aapka ek saved draft mila hai: **{module_title}**.\nKya aap isey continue karna chahte hain ya naya form start karein?"
            else:
                msg = f"Found 1 saved draft: **{module_title}**.\nWould you like to continue this draft or start a new service request?"

            return {
                "has_drafts": True,
                "count": 1,
                "menu": msg,
                "single_draft": draft,
                "drafts": drafts
            }

        # Multiple active drafts exist (> 1) -> Build Dynamic Switcher Menu
        logger.info(f"[MultiDraftSwitcher.inspect_and_render_switcher] Rendering multi-draft switcher for {len(drafts)} drafts")
        if is_hinglish:
            menu_lines = [f"Namaste! Aapke **{len(drafts)} active drafts** saved hain. Aap kisey continue karna chahte hain?\n"]
        else:
            menu_lines = [f"Here are your **{len(drafts)} active saved drafts**. Which application would you like to continue?\n"]

        options = []
        for idx, draft in enumerate(drafts, start=1):
            plugin_key = draft.get("plugin_name", "unknown")
            service_info = _SERVICES_MAP.get(plugin_key, {})
            module_title = service_info.get("name", plugin_key.replace("_", " ").title())

            menu_lines.append(f"{idx}.  **{module_title}**")
            options.append(f"{idx}. {module_title}")

        if is_hinglish:
            menu_lines.append(f"{len(drafts) + 1}. **Start a New Service Request**")
            menu_lines.append(f"{len(drafts) + 2}. **Delete All Drafts**")
            menu_lines.append("\nKripya option button choose karein ya number type karein.")
        else:
            menu_lines.append(f"{len(drafts) + 1}. **Start a New Service Request**")
            menu_lines.append(f"{len(drafts) + 2}. **Delete All Drafts**")
            menu_lines.append("\nPlease select a button below or enter the option number.")

        options.append(f"{len(drafts) + 1}. Start New Service Request")
        options.append(f"{len(drafts) + 2}. Delete All Drafts")

        return {
            "has_drafts": True,
            "count": len(drafts),
            "menu": "\n".join(menu_lines),
            "options": options,
            "drafts": drafts
        }
    @staticmethod
    def service_terms(plugin_key: str) -> set:
        """Return configured match terms for one service.

        Terms include the service key, its spaced form, configured display names,
        and configured keywords. Plural forms are included only when explicitly
        configured; this method does not generate or singularise words.

        Args:
            plugin_key: Service key from the service configuration.

        Returns:
            Lowercase terms used to identify or select this service.
        """
        info = _SERVICES_MAP.get(plugin_key, {})
        base = {
            plugin_key,
            plugin_key.replace("_", " "),
            (info.get("name") or "").lower(),
            (info.get("name_hi") or "").lower(),
            *[k.lower() for k in info.get("keywords", [])],
        } - {""}
        return  base
    @staticmethod
    def resolve_citizen_selection(user_input: str, drafts: List[Dict[str, Any]]) -> Optional[Dict[str, Any]]:
        """Resolve an explicit reply to one draft in a displayed multi-draft menu.

        Numeric and ordinal replies select by menu position. Text replies must
        match a configured service term. Questions, cancellation requests,
        contradictory selections, and unrecognized text return None.

        Args:
            user_input: Citizen's reply to the menu.
            drafts: Draft records shown in that menu, in menu order.

        Returns:
            The selected draft record, or None when the reply is not a valid
            draft selection.
        """

        clean_input = user_input.strip().lower()
        if not clean_input:
            return None
        #1. Never treat questions as menu selections (e.g. "how to book grievances?")
        if is_question_like(clean_input):
            logger.info(f"[MultiDraftSwitcher] Question detected  - bypassing draft selection")
            return None

        #2. Reuse nlu_lexicon for cancel/delete commads. If user explicitly wants to delete, cancel, or clear, DO NOT resolve as a resume selection!
        if contains_any_word(clean_input, DRAFT_CANCEL_KEYWORDS) or is_explicit_cancel(clean_input):
            logger.info(f"[MultiDraftSwitcher.resolve_citizen_selection] Input contains deletion/cancellation keyword — bypassing resume selection")
            return None

        # 3. Selection-shaped service match (dynamic from config.yml _SERVICES_MAP)
        # Strip common selection wrappers and require an exact match against valid service
        # names/keywords so arbitrary statements (e.g. "grievance includes complaints") return None.
        candidate=re.sub(r'^(?:(?:i\s+)?(?:want|would\s+like|need)(?:\s+to)?|(?:continue|resume|open|select|choose|pick|go\s+with))\s+', '', clean_input)
        candidate=re.sub(r'^(?:my|the)\s+', '', candidate)
        candidate=re.sub(r'\s+(?:draft|application|request|form|please)$', '', candidate).strip()

        #4. Explicit numeric/ordinal selection (e.g., '2', 'option 2', '2. Advertisement Booking', 'second draft')
        chosen_num = parse_menu_selection(candidate, max_options=len(drafts)+2)
        if chosen_num is not None:
            idx = chosen_num - 1
            if 0 <= idx < len(drafts):
                chosen = drafts[idx]
                chosen_key = chosen.get("plugin_name","").lower()

                #GUARD: Reject contradictory input instead of silently opening the wrong draft.
                for other in drafts:
                    other_key= other.get("plugin_name","").lower()
                    if other_key!=chosen_key:
                        other_terms= MultiDraftSwitcher.service_terms(other_key)
                        if contains_any_word(clean_input, other_terms):
                            logger.warning(
                                f"[MultiDraftSwitcher] Contradictory selection rejected"
                                f"(option=%s, selected_plugin=%s, conflicting_plugin=%s )", chosen_num, chosen_key, other_key,
                            )
                            return None
                logger.info(f"[MultiDraftSwitcher.resolve_citizen_selection] Resolved by numeric index {idx} -> {chosen.get('plugin_name')}")
                return chosen
            return None #'Start New Service Request' or 'Delete All Drafts'

        # Check text/keyword selection matching module keys(including Hindi names)
        for draft in drafts:
            plugin_key = draft.get("plugin_name", "").lower()
            valid_names= MultiDraftSwitcher.service_terms(plugin_key)

            if candidate in valid_names:
                logger.info(f"[MultiDraftSwitcher.resolve_citizen_selection] Resolved by service name '{candidate}' -> {draft.get('plugin_name')}")
                return draft

        logger.warning(f"[MultiDraftSwitcher.resolve_citizen_selection] Could not resolve to any draft")
        return None
