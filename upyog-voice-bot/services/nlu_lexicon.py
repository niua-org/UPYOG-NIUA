"""
Central NLU Lexicon for UPYOG Voice Bot.

Provides standardized, high-performance vocabulary sets and intent classifiers
for user negations, cancellations, confirmations, and workflow restart triggers.
Used across chat handlers, grievance, and advertisement booking workflows.
"""

import logging
import os
import re
from functools import lru_cache
from typing import Iterable, Optional, Set, Tuple
import yaml

logger = logging.getLogger(__name__)

# ====================================================================
# 1. PURE REFUSAL & BARE NEGATIONS
# ====================================================================
# Matches single-word or short refusal answers (e.g., when asked for an optional/mandatory field)
BARE_NEGATIONS: Set[str] = {
    "no", "nope", "nah", "naw", "na", "nahi", "nahin", "na ji", "never",
    "none", "not now", "not really", "nothing", "nopes", "mat karo",
    "dont", "don't", "no thanks", "no please", "skip", "pass"
}

# ====================================================================
# 2. START NEW WORKFLOW / RESTART TRIGGERS
# ====================================================================
# Matches explicit requests to start fresh, discard an unconfirmed draft, or file a new application
# Note: Requires explicit quantifiers ('new', 'another', 'fresh', 'start over') so generic phrases
# like 'register complaint' do NOT accidentally wipe an existing draft from memory.
START_NEW_WORKFLOW_REGEX = re.compile(
    r'\b(?:new|another|fresh|start\s+over|restart|start\s+new|re-?file)\s+(?:complaints?|grievances?|applications?|bookings?|ads?)\b|'
    r'\b(?:file|register|lodge|start|create|make)\s+(?:another|a\s+new|new|fresh)\s+(?:complaints?|grievances?|applications?|bookings?|ads?)\b|'
    r'\b(?:start\s+over|restart|start\s+new|start\s+fresh|naya\s+complaint|nayi\s+shikayat|shuruaat\s+karo|shuru\s+se)\b',
    re.IGNORECASE
)

# ====================================================================
# 3. EXPLICIT WORKFLOW CANCELLATION & WITHDRAWAL
# ====================================================================
# Matches explicit commands to cancel, abort, or withdraw the current application
CANCEL_COMMAND_REGEX = re.compile(
    r'\b(?:cancel|withdraw|abort|leave\s+it|rehne\s+do|chhod\s+do|chodo|quit|exit|stop|discard)\b|'
    r'\b(?:clear\s+draft|delete\s+draft|cancel\s+draft|cancel\s+booking|cancel\s+complaint)\b|'
    r'\b(?:don\'t|dont|do\s+not|nahi)\s+(?:want\s+to\s+)?(?:file|submit|book|continue|proceed|karna|chahiye)\b',
    re.IGNORECASE
)

# ====================================================================
# 4. AFFIRMATIVE & CONFIRMATION
# ====================================================================
AFFIRMATIVE_WORDS: Set[str] = {
    "yes", "yeah", "yup", "yep", "sure", "ok", "okay", "fine", "proceed",
    "confirm", "submit", "haan", "ha", "sahi", "theek", "bilkul", "zaroor",
    "1", "option 1"
}

CONFIRM_ACTION_REGEX = re.compile(
    r'\b(?:confirm\s*&\s*submit|submit\s+complaint|confirm\s+complaint|submit\s+booking|'
    r'confirm\s+booking|submit\s+it|file\s+it|book\s+it|please\s+submit|please\s+confirm)\b',
    re.IGNORECASE
)
# ====================================================================
# 2. CONVERSATIONAL FILLER & GREETINGS (NOISE)
# ====================================================================
# Words that should NEVER be extracted as form field values (category, location, etc.)
CONVERSATIONAL_NOISE: Set[str] = {
    "yes", "yeah", "yup", "ya", "ok", "okay", "sure", "fine", "haan", "theek", "bilkul",
    "hi", "hello", "hey", "help", "kya", "what", "why", "kyun", "please",
    "continue", "proceed", "next", "resume", "aage", "badho"
}

EXCLUDED_FIELD_WORDS: Set[str] = BARE_NEGATIONS | CONVERSATIONAL_NOISE

# ====================================================================
# 5. CONVENIENCE MATCHER FUNCTIONS
# ====================================================================

def is_bare_negation(text: str) -> bool:
    """Returns True if the cleaned input is a pure refusal/negation like 'no', 'nahi'."""
    clean = re.sub(r'[\s_]+', ' ', (text or "").strip().lower())
    norm = re.sub(r'[\s_]+', '', clean)
    return clean in BARE_NEGATIONS or norm in BARE_NEGATIONS

def is_start_new_workflow(text: str) -> bool:
    """Returns True if user asks to start another complaint, new booking, or start over."""
    clean = (text or "").strip().lower()
    return bool(START_NEW_WORKFLOW_REGEX.search(clean))

def is_explicit_cancel(text: str) -> bool:
    """Returns True if user explicitly requests to cancel/withdraw/abandon the workflow."""
    clean = (text or "").strip().lower()
    return bool(CANCEL_COMMAND_REGEX.search(clean))

def is_affirmative(text: str) -> bool:
    """Returns True if user confirms/submits."""
    clean = re.sub(r'[\s_]+', ' ', (text or "").strip().lower())
    return clean in AFFIRMATIVE_WORDS or bool(CONFIRM_ACTION_REGEX.search(clean))

# ====================================================================
# 6. GENERIC SERVICE INITIATION
# ====================================================================
# Matches generic capability / service initiation requests (e.g. 'file a complaint', 'book an ad')
# without specific form data. If a draft exists, triggers the draft review card.
GENERIC_INITIATION_REGEX = re.compile(
    r'^(?:(?:can|could)\s+(?:i|you)\s+|help\s+me\s+|please\s+|'
    r'i\s+(?:want|need|wish)\s+to\s+)?'
    r'(?:file|register|lodge|start|create|make|submit|book)\s+'
    r'(?:a\s+|an\s+|the\s+)?'
    r'(?:complaints?|grievances?|applications?|bookings?|ads?|advertisements?|hoardings?)$|'
    r'^(?:complaint|grievance|shikayat|booking|advertisement|adv\s+booking|'
    r'ad\s+booking|advertisement\s+booking|pgr)(?:\s+(?:filing|registration|booking))?$|'
    r'^(?:file|register|lodge|book)\s+'
    r'(?:complaint|grievance|shikayat|booking|advertisement|ad)$|'
    r'^(?:mujhe\s+)?(?:complaint|shikayat|booking|advertisement)\s+'
    r'(?:karni|karna|darj\s+karni|darj\s+karna|karein|karo)(?:\s+hai)?$',
    re.IGNORECASE,
)

_GENERIC_PREFIX_RE = re.compile(
    r'^(?:(?:(?:can|could)\s+(?:i|you)|help\s+me|please|mujhe)\s+|'
    r'i\s+(?:want|would\s+like|need|wish)(?:\s+to)?\s+)',
    re.IGNORECASE,
)
_GENERIC_FILLER_WORDS = {
    "a", "an", "the", "for", "of", "my", "to", "in",
    "filing", "registration", "booking", "application", "request", "hai",
}

@lru_cache(maxsize=1)
def _load_generic_initiation_vocab() -> Tuple[Set[str], Set[str], Set[str]]:
    """Load and cache service-initiation vocabulary from config.yml.

    Args:
        None.

    Returns:
        A tuple of trigger words, service terms, and standalone service names.
        If configuration cannot be loaded, the built-in triggers are returned
        with any vocabulary collected before the error.
    """

    triggers={
        "file", "register", "lodge", "start", "create", "make", "submit", "book", "apply", "new", "raise",
        "open", "karna", "karni", "karein", "karo", "darj",
    }
    service_terms: Set[str]=set()
    standalone_names: Set[str]=set()
    config_path = os.path.join(
        os.path.dirname(os.path.dirname(os.path.abspath(__file__))),"config.yml"
    )
    try:
        if os.path.exists(config_path):
            with open(config_path, "r", encoding="utf-8") as f:
                cfg=yaml.safe_load(f) or {}
            trig_cfg = (
                cfg.get("system_messages", {})
                .get("workflow_templates",{})
                .get("initiation_triggers",{})
            )
            for lang_list in trig_cfg.values():
                if isinstance(lang_list, list):
                    triggers.update(str(t).strip().lower() for t in lang_list if t)

            for srv in cfg.get("services", []):
                s_key=(srv.get("key") or "").strip().lower()
                s_name=(srv.get("name") or "").strip().lower()
                s_name_hi=(srv.get("name_hi") or "").strip().lower()
                for val in (s_key, s_key.replace("_"," "), s_name, s_name_hi):
                    if val:
                        standalone_names.add(val)
                        service_terms.add(val)
                for kw in srv.get("keywords", []):
                    kw_clean=str(kw).strip().lower()
                    if kw_clean:
                        service_terms.add(kw_clean)
    except Exception as e:
        logger.warning(f"[nlu_lexicon] Failed to load generic initiation vocab from config.yml: {e}")

    return triggers, service_terms, standalone_names



def is_generic_service_initiation(text: str) -> bool:
    """Check whether text requests a service without supplying form details.

    Recognizes configured service names and aliases combined with initiation
    wording, as well as standalone service names.

    Args:
        text: Citizen's message.

    Returns:
        True when the message is recognized as a generic service initiation;
        otherwise, False.
    """
    clean = re.sub(r'\s*\([^)]*\)', '', (text or "").strip().lower())
    clean = re.sub(r'[?.!,]+$', '', clean).strip()
    if not clean:
        return False
    if GENERIC_INITIATION_REGEX.search(clean):
        return True

    triggers, service_terms, standalone_names = _load_generic_initiation_vocab()
    stripped = _GENERIC_PREFIX_RE.sub("", clean).strip()
    if stripped in standalone_names:
        return True
    tokens = stripped.split()
    has_trigger = any(tok in triggers for tok in tokens)
    no_trigger = " ".join(tok for tok in tokens if tok not in triggers).strip()
    if has_trigger and no_trigger in service_terms:
        return True

    remaining_tokens = [
        tok for tok in tokens
        if tok not in triggers and tok not in _GENERIC_FILLER_WORDS
    ]
    remaining = " ".join(remaining_tokens).strip()
    if not remaining:
        return False

    if has_trigger:
        return remaining in service_terms
    return remaining in standalone_names
# ====================================================================
# 7. DRAFT MENU SELECTION KEYWORDS
# ====================================================================
DRAFT_CONTINUE_KEYWORDS: Set[str] = {
    "continue", "resume", "continue application", "resume application",
    "draft continue", "draft resume", "jaari", "aage", "aage badho", "wahi se",
    "continue my application", "continue with my application", "continue my draft",
    "continue with my draft", "resume my application", "resume my draft"
}

DRAFT_START_NEW_KEYWORDS: Set[str] = {
    "start new", "start new application", "new application", "new",
    "fresh", "naya", "nayi", "shuru se", "restart", "start over",
    "naya application", "nayi shikayat", "new service", "new request",
    "start a new application", "start a new request", "start a new one"
}

DRAFT_CANCEL_KEYWORDS: Set[str] = {
    "cancel", "cancel draft", "delete draft", "delete", "discard",
    "clear", "remove", "hatao", "hata do", "hata", "radd", "mitado",
    "cancel my draft", "cancel the draft", "delete my draft", "discard my draft"
}

def _normalise_draft_choice(text: str) -> str:
    """Normalize a draft-action phrase before exact matching.

    Lowercases and collapses whitespace, removes surrounding punctuation, and
    strips supported polite introductory or trailing wording.

    Args:
        text: Citizen input or a configured action phrase.

    Returns:
        The normalized phrase. Empty or None input becomes an empty string.
    """
    clean = re.sub(r"\s+", " ", (text or "").strip().lower())

    #Remove punctuation before and after normalising common introductory wording.
    clean = re.sub(r"^[.!?,;:]+|[.!?,;:]+$", "", clean).strip()

    clean = re.sub(
        r"^(?:please|i want to|i would like to|i'd like to|"
        r"i want|i would like|can you|could you)\s+",
        "",
        clean,
    )
    clean = re.sub(r"\s+please$", "", clean)
    return re.sub(r"[.!?,;:]+$", "", clean).strip()


def _matches_exact_draft_action(text: str, keywords: Set[str]) -> bool:
    """Match a complete text phrase against draft-action keywords.

    Numeric choices are excluded because their meaning depends on the active
    menu and must be handled by parse_menu_selection().

    Args:
        text: Citizen's input.
        keywords: Text phrases for one draft action.

    Returns:
        True only when the normalized input exactly matches a normalized
        non-numeric keyword.
    """
    clean = _normalise_draft_choice(text)
    text_choices = {
        _normalise_draft_choice(keyword)
        for keyword in keywords
        if not re.fullmatch(r"(?:option\s*)?\d+", keyword.strip(), re.IGNORECASE)
    }
    return clean in text_choices


def is_exact_draft_continue_choice(text: str) -> bool:
    """Check whether the complete input requests continuing a saved draft.

    Args:
        text: Citizen's input.

    Returns:
        True for an exact supported continue/resume phrase; otherwise, False.
        Numeric menu options are not interpreted here.
    """
    return _matches_exact_draft_action(text, DRAFT_CONTINUE_KEYWORDS)


def is_exact_draft_start_new_choice(text: str) -> bool:
    """Check whether the complete input requests starting a new application.

    Args:
        text: Citizen's input.

    Returns:
        True for an exact supported start-new phrase; otherwise, False.
        Numeric menu options are not interpreted here.
    """
    return _matches_exact_draft_action(text, DRAFT_START_NEW_KEYWORDS)


def is_exact_draft_cancel_choice(text: str) -> bool:
    """Check whether the complete input requests cancelling a saved draft.

    Args:
        text: Citizen's input.

    Returns:
        True for an exact supported cancel/delete phrase; otherwise, False.
        Numeric menu options are not interpreted here.
    """
    return _matches_exact_draft_action(text, DRAFT_CANCEL_KEYWORDS)


def _matches_draft_action_prefix(text: str, keywords: Set[str]) -> bool:
    """Match an action keyword at the start of text.

    This permits additional words after the action phrase. Do not use it to
    resolve a displayed menu choice; use exact-choice helpers there.

    Args:
        text: Citizen's input.
        keywords: Text phrases for one draft action.

    Returns:
        True when normalized input equals a keyword or starts with a keyword
        followed by whitespace; otherwise, False.
    """
    clean = (text or "").strip().lower()
    return clean in keywords or any(clean.startswith(keyword + " ") for keyword in keywords)


def is_draft_continue(text: str) -> bool:
    """Detect a continue/resume intent, allowing words after the action.

    Args:
        text: Citizen's input.

    Returns:
        True when input begins with a supported continue/resume phrase;
        otherwise, False. This does not parse numeric menu choices.
    """
    return _matches_draft_action_prefix(text, DRAFT_CONTINUE_KEYWORDS)


def is_draft_start_new(text: str) -> bool:
    """Detect a start-new intent, allowing words after the action.

    Args:
        text: Citizen's input.

    Returns:
        True when input begins with a supported start-new phrase; otherwise,
        False. This does not parse numeric menu choices.
    """
    return _matches_draft_action_prefix(text, DRAFT_START_NEW_KEYWORDS)


def is_draft_cancel(text: str) -> bool:
    """Detect a cancel/delete intent, allowing words after the action.

    Args:
        text: Citizen's input.

    Returns:
        True when input begins with a supported cancel/delete phrase;
        otherwise, False. This does not parse numeric menu choices.
    """
    return _matches_draft_action_prefix(text, DRAFT_CANCEL_KEYWORDS)
# ====================================================================
# 8. GENERIC OPTION RESPONSES & WORKFLOW CANCEL INTENTS
# ====================================================================
GENERIC_OPTION_RESPONSES: Set[str] = {
    "yes", "no", "yeah", "yup", "ya", "ok", "okay", "sure",
    "confirm", "cancel", "haan", "nahi", "nahin", "1", "2",
    "option 1", "option 2"
}

WORKFLOW_CANCEL_INTENTS: Set[str] = {
    "adv_cancel", "booking_cancel", "grievance_cancel"
}

NIGHTLIGHT_YES_VALUES = {"yes", "haan", "ha", "y", "true", "required", "need", "needed", "yes please", "ji haan", "ji ha", "with nightlight"}
NIGHTLIGHT_NO_VALUES = {"no", "nahi", "nahin", "n", "false", "not required", "none", "no thanks", "ji nahi", "without nightlight"}

# ====================================================================
# 9. STRICT MENU SELECTION & WORD-BOUNDARY HELPERS
# ====================================================================
_QUANTITY_PHRASE_RE = re.compile(
    r'\b\d+\s+(?:saved\s+|active\s+)?(?:drafts?|applications?|requests?|bookings?|complaints?|items?|questions?)\b',
    re.IGNORECASE,
)
_EXPLICIT_OPTION_RE = re.compile(
    r'^\s*(\d+)\s*(?:[.)].*)?$|'
    r'\b(?:option|choice|number|no\.?|#)\s*(\d+)\b',
    re.IGNORECASE,
)
_ORDINAL_MAP = {
    "first": 1, "1st": 1,
    "second": 2, "2nd": 2,
    "third": 3, "3rd": 3,
    "fourth": 4, "4th": 4,
}
_ORDINAL_RE = re.compile(
    r'\b(first|1st|second|2nd|third|3rd|fourth|4th)\b'
    r'(?:\s+(?:one|option|draft|application|request))?',
    re.IGNORECASE,
)

_QUESTION_LIKE_RE = re.compile(
    r'^(?:how|what|why|when|where|which|who|explain|tell\s+me|kya|kaise|kyun)\b|'
    r'^(?:can|could)\s+you\s+(?:explain|describe|clarify|tell\s+me)\b',
    re.IGNORECASE,
)

_DRAFT_MENU_REFRESH_RE = re.compile(
    r'^(?:(?:please|can you|could you)\s+)?'
    r'(?:(?:i\s+(?:want|would like|need)\s+to)\s+)?'
    r'(?:(?:show|view|list|open|refresh|display|see)\s+)?'
    r'(?:me\s+)?'
    r'(?:(?:my|saved|active)\s+)*'
    r'drafts?'
    r'(?:\s+please)?[?.!,]*$',
    re.IGNORECASE,
)


def is_question_like(text: str) -> bool:
    """Heuristically flag text that looks like a question.

    A question mark or a recognized question starter is sufficient. This is a
    routing hint, not a full intent classifier; action requests ending in '?'
    may also return True and need service-intent handling to take precedence.

    Args:
        text: Citizen's input text.

    Returns:
        True when the text matches the question-like heuristic.
    """
    clean = (text or "").strip().lower()
    if not clean:
        return False
    if is_generic_service_initiation(clean):
        return False
    return bool("?" in clean or _QUESTION_LIKE_RE.match(clean))

def is_draft_menu_refresh(text: str, service_terms: Optional[Set[str]]=None,) -> bool:
    """Recognize a request to show or refresh saved drafts.

    Optionally removes configured service terms before matching, so service-
    specific phrases such as "show my grievance drafts" can use the same
    refresh grammar as "show my drafts".

    Args:
        text: Citizen's draft-refresh request.
        service_terms: Optional service terms to remove before matching.

    Returns:
        True when the complete remaining text matches a supported refresh phrase.
    """
    clean = (text or "").strip().lower()

    #Remove the selected service's configured name or alias, so
    #"show my grievance draft" uses the same command grammar as "show my draft".
    for term in sorted(service_terms or set(), key=len, reverse=True):
        term=term.strip().lower()
        if term:
            clean = re.sub(
                rf"(?<!\w){re.escape(term)}(?!\w)",
                " ",
                clean,
            )
    # The normalizer can expand an alias to "Advertisement (ADV)".
    # Once the configured terms are removed, discard the empty parentheses.
    clean = re.sub(r"\(\s*\)", " ", clean)
    clean = re.sub(r"[/,]+", " ", clean)
    clean = re.sub(r"\s+", " ", clean).strip()
    return bool(_DRAFT_MENU_REFRESH_RE.fullmatch(clean))

def parse_menu_selection(text: str, max_options: Optional[int] = None) -> Optional[int]:
    """Extracts a 1-based menu option number ONLY from explicit selections or ordinals.

    Rejects quantity phrases (e.g. '2 drafts', '3 applications') so numeric counts
    in natural language are never mistaken for menu option clicks.
    """
    clean = (text or "").strip().lower()

    if (
    not clean
    or _QUANTITY_PHRASE_RE.search(clean)
    or "?" in clean
    or is_question_like(clean)):
        return None

    chosen: Optional[int] = None
    m = _EXPLICIT_OPTION_RE.search(clean)
    if m:
        chosen = int(m.group(1) or m.group(2))
    else:
        om = _ORDINAL_RE.search(clean)
        if om:
            chosen = _ORDINAL_MAP.get(om.group(1).lower())

    if chosen is None:
        return None
    if max_options is not None and not (1 <= chosen <= max_options):
        return None
    return chosen


def contains_any_word(text: str, words: Iterable[str]) -> bool:
    """Check whether text contains any supplied term as a whole word.

    Word boundaries prevent partial matches such as "ad" inside "already".

    Args:
        text: Text to search.
        words: Terms to search for.

    Returns:
        True if any term matches at word boundaries; otherwise, False.
    """
    clean = (text or "").strip().lower()
    return any(re.search(rf'(?<!\w){re.escape(w)}(?!\w)', clean) for w in words)