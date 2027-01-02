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

# ============== CONFIG & DEFAULT VOICE / ASR / TTS SETTINGS ==============
BASE_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONFIG_YAML_PATH = os.path.join(BASE_DIR, "config.yml")

DEFAULT_SESSION_ID = "default"
SESSION_ID_REDACT_HASH_LEN = 8
DEFAULT_STOP_EVENT_TTL_SEC = "600"
DEFAULT_STOP_EVENT_MAX_ENTRIES = "2048"

DEFAULT_VOICE_CONFIG = {
    "audio": {
        "sampleRate": 16000,
        "channels": 1,
        "frameSize": 512,
    },
    "vad": {
        "silenceTimeoutMs": 1400,
        "maxUtteranceMs": 12000,
        "minSpeechMs": 250,
        "speechRmsThreshold": 0.015,
        "maxPreFrames": 12,
        "initialNoiseFloor": 0.006,
    },
}

DEFAULT_BHASHINI_ASR_CONFIG = {
    "enabled": False,
    "service_id": ASR_SERVICE_ID_MULTILINGUAL,
    "source_language": "hi",
    "sampling_rate": 16000,
    "timeout_sec": 15,
    "hinglish_output": True,
    "post_processors": ["itn", "transliteration"],
    "rate_limit_per_min": 30,
    "max_wav_bytes": 655360,
    "debug_log_transcript": False,
}

DEFAULT_TTS_CONFIG = {
    "max_chars": 8000,
    "rate_limit_per_min": 60,
    "max_concurrent_workers": 6,
}

EDGE_TTS_LANGS = ("en", "hi")
EDGE_TTS_DEFAULT_VOICE = "en-IN-NeerjaNeural"
EDGE_TTS_VOICE_MAP = {
    "en": {
        "female": "en-IN-NeerjaNeural",
        "male": "en-IN-PrabhatNeural",
    },
    "hi": {
        "female": "hi-IN-SwaraNeural",
        "male": "hi-IN-MadhurNeural",
    },
}
TTS_INDO_ARYAN_LANGS = ("hi", "mr", "bn", "gu", "pa", "as", "or")
TTS_DRAVIDIAN_LANGS = ("kn", "ml", "ta", "te")
TTS_MIN_AUDIO_BYTES = 100
BHASHINI_TTS_SAMPLING_RATE = 8000
BHASHINI_TTS_TIMEOUT_SEC = 15
BHASHINI_TRANSLATE_TIMEOUT_SEC = 10

ASR_MIN_WAV_BYTES = 100
ASR_LLM_NORMALIZER_MAX_TOKENS = 256
ASR_LLM_NORMALIZER_TEMPERATURE = 0.0
ASR_LLM_NORMALIZER_SYSTEM_PROMPT = (
    "Convert the given raw speech transcript into clean Hinglish or English text.\n"
    "Rules:\n"
    "1. If the spoken utterance is English written phonetically in Devanagari "
    "(e.g., 'व्हाट इज़ द पर्पस ऑफ़ उपयोग'), output proper English spelling "
    "('What is the purpose of UPYOG').\n"
    "2. If the spoken utterance is Hindi or Hindi+English mix "
    "(e.g., 'मेरा प्रॉपर्टी टैक्स स्टेटस बताओ'), output natural Hinglish in Roman script "
    "('Mera property tax status batao'). Keep Hindi grammar words in natural Hinglish; "
    "do NOT translate Hindi sentences into English.\n"
    "3. Preserve all numbers, digits, phone numbers, dates, amounts, and IDs verbatim.\n"
    "4. Always spell municipal/UPYOG terms properly:\n"
    "   - 'ई वेस्ट' / 'ई-वेस्ट' -> E-Waste (NEVER 'E West')\n"
    "   - UPYOG, e-challan, property tax, trade license, water and sewerage, advertisement booking, complaint, grievance.\n"
    "5. Reply with ONLY the transliteration/cleaned text — no reasoning, quotes, labels, or explanation."
)

PREROLL_MIN_WAV_BYTES = 100
PREROLL_WHISPER_MODEL = "whisper-large-v3-turbo"
PREROLL_WHISPER_TIMEOUT_SEC = 3.0
PREROLL_DEFAULT_MAX_B64_CHARS = "262144"

# ============== ROUTE & RATE-LIMIT CONSTANTS ==============
RATE_LIMIT_WINDOW_SEC = 60.0
RATE_LIMIT_MAX_KEYS = 4096
WAV_HEADER_BYTES = 44
MAX_SESSION_ID_LEN = 128
ASR_MAX_REQUEST_OVERHEAD_BYTES = 16384
TTS_MAX_WORKERS_CAP = 16
TTS_FIRST_PACKET_MIN_CHARS = 12
TTS_STREAM_LOOKAHEAD_WINDOW = 3
RAG_WARMUP_WAIT_TIMEOUT_SEC = 10
CHAT_HISTORY_SUMMARY_TRIGGER = 20
CHAT_HISTORY_SUMMARY_BATCH = 10
DEFAULT_GROQ_MODEL = "openai/gpt-oss-20b"
MEMORY_SUMMARY_MAX_TOKENS = 400
MEMORY_SUMMARY_TEMPERATURE = 0.3
OTP_RATE_LIMIT_WINDOW_SEC = 600
OTP_RATE_LIMIT_MAX_ATTEMPTS = 5
MOBILE_NUMBER_LENGTH = 10

# ============== LANGUAGE DETECTION & TRANSLITERATION CONSTANTS ==============
DEVANAGARI_ENGLISH_Q_WORDS = [
    "व्हाट", "वॉट", "हाउ", "व्हेन", "वेयर", "व्हाई", "हू", "विच",
]
HINDI_DEV_WORDS = [
    "है", "हैं", "था", "थी", "करोगे", "करो", "नहीं", "दो", "काम", "खराब", "चाहिए",
    "बताओ", "बताएं", "करना", "करते", "सकते", "सकता", "सकती", "कृपया", "भरें", "भरने", "करें", "किसे",
]
DEVANAGARI_ENGLISH_RATIO_THRESHOLD = 0.3
DEVANAGARI_RATIO_THRESHOLD = 0.5
ROMAN_HINDI_MIN_MATCHES = 2
ROMAN_HINDI_SHORT_MAX_WORDS = 3
ROMAN_HINDI_DISTINCT_WORDS = {
    "kya", "kaise", "kahan", "kyun", "kaun", "kab", "kitna", "kitni",
    "mujhe", "aapko", "mera", "meri", "mere", "humara", "hamare", "apna", "apni",
    "nahin", "nahi", "haan", "theek", "accha", "achha",
    "batao", "chahiye", "milega", "karo", "karein", "dijiye", "bataye", "bataiye",
    "dikhao", "dikhaye", "hatao", "mitado", "shikayat", "namaste", "dhanyawad",
    "samasya", "paani", "sadak", "kachra", "bijli",
}
HINGLISH_PHRASE_PATTERNS = [
    r"\bkya\s+hai\b", r"\bkaise\s+kare\b", r"\bkaise\s+karein\b",
    r"\bmujhe\s+", r"\bmera\s+", r"\bmeri\s+", r"\bmere\s+",
    r"\bshikayat\s+darj\b", r"\bpaani\s+ki\b", r"\bkaro\b", r"\bkarein\b",
    r"\bbatao\b", r"\bbataiye\b", r"\bdikhao\b", r"\bchahiye\b",
    r"\btheek\s+hai\b", r"\baapka\s+", r"\baapke\s+",
]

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
BUNDLED_JS_FILES = [
    "constants.js",
    "icons.js",
    "chat.js",
    "avatar.js",
    "audio-vad-fallback.js",
    "audio-barge-in.js",
    "audio-asr.js",
    "audio.js",
]
AVATAR_EMOTIONS = ("idle", "listening", "thinking", "talking")
