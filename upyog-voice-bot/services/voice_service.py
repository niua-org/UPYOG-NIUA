import os
import re
import copy
import json
import logging
import asyncio
import tempfile
import base64
import hashlib
import requests
import threading
import time
import yaml
import edge_tts
from collections import OrderedDict
from typing import Dict, List, Optional, Tuple
from dotenv import load_dotenv

from services.constants import (
    CONFIG_YAML_PATH,
    DEFAULT_SESSION_ID,
    SESSION_ID_REDACT_HASH_LEN,
    DEFAULT_STOP_EVENT_TTL_SEC,
    DEFAULT_STOP_EVENT_MAX_ENTRIES,
    DEFAULT_VOICE_CONFIG,
    DEFAULT_BHASHINI_ASR_CONFIG,
    DEFAULT_TTS_CONFIG,
    EDGE_TTS_LANGS,
    EDGE_TTS_DEFAULT_VOICE,
    EDGE_TTS_VOICE_MAP,
    TTS_INDO_ARYAN_LANGS,
    TTS_DRAVIDIAN_LANGS,
    TTS_MIN_AUDIO_BYTES,
    BHASHINI_TTS_SAMPLING_RATE,
    BHASHINI_TTS_TIMEOUT_SEC,
    BHASHINI_TRANSLATE_TIMEOUT_SEC,
    ASR_MIN_WAV_BYTES,
    ASR_LLM_NORMALIZER_MAX_TOKENS,
    ASR_LLM_NORMALIZER_TEMPERATURE,
    ASR_LLM_NORMALIZER_SYSTEM_PROMPT,
    PREROLL_MIN_WAV_BYTES,
    PREROLL_WHISPER_MODEL,
    PREROLL_WHISPER_TIMEOUT_SEC,
    DEVANAGARI_ENGLISH_Q_WORDS,
    HINDI_DEV_WORDS,
    DEVANAGARI_ENGLISH_RATIO_THRESHOLD,
    DEVANAGARI_RATIO_THRESHOLD,
    ROMAN_HINDI_MIN_MATCHES,
    ROMAN_HINDI_SHORT_MAX_WORDS,
    ROMAN_HINDI_DISTINCT_WORDS,
    HINGLISH_PHRASE_PATTERNS,
)

load_dotenv()

logger = logging.getLogger(__name__)
USE_EDGE_TTS = os.environ.get("USE_EDGE_TTS", "True").strip().lower() == "true"

# Per-session stop events with TTL + max cap (thread-safe, replaces legacy global stop_generation)
_stop_events: "OrderedDict[str, Tuple[threading.Event, float]]" = OrderedDict()
_stop_events_lock = threading.Lock()
_STOP_EVENT_TTL_SEC = float(os.environ.get("STOP_EVENT_TTL_SEC", DEFAULT_STOP_EVENT_TTL_SEC))
_STOP_EVENT_MAX_ENTRIES = int(os.environ.get("STOP_EVENT_MAX_ENTRIES", DEFAULT_STOP_EVENT_MAX_ENTRIES))


def load_config_yaml() -> dict:
    """Safely loads config.yml as a dict, returning an empty dict on missing/invalid file."""
    if not os.path.exists(CONFIG_YAML_PATH):
        return {}
    try:
        with open(CONFIG_YAML_PATH, "r", encoding="utf-8") as f:
            cfg = yaml.safe_load(f) or {}
        return cfg if isinstance(cfg, dict) else {}
    except Exception as e:
        logger.warning(f"[CONFIG] Failed reading config.yml: {e}")
        return {}


def _prune_stop_events_locked(now: float) -> None:
    """Evicts expired or excess stop-event entries while _stop_events_lock is held."""
    cutoff = now - _STOP_EVENT_TTL_SEC
    expired = [k for k, (_, ts) in _stop_events.items() if ts < cutoff]
    for k in expired:
        _stop_events.pop(k, None)
    while len(_stop_events) > _STOP_EVENT_MAX_ENTRIES:
        _stop_events.popitem(last=False)


def _normalize_session_id(session_id: Optional[str]) -> str:
    """Normalizes a raw session_id into a non-empty lookup key (defaults to DEFAULT_SESSION_ID)."""
    sid = str(session_id or DEFAULT_SESSION_ID).strip()
    return sid or DEFAULT_SESSION_ID


def redact_session_id(session_id: Optional[str]) -> str:
    """Returns a short non-reversible identifier for logs so raw session/phone IDs are never logged."""
    sid = _normalize_session_id(session_id)
    digest = hashlib.sha256(sid.encode("utf-8")).hexdigest()[:SESSION_ID_REDACT_HASH_LEN]
    return f"{digest}(len={len(sid)})"


def register_stop_event(session_id: str) -> threading.Event:
    """Registers and resets a per-session stop Event at the start of a turn."""
    sid = _normalize_session_id(session_id)
    now = time.monotonic()
    with _stop_events_lock:
        _prune_stop_events_locked(now)
        ev = threading.Event()
        _stop_events[sid] = (ev, now)
        _stop_events.move_to_end(sid)
        return ev


def request_stop(session_id: str) -> bool:
    """Signals stop for a specific session_id only, bounded by TTL and max map size."""
    sid = _normalize_session_id(session_id)
    now = time.monotonic()
    with _stop_events_lock:
        _prune_stop_events_locked(now)
        entry = _stop_events.get(sid)
        ev = entry[0] if entry is not None else threading.Event()
        ev.set()
        _stop_events[sid] = (ev, now)
        _stop_events.move_to_end(sid)
    logger.info(f"[VOICE STOP] Stop requested for sid={redact_session_id(sid)}")
    return True


def clear_stop(session_id: str, expected_event: Optional[threading.Event] = None) -> None:
    """Clears and removes the stop Event for session_id (if it still matches expected_event when provided)."""
    sid = _normalize_session_id(session_id)
    now = time.monotonic()
    with _stop_events_lock:
        _prune_stop_events_locked(now)
        entry = _stop_events.get(sid)
        if entry is None:
            return
        if expected_event is not None and entry[0] is not expected_event:
            return
        _stop_events.pop(sid, None)
        entry[0].clear()


def is_stop_requested(session_id: str) -> bool:
    """Checks whether an unexpired stop signal is active for session_id."""
    sid = _normalize_session_id(session_id)
    now = time.monotonic()
    with _stop_events_lock:
        _prune_stop_events_locked(now)
        entry = _stop_events.get(sid)
        if entry is None:
            return False
        ev, ts = entry
        if (now - ts) > _STOP_EVENT_TTL_SEC:
            _stop_events.pop(sid, None)
            return False
        return bool(ev.is_set())

from services.constants import (
    BHASHINI_URL,
    BHASHINI_HEADERS,
    TRANSLATION_SERVICE_ID,
    TTS_SERVICE_ID,
    TTS_SERVICE_ID_DRAVIDIAN,
    TTS_SERVICE_ID_MISC,
    ASR_SERVICE_ID_MULTILINGUAL,
    ENGLISH_IN_DEVANAGARI,
    DEV_CONSONANTS as _DEV_CONSONANTS,
    DEV_VOWELS as _DEV_VOWELS,
    DEV_MATRAS as _DEV_MATRAS,
    DEV_OTHER as _DEV_OTHER,
    TTS_REGEX_PIPELINE as _TTS_REGEX_PIPELINE,
    TTS_BRANDING_COMPILED as _TTS_BRANDING_COMPILED,
    PROTECT_URL_RE as _PROTECT_URL_RE,
    PROTECT_NUM_RE as _PROTECT_NUM_RE,
    PROTECT_ABBR_RE as _PROTECT_ABBR_RE,
    PROTECT_INITIALISM_RE as _PROTECT_INITIALISM_RE,
    MAX_SENTENCE_CHARS as _MAX_SENTENCE_CHARS,
)


def detect_language(text: str) -> dict:
    if not text or not text.strip():
        result = {'lang': 'en', 'script': 'english', 'search_lang': 'en'}
        logger.debug(f"[LANG DETECT] Empty text provided -> default result: {result}")
        return result

    text = text.strip()
    words = text.split()
    total_alpha = sum(1 for c in text if c.isalpha())

    if total_alpha == 0:
        result = {'lang': 'en', 'script': 'english', 'search_lang': 'en'}
        logger.debug(f"[LANG DETECT] No alpha characters in '{text}' -> result: {result}")
        return result

    # Count Devanagari characters
    devanagari_chars = sum(1 for c in text if 'ऀ' <= c <= 'ॿ')
    devanagari_ratio = devanagari_chars / total_alpha

    if devanagari_ratio > DEVANAGARI_RATIO_THRESHOLD:
        # Check for transliterated English question words first
        if any(w in text for w in DEVANAGARI_ENGLISH_Q_WORDS):
            result = {'lang': 'en', 'script': 'transliterated_english', 'search_lang': 'en'}
            logger.info(f"[LANG DETECT] Devanagari English question word detected in '{text}' -> result: {result}")
            return result

        # Check for pure Hindi words in Devanagari script
        if any(w in words for w in HINDI_DEV_WORDS):
            result = {'lang': 'hi', 'script': 'devanagari', 'search_lang': 'hi'}
            logger.info(f"[LANG DETECT] Devanagari Hindi words detected in '{text}' -> result: {result}")
            return result

        english_word_count = sum(1 for w in words if any(eng == w for eng in ENGLISH_IN_DEVANAGARI))
        english_ratio = english_word_count / len(words) if words else 0

        if english_ratio >= DEVANAGARI_ENGLISH_RATIO_THRESHOLD:
            result = {'lang': 'en', 'script': 'transliterated_english', 'search_lang': 'en'}
            logger.info(f"[LANG DETECT] Devanagari English words ratio {english_ratio:.2f} in '{text}' -> result: {result}")
            return result

        result = {'lang': 'hi', 'script': 'devanagari', 'search_lang': 'hi'}
        logger.info(f"[LANG DETECT] Devanagari script detected in '{text}' -> result: {result}")
        return result

    # Roman script — check for Hindi phonetics
    text_lower = text.lower()
    words_lower = re.findall(r'\b\w+\b', text_lower)

    has_phrase = any(re.search(p, text_lower) for p in HINGLISH_PHRASE_PATTERNS)
    hindi_matches = [w for w in words_lower if w in ROMAN_HINDI_DISTINCT_WORDS]

    if has_phrase or len(hindi_matches) >= ROMAN_HINDI_MIN_MATCHES or (len(words_lower) <= ROMAN_HINDI_SHORT_MAX_WORDS and len(hindi_matches) >= 1):
        result = {'lang': 'hi', 'script': 'roman_hindi', 'search_lang': 'hi'}
        logger.info(f"[LANG DETECT] Roman Hindi phonetic words matched ({len(hindi_matches)}) in '{text}' -> result: {result}")
        return result

    result = {'lang': 'en', 'script': 'english', 'search_lang': 'en'}
    logger.info(f"[LANG DETECT] Defaulting to English for '{text}' -> result: {result}")
    return result


def detect_language_per_turn(text: str) -> tuple:
    info = detect_language(text)
    return info['lang'], info['script']


# ============== BHASHINI TRANSLATION ==============

def translate_text_bhashini(text: str, source_lang: str, target_lang: str):
    logger.info(f"[BHASHINI TRANSLATE] Translating {len(text)} chars from {source_lang} to {target_lang}")
    payload = {
        "pipelineTasks": [
            {
                "taskType": "translation",
                "config": {
                    "language": {
                        "sourceLanguage": source_lang,
                        "targetLanguage": target_lang
                    }
                },
                "serviceId": TRANSLATION_SERVICE_ID
            }
        ],
        "inputData": {
            "input": [{"source": text}]
        }
    }

    try:
        response = requests.post(BHASHINI_URL, headers=BHASHINI_HEADERS, json=payload, timeout=BHASHINI_TRANSLATE_TIMEOUT_SEC)
        if response.status_code == 200:
            translation_output = response.json()["pipelineResponse"][0]["output"][0]["target"]
            logger.info(f"[BHASHINI TRANSLATE] Success: '{text[:30]}...' -> '{translation_output[:30]}...'")
            return translation_output
        else:
            logger.error(f"[BHASHINI TRANSLATE] Failed with status code {response.status_code}: {response.text}")
            return None
    except Exception as e:
        logger.error(f"[BHASHINI TRANSLATE] Exception: {e}")
        return None


def translate_text(text: str, source_lang: str, target_lang: str) -> str:
    if source_lang == target_lang or not text:
        logger.debug(f"[TRANSLATE] Skipping translation since source_lang ({source_lang}) == target_lang ({target_lang})")
        return text
    translated = translate_text_bhashini(text, source_lang, target_lang)
    if translated:
        return translated
    logger.warning("[TRANSLATE] Bhashini translation returned None, falling back to original text.")
    return text


# ============== TEXT-TO-SPEECH (TTS) ==============

async def generate_edge_tts(text: str, voice: str, output_path: str):
    communicate = edge_tts.Communicate(text, voice)
    await communicate.save(output_path)


# Pre-compiled TTS pipelines imported from services/constants.py


def clean_text_for_tts(text: str, language_code: str = "en") -> str:
    """Fast, pre-compiled markdown and symbol sanitizer for natural voice synthesis."""
    if not text:
        return ""

    for pattern, replacement in _TTS_REGEX_PIPELINE:
        text = pattern.sub(replacement, text)

    for pattern, replacement in _TTS_BRANDING_COMPILED.get(language_code, _TTS_BRANDING_COMPILED["en"]):
        text = pattern.sub(replacement, text)

    return text.strip()


def text_to_speech(text: str, language_code: str, gender: str = "female"):
    """Use Edge TTS when selected, with Bhashini as fallback."""
    logger.info(f"[TTS GENERATION] Input text length: {len(text)} | Language: '{language_code}' | Gender: '{gender}' | USE_EDGE_TTS={USE_EDGE_TTS}")

    # Clean markdown, headers and apply pronunciation rules
    text = clean_text_for_tts(text, language_code)

    # Ensure script matches language
    if language_code == "en" and any('ऀ' <= c <= 'ॿ' for c in text):
        logger.info("[TTS SCRIPT FIX] Devanagari detected in English TTS text — translating to English")
        text = translate_text(text, "hi", "en")
    elif language_code == "hi" and not any('ऀ' <= c <= 'ॿ' for c in text):
        logger.info("[TTS SCRIPT FIX] Non-Devanagari detected in Hindi TTS text — translating to Hindi")
        text = translate_text(text, "en", "hi")

    logger.info(f"[TTS] Generating TTS for language: {language_code}")

    # Edge TTS is configured here for English and Hindi only.
    if USE_EDGE_TTS and language_code in EDGE_TTS_LANGS:
        lang_voices = EDGE_TTS_VOICE_MAP.get(language_code, {})
        voice = lang_voices.get(gender, lang_voices.get("female", EDGE_TTS_DEFAULT_VOICE))
        logger.info(f"[TTS EDGE-TTS] Attempting Edge-TTS with voice '{voice}' (lang={language_code}, gender={gender})")
        try:
            with tempfile.NamedTemporaryFile(delete=False, suffix='.mp3') as temp_audio:
                temp_path = temp_audio.name
            try:
                asyncio.run(generate_edge_tts(text, voice, temp_path))
            except Exception as e:
                logger.error(f"[TTS EDGE-TTS] Edge-TTS generation exception: {e}")
            
            with open(temp_path, "rb") as f:
                raw_audio = f.read()
            os.unlink(temp_path)
            
            if len(raw_audio) > TTS_MIN_AUDIO_BYTES:
                logger.info(f"[TTS EDGE-TTS] Successfully generated audio. Payload length: {len(raw_audio)} bytes")
                return base64.b64encode(raw_audio).decode('utf-8')
            else:
                logger.error("[TTS EDGE-TTS] Edge-TTS generated empty or invalid audio file, falling back to Bhashini.")
        except Exception as e:
            logger.error(f"[TTS EDGE-TTS] Edge-TTS failed: {e}. Falling back to Bhashini...")
    elif USE_EDGE_TTS:
        logger.info(f"[TTS] No Edge TTS voice configured for '{language_code}'; using Bhashini.")
    else:
        logger.info("[TTS] USE_EDGE_TTS is false; using Bhashini directly.")

    # Use Bhashini when selected or when Edge TTS is unavailable/fails.
    if language_code == "en":
        tts_service_id = TTS_SERVICE_ID_MISC
    elif language_code in TTS_INDO_ARYAN_LANGS:
        tts_service_id = TTS_SERVICE_ID
    elif language_code in TTS_DRAVIDIAN_LANGS:
        tts_service_id = TTS_SERVICE_ID_DRAVIDIAN
    else:
        tts_service_id = TTS_SERVICE_ID_MISC

    logger.info(f"[TTS BHASHINI] Triggering Bhashini TTS with serviceId '{tts_service_id}' for lang '{language_code}'")

    payload = {
        "pipelineTasks": [{"taskType": "tts", "config": {"language": {"sourceLanguage": language_code}, "serviceId": tts_service_id, "gender": gender, "samplingRate": BHASHINI_TTS_SAMPLING_RATE}}],
        "inputData": {"input": [{"source": text}]}
    }

    try:
        response = requests.post(BHASHINI_URL, headers=BHASHINI_HEADERS, json=payload, timeout=BHASHINI_TTS_TIMEOUT_SEC)
        if response.status_code == 200:
            audio_data = response.json()["pipelineResponse"][0]["audio"][0]["audioContent"]
            logger.info(f"[TTS BHASHINI] Successfully generated audio. Payload length: {len(audio_data)} chars")
            return audio_data
        logger.error(f"[TTS BHASHINI] Bhashini status code {response.status_code}: {response.text}")
        return None
    except Exception as e:
        logger.error(f"[TTS BHASHINI] Bhashini TTS Error: {e}")
        return None


# ============== SENTENCE SPLITTING & PER-CHUNK TTS ==============


def _split_long_clause(clause: str, max_len: int = _MAX_SENTENCE_CHARS) -> List[str]:
    """Splits a single sentence exceeding max_len at punctuation or word boundaries."""
    clause = clause.strip()
    if not clause:
        return []
    if len(clause) <= max_len:
        return [clause]

    parts: List[str] = []
    remaining = clause
    while len(remaining) > max_len:
        window = remaining[:max_len + 1]
        cut = -1
        # Prefer splitting at comma/semicolon/colon/dash inside the window
        for sep in [', ', '; ', ': ', ' — ', ' - ']:
            pos = window.rfind(sep)
            if pos >= max_len // 3:
                cut = pos + len(sep.rstrip())
                break
        if cut == -1:
            pos = window.rfind(' ')
            if pos > 0:
                cut = pos
            else:
                cut = max_len
        chunk = remaining[:cut].strip()
        if chunk:
            parts.append(chunk)
        remaining = remaining[cut:].strip()
    if remaining:
        parts.append(remaining)
    return parts


def split_into_sentences(text: str, max_chars: int = _MAX_SENTENCE_CHARS) -> List[str]:
    """Splits text on '.', '!', '?', and Hindi danda ('।') keeping chunks <= 180 chars.

    Does not split inside numbers/decimals, abbreviations, initialisms, list numbers, or URLs/emails.
    """
    if not text or not str(text).strip():
        return []

    working = str(text).strip()
    working = re.sub(r'\s+', ' ', working)

    placeholders: Dict[str, str] = {}

    def _mask(match: re.Match) -> str:
        """Replaces a protected span (URL, decimal, abbreviation) with a unique placeholder token."""
        token = f"__SENT_PROT_{len(placeholders)}__"
        placeholders[token] = match.group(0)
        return token

    # Protect URLs/emails, initialisms, abbreviations, decimals, and numbered list markers
    working = _PROTECT_URL_RE.sub(_mask, working)
    working = _PROTECT_INITIALISM_RE.sub(_mask, working)
    working = _PROTECT_ABBR_RE.sub(_mask, working)
    working = _PROTECT_NUM_RE.sub(_mask, working)
    working = re.sub(r'(?:(?<=^)|(?<=\s))\d+\.(?=\s)', _mask, working)

    # Split after sentence-ending punctuation followed by whitespace (or optional whitespace for Hindi danda)
    raw_segments = re.split(r'(?<=[.!?])\s+|(?<=।)\s*', working)

    sentences: List[str] = []
    for seg in raw_segments:
        restored = seg
        # Restore in reverse order in case nested
        for token in reversed(list(placeholders.keys())):
            if token in restored:
                restored = restored.replace(token, placeholders[token])
        restored = restored.strip()
        if not restored:
            continue
        sentences.extend(_split_long_clause(restored, max_len=max_chars))

    return sentences


def synthesize_sentence_chunk(
    text: str,
    language: str,
    session_id: str = "default",
    gender: str = "female"
) -> Optional[str]:
    """Synthesizes a single sentence chunk if stop has not been requested for session_id."""
    if is_stop_requested(session_id):
        logger.info(f"[TTS CHUNK] Aborted before synthesis for session={session_id}")
        return None

    cleaned = clean_text_for_tts(text, language)
    if not cleaned:
        return None

    audio_b64 = text_to_speech(text, language, gender=gender)
    if is_stop_requested(session_id):
        logger.info(f"[TTS CHUNK] Discarded synthesized chunk after stop for session={session_id}")
        return None
    return audio_b64


def _get_bhashini_asr_config() -> dict:
    """Reads bhashini_asr settings from config.yml with centralized defaults."""
    defaults = copy.deepcopy(DEFAULT_BHASHINI_ASR_CONFIG)
    cfg = load_config_yaml()
    asr_cfg = cfg.get("bhashini_asr") or {}
    if isinstance(asr_cfg, dict):
        defaults.update({k: v for k, v in asr_cfg.items() if v is not None})
    return defaults


def get_voice_config() -> dict:
    """Returns audio capture and VAD config from config.yml with centralized defaults."""
    result = copy.deepcopy(DEFAULT_VOICE_CONFIG)
    cfg = load_config_yaml()
    asr_cfg = cfg.get("bhashini_asr") or {}
    if isinstance(asr_cfg, dict) and asr_cfg.get("sampling_rate") is not None:
        result["audio"]["sampleRate"] = int(asr_cfg["sampling_rate"])

    voice_cfg = cfg.get("voice") or {}
    if isinstance(voice_cfg, dict):
        audio_cfg = voice_cfg.get("audio") or {}
        if isinstance(audio_cfg, dict):
            _apply_voice_overrides(result["audio"], audio_cfg, {
                "sampleRate": ("sample_rate", "sampleRate", int),
                "channels": ("channels", "channels", int),
                "frameSize": ("frame_size", "frameSize", int),
            })
        vad_cfg = voice_cfg.get("vad") or {}
        if isinstance(vad_cfg, dict):
            _apply_voice_overrides(result["vad"], vad_cfg, {
                "silenceTimeoutMs": ("silence_timeout_ms", "silenceTimeoutMs", int),
                "maxUtteranceMs": ("max_utterance_ms", "maxUtteranceMs", int),
                "minSpeechMs": ("min_speech_ms", "minSpeechMs", int),
                "speechRmsThreshold": ("speech_rms_threshold", "speechRmsThreshold", float),
                "maxPreFrames": ("max_pre_frames", "maxPreFrames", int),
                "initialNoiseFloor": ("initial_noise_floor", "initialNoiseFloor", float),
            })
    return result


def _apply_voice_overrides(target: dict, source: dict, key_map: dict) -> None:
    """Applies snake_case or camelCase config overrides onto a target voice config section."""
    for out_key, (snake_key, camel_key, caster) in key_map.items():
        raw = source.get(snake_key) if source.get(snake_key) is not None else source.get(camel_key)
        if raw is not None:
            try:
                target[out_key] = caster(raw)
            except (TypeError, ValueError):
                pass


def _get_tts_config() -> dict:
    """Reads tts limit, rate-limit, and pool concurrency settings from config.yml / env."""
    defaults = copy.deepcopy(DEFAULT_TTS_CONFIG)
    cfg = load_config_yaml()
    tts_cfg = cfg.get("tts") or {}
    if isinstance(tts_cfg, dict):
        defaults.update({k: v for k, v in tts_cfg.items() if v is not None})
    if os.environ.get("TTS_MAX_CHARS"):
        try:
            defaults["max_chars"] = int(os.environ["TTS_MAX_CHARS"])
        except ValueError:
            pass
    if os.environ.get("TTS_RATE_LIMIT_PER_MIN"):
        try:
            defaults["rate_limit_per_min"] = int(os.environ["TTS_RATE_LIMIT_PER_MIN"])
        except ValueError:
            pass
    if os.environ.get("TTS_POOL_WORKERS"):
        try:
            defaults["max_concurrent_workers"] = int(os.environ["TTS_POOL_WORKERS"])
        except ValueError:
            pass
    return defaults


# Devanagari-to-Hinglish lookup maps imported from services/constants.py


def _devanagari_word_to_hinglish(word: str) -> str:
    """Transliterates a single Devanagari word to natural Romanized Hinglish."""
    out = []
    n = len(word)
    i = 0
    while i < n:
        ch = word[i]
        if i + 1 < n and word[i + 1] == "\u093c" and (ch + "\u093c") in _DEV_CONSONANTS:
            ch = ch + "\u093c"
            step = 2
        else:
            step = 1

        if ch in _DEV_CONSONANTS:
            base = _DEV_CONSONANTS[ch]
            nxt = word[i + step] if (i + step) < n else ""
            if nxt == "्":
                out.append(base)
                i += step + 1
            elif nxt in _DEV_MATRAS:
                out.append(base + _DEV_MATRAS[nxt])
                i += step + 1
            else:
                is_word_end = (i + step) >= n or word[i + step] in _DEV_OTHER
                out.append(base if is_word_end else (base + "a"))
                i += step
        elif ch in _DEV_VOWELS:
            out.append(_DEV_VOWELS[ch])
            i += step
        elif ch in _DEV_OTHER:
            out.append(_DEV_OTHER[ch])
            i += step
        elif ch == "\u093c" or ch == "्":
            i += 1
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def _devanagari_to_hinglish(text: str) -> str:
    """Offline fallback: converts Devanagari spans into Romanized text when LLM is unavailable."""
    if not text or not any("\u0900" <= c <= "\u097f" for c in text):
        return text
    return re.sub(r"[\u0900-\u097f]+", lambda m: _devanagari_word_to_hinglish(m.group(0)), text).strip()


def _normalize_asr_to_hinglish(raw_text: str) -> str:
    """Normalizes Bhashini ASR Devanagari output into proper English or natural Hinglish.

    Why: Bhashini ASR with sourceLanguage='hi' often outputs English phrases phonetically
    in Devanagari (e.g. 'व्हाट इज़ द पर्पस ऑफ़ उपयोग'). Naive character transliteration
    produces broken text ('vhat iz d parpas oph upayog'). Using UnifiedLLMClient restores
    proper English spelling and natural Romanized Hinglish, with character fallback offline.
    """
    if not raw_text or not any("\u0900" <= c <= "\u097f" for c in raw_text):
        return raw_text

    try:
        from services.llm_client import get_llm_client
        client = get_llm_client()
        if client and client.is_configured():
            resp = client.create_completion(
                messages=[
                    {
                        "role": "system",
                        "content": ASR_LLM_NORMALIZER_SYSTEM_PROMPT,
                    },
                    {"role": "user", "content": raw_text},
                ],
                temperature=ASR_LLM_NORMALIZER_TEMPERATURE,
                max_tokens=ASR_LLM_NORMALIZER_MAX_TOKENS,
            )
            choice = resp.choices[0]
            if getattr(choice, "finish_reason", None) == "length":
                logger.warning("[BHASHINI ASR] LLM Hinglish normalization truncated (finish_reason=length); using offline fallback")
            else:
                cleaned = (choice.message.content or "").strip().strip('"').strip("'")
                if cleaned and not any("\u0900" <= c <= "\u097f" for c in cleaned):
                    return cleaned
    except Exception as e:
        logger.warning(f"[BHASHINI ASR] LLM Hinglish normalization failed (using offline fallback): {e}")

    return _devanagari_to_hinglish(raw_text)


def transcribe_bhashini_asr(
    wav_bytes: bytes,
    language: Optional[str] = None,
    sampling_rate: Optional[int] = None,
) -> dict:
    """Transcribes 16kHz PCM WAV audio using a single multilingual Bhashini ASR model.

    Requests Hinglish/Romanized output via Bhashini postProcessors ('transliteration')
    and converts any remaining Devanagari spans into Hinglish so existing detect_language(),
    normalizer, RAG, and TTS logic work identically to previous multilingual speech input.
    """
    if not wav_bytes or len(wav_bytes) < ASR_MIN_WAV_BYTES:
        return {"text": "", "lang": "en", "service_id": ""}

    cfg = _get_bhashini_asr_config()
    rate = int(sampling_rate or cfg.get("sampling_rate", DEFAULT_BHASHINI_ASR_CONFIG["sampling_rate"]))
    timeout = int(cfg.get("timeout_sec", DEFAULT_BHASHINI_ASR_CONFIG["timeout_sec"]))
    service_id = str(cfg.get("service_id") or ASR_SERVICE_ID_MULTILINGUAL)
    src_lang = str(language or cfg.get("source_language") or DEFAULT_BHASHINI_ASR_CONFIG["source_language"]).strip().lower()
    post_procs = cfg.get("post_processors") or DEFAULT_BHASHINI_ASR_CONFIG["post_processors"]
    hinglish_output = bool(cfg.get("hinglish_output", DEFAULT_BHASHINI_ASR_CONFIG["hinglish_output"]))

    audio_b64 = base64.b64encode(wav_bytes).decode("utf-8")
    payload = {
        "pipelineTasks": [
            {
                "taskType": "asr",
                "config": {
                    "language": {"sourceLanguage": src_lang},
                    "serviceId": service_id,
                    "audioFormat": "wav",
                    "samplingRate": rate,
                    "preProcessors": ["vad"],
                    "postProcessors": list(post_procs),
                },
            }
        ],
        "inputData": {"audio": [{"audioContent": audio_b64}]},
    }

    raw_text = ""
    asr_error = None
    try:
        resp = requests.post(BHASHINI_URL, headers=BHASHINI_HEADERS, json=payload, timeout=timeout)
        if resp.status_code == 200:
            try:
                data = resp.json()
                raw = (
                    data.get("pipelineResponse", [{}])[0]
                    .get("output", [{}])[0]
                    .get("source", "")
                )
                raw_text = str(raw or "").strip()
            except Exception as parse_err:
                asr_error = "BHASHINI_INVALID_RESPONSE"
                logger.error(f"[BHASHINI ASR] serviceId={service_id} invalid JSON response: {parse_err}")
        else:
            asr_error = f"BHASHINI_HTTP_{resp.status_code}"
            logger.error(f"[BHASHINI ASR] serviceId={service_id} HTTP {resp.status_code}: {resp.text[:300]}")
    except requests.exceptions.Timeout:
        asr_error = "BHASHINI_TIMEOUT"
        logger.error(f"[BHASHINI ASR] serviceId={service_id} request timed out after {timeout}s")
    except Exception as e:
        asr_error = "BHASHINI_REQUEST_FAILED"
        logger.error(f"[BHASHINI ASR] serviceId={service_id} request failed: {e}")

    text = _normalize_asr_to_hinglish(raw_text) if (hinglish_output and not asr_error) else raw_text
    detected_lang = detect_language(text).get("lang", "en") if text else "en"
    logger.info(
        f"[BHASHINI ASR] serviceId={service_id} src={src_lang} raw_len={len(raw_text)} norm_len={len(text)} detected_lang={detected_lang} err={asr_error}"
    )
    if bool(cfg.get("debug_log_transcript", False)) and not asr_error:
        logger.debug(f"[BHASHINI ASR DEBUG] raw='{raw_text}' -> hinglish='{text}'")
    result = {
        "text": text,
        "lang": detected_lang,
        "service_id": service_id,
    }
    if asr_error:
        result["error"] = asr_error
    return result


def transcribe_preroll_audio(wav_bytes: bytes) -> str:
    """Transcribes a short (~1s) 16kHz WAV pre-roll buffer captured during barge-in onset."""
    if not wav_bytes or len(wav_bytes) < PREROLL_MIN_WAV_BYTES:
        return ""
    cfg = _get_bhashini_asr_config()
    if cfg.get("enabled"):
        res = transcribe_bhashini_asr(wav_bytes)
        if res.get("text"):
            return res["text"]
    api_key = os.environ.get("GROQ_API_KEY", "").strip()
    if not api_key:
        return ""
    try:
        from groq import Groq
        client = Groq(api_key=api_key, timeout=PREROLL_WHISPER_TIMEOUT_SEC)
        resp = client.audio.transcriptions.create(
            file=("preroll.wav", wav_bytes, "audio/wav"),
            model=PREROLL_WHISPER_MODEL,
            response_format="text",
        )
        text = resp.strip() if isinstance(resp, str) else str(getattr(resp, "text", "") or "").strip()
        logger.info(f"[PREROLL ASR] Transcribed {len(wav_bytes)} bytes -> text_len={len(text)}")
        return text
    except Exception as e:
        logger.warning(f"[PREROLL ASR] Pre-roll transcription failed (non-fatal): {e}")
        return ""
