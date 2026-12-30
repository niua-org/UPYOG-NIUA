"""
Centralized constants for UPYOG Voice Bot backend services and routes.
"""

import os
import re
from dotenv import load_dotenv

load_dotenv()

# ============== BHASHINI API & SERVICE IDS ==============
BHASHINI_URL = "https://dhruva-api.bhashini.gov.in/services/inference/pipeline"
BHASHINI_HEADERS = {
    "Content-Type": "application/json",
    "ulcaApiKey": os.environ.get("BHASHINI_API_KEY"),
    "userID": os.environ.get("BHASHINI_USER_ID"),
    "Authorization": os.environ.get("BHASHINI_AUTH"),
}

TRANSLATION_SERVICE_ID = "ai4bharat/indictrans-v2-all-gpu--t4"
TTS_SERVICE_ID = "ai4bharat/indic-tts-coqui-indo_aryan-gpu--t4"
TTS_SERVICE_ID_DRAVIDIAN = "ai4bharat/indic-tts-coqui-dravidian-gpu--t4"
TTS_SERVICE_ID_MISC = "ai4bharat/indic-tts-coqui-misc-gpu--t4"
ASR_SERVICE_ID_MULTILINGUAL = "bhashini/bodhan/asr-transcribe-flex"

# ============== LANGUAGE DETECTION & TRANSLITERATION CONSTANTS ==============
ENGLISH_IN_DEVANAGARI = [
    "व्हाट", "वॉट", "हाउ", "व्हेन", "व्हेयर", "वेयर", "व्हाई", "हू", "विच",
    "इज", "आर", "वॉज", "वेयर", "हैव", "हैज", "डू", "डज",
    "कैन", "कुड", "विल", "वुड", "शुड", "मस्ट",
    "द", "थे", "ए", "एन", "इन", "ऑन", "एट", "बाय", "फॉर",
    "ऑफ", "टू", "फ्रॉम", "विद", "अबाउट", "ई", "पे", "पेमेंट", "फी", "फीस",
    "नंबर", "टोटल", "लिस्ट", "प्रोसेस", "स्टेटस", "ट्रेड", "लाइसेंस", "प्रॉपर्टी", "टैक्स",
    "एमओयू", "एनयूएलएम", "यूएलबी", "एनयूडीएम",
    "यूज़र", "सर्च", "सबमिट", "अप्लाई", "सर्विस", "स्टेट", "पोर्टल", "अकाउंट",
]

DEV_CONSONANTS = {
    "क": "k", "ख": "kh", "ग": "g", "घ": "gh", "ङ": "ng",
    "च": "ch", "छ": "chh", "ज": "j", "झ": "jh", "ञ": "ny",
    "ट": "t", "ठ": "th", "ड": "d", "ढ": "dh", "ण": "n",
    "त": "t", "थ": "th", "द": "d", "ध": "dh", "न": "n",
    "प": "p", "फ": "ph", "ब": "b", "भ": "bh", "म": "m",
    "य": "y", "र": "r", "ल": "l", "व": "v",
    "श": "sh", "ष": "sh", "स": "s", "ह": "h",
    "क़": "q", "ख़": "kh", "ग़": "gh", "ज़": "z", "ड़": "d", "ढ़": "dh", "फ़": "f",
    "य़": "y", "ऱ": "r", "ळ": "l",
}
DEV_VOWELS = {
    "अ": "a", "आ": "aa", "इ": "i", "ई": "ee", "उ": "u", "ऊ": "oo",
    "ऋ": "ri", "ए": "e", "ऐ": "ai", "ओ": "o", "औ": "au", "ऑ": "o", "ऍ": "e",
}
DEV_MATRAS = {
    "ा": "a", "ि": "i", "ी": "ee", "ु": "u", "ू": "oo",
    "ृ": "ri", "े": "e", "ै": "ai", "ो": "o", "ौ": "au", "ॉ": "o", "ॅ": "e",
}
DEV_OTHER = {
    "ं": "n", "ँ": "n", "ः": "h", "।": ".", "॥": ".",
    "०": "0", "१": "1", "२": "2", "३": "3", "४": "4",
    "५": "5", "६": "6", "७": "7", "८": "8", "९": "9",
}

# ============== TTS SANITIZATION & SENTENCE SPLITTING ==============
TTS_REGEX_PIPELINE = [
    (re.compile(r"<ui-[^>]*>"), ""),                                                        # UI tags
    (re.compile(r"\[(?:CANCEL_DRAFT|RELOAD|CLOSE|SUBMIT|OPTION|seed:\d+)\]", re.I), ""),   # Internal commands
    (re.compile(r"```[\s\S]*?```"), ""),                                                    # Code blocks
    (re.compile(r"`([^`]+)`"), r"\1"),                                                      # Inline code
    (re.compile(r"!\[[^\]]*\]\([^\)]+\)"), ""),                                             # Images
    (re.compile(r"\[([^\]]+)\]\([^\)]+\)"), r"\1"),                                         # Links
    (re.compile(r"(?m)^\s*(?:#{1,6}|[-*_]{3,}|>\s*|[-*+]\s+)\s*"), ""),                    # Headers, HRs, quotes, bullets
    (re.compile(r"[*~_]{1,3}([^*~_]+)[*~_]{1,3}"), r"\1"),                                  # Bold / Italic / Strike
    (re.compile(r"([A-Za-z0-9]+)[-_]([A-Za-z0-9]+)"), r"\1 \2"),                            # Hyphenated IDs/Dates -> Space
    (re.compile(r"[\U00010000-\U0010ffff\U00002600-\U000027BF\U0000FE00-\U0000FE0F|•–—\-\#\*~]"), " "),  # Emojis, pipes & symbols
    (re.compile(r"\s+"), " "),                                                              # Normalize whitespace
]

TTS_BRANDING_COMPILED = {
    "hi": [(re.compile(r"\bUPYOG\b|Upyog", re.I), "उपयोग"), (re.compile(r"\bNUDM\b"), "एन.यू.डी.एम."), (re.compile(r"\bMoHUA\b"), "मोहुआ")],
    "en": [(re.compile(r"\bUPYOG\b|Upyog", re.I), "Oop-yog"), (re.compile(r"\bNUDM\b"), "N-U-D-M"), (re.compile(r"\bMoHUA\b"), "Mo-hua")],
}

PROTECT_URL_RE = re.compile(r"https?://[^\s\)\]]+|www\.[^\s\)\]]+|[A-Za-z0-9_.+-]+@[A-Za-z0-9-]+\.[A-Za-z0-9-.]+")
PROTECT_NUM_RE = re.compile(r"\b\d+(?:\.\d+)+\b")
PROTECT_ABBR_RE = re.compile(
    r"\b(?:Mr|Mrs|Ms|Dr|Prof|Sr|Jr|St|No|Rs|Dept|Gov|Ltd|Pvt|Approx|approx|vs|etc|e\.g|i\.e|U\.S|U\.K)\.",
    re.IGNORECASE,
)
PROTECT_INITIALISM_RE = re.compile(r"(?:[A-Za-z\u0900-\u097F]\.){2,}")
MAX_SENTENCE_CHARS = 180

# ============== CHAT HANDLER DEFAULTS & WORKFLOW METADATA ==============
DEFAULT_WORKFLOW_INTENTS = [
    "grievance_candidate", "grievance_status_candidate", "grievance_confirm",
    "adv_candidate", "adv_status_candidate", "booking_candidate", "adv_confirm", "booking_confirm",
]

DEFAULT_QUESTION_STARTERS = [
    "what", "how", "why", "when", "where", "who", "which", "whose", "whom",
    "can i", "could you", "tell me", "explain", "meaning",
    "kya", "kaise", "kab", "kahan", "kyun", "kis", "batao", "bataiye",
]

DEFAULT_GOODBYE_KEYWORDS = [
    "bye", "goodbye", "exit", "quit", "tata", "alvida", "see you", "done for now", "band karo",
]

WORKFLOW_METADATA = {
    "adv_booking": {
        "draft_key": "draft_booking",
        "display_name": "Advertisement Booking",
        "display_name_hi": "विज्ञापन बुकिंग",
    },
    "grievance": {
        "draft_key": "draft_grievance",
        "display_name": "Grievance",
        "display_name_hi": "शिकायत",
    },
}

# ============== VALIDATOR CONSTANTS ==============
DOC_SPECS = {
    ".pdf": (b"%PDF-", {"application/pdf"}),
    ".png": (b"\x89PNG", {"image/png"}),
    ".jpg": (b"\xff\xd8\xff", {"image/jpeg", "image/jpg"}),
    ".jpeg": (b"\xff\xd8\xff", {"image/jpeg", "image/jpg"}),
}
ALLOWED_DOC_EXTENSIONS = set(DOC_SPECS)
MAX_DOC_SIZE_BYTES = 2 * 1024 * 1024  # 2 MB

# ============== STATIC ASSET CACHING CONSTANTS ==============
NO_CACHE_ASSET_FILES = {
    "audio.js",
    "audio-asr.js",
    "audio-barge-in.js",
    "audio-vad-fallback.js",
    "constants.js",
    "chat.js",
}
