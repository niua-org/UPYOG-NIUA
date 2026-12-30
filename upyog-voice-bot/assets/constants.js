// CSS class names for the animated background layers injected into #bg-layers
const BG_LAYERS = [
    "ambient-layer",
    "organic-shape-1",
    "organic-shape-2",
    "organic-shape-3",
    "organic-shape-4",
    "grain-overlay"
];

// NOTE: The English / हिन्दी selector below is a temporary manual switch for webkitSpeechRecognition.
// The selected browser speech language is NOT yet sent to the backend (/chat detects language from text).
// TODO(stt): Remove/replace this manual language switch once multilingual STT is implemented.
const LANG_OPTIONS = [
    { value: "en", label: "English", speechLang: "en-IN", active: true },
    { value: "hi", label: "हिन्दी",   speechLang: "hi-IN" }
];

// Options for the language dropdown inside the settings panel
const LANG_PREFERENCES = [
    { value: "en", label: "English (en-IN)" },
    { value: "hi", label: "Hindi / हिन्दी (hi-IN)" }
];

// Voice session states — drives the status pill and button appearance
const States = {
    IDLE:             "IDLE",
    LISTENING:        "LISTENING",
    PROCESSING:       "PROCESSING",
    GENERATING_VOICE: "GENERATING_VOICE",
    SPEAKING:         "SPEAKING",
    PAUSED_CHECK:     "PAUSED_CHECK"
};

// Human-readable labels shown in the status pill for each state
const STATE_LABELS = {
    IDLE:             "Ready",
    LISTENING:        "Listening...",
    PROCESSING:       "Thinking...",
    GENERATING_VOICE: "Converting to voice...",
    SPEAKING:         "Speaking...",
    PAUSED_CHECK:     "Listening..."
};

// Placeholder text for the text input during grievance data collection
const FIELD_PLACEHOLDERS = {
    mobile:  "Enter mobile number...",
    otp:     "Enter OTP...",
    default: "Type your answer..."
};

// Short hint messages shown below bot choice/number prompts
const HINT_MESSAGES = {
    speakChoice: "You can also speak your choice",
    speakDigits: "Speak digits clearly, or type below"
};

// Localized audio/ASR status and error messages (keyed by "en" / "hi")
const AUDIO_UI_MESSAGES = {
    en: {
        listening: "Listening...",
        transcribing: "Transcribing...",
        micPermissionError: "Microphone access was denied or is unavailable. Please check your browser microphone permissions.",
        asrUnavailableFallback: "Voice transcription service is unavailable; switching to browser speech recognition.",
        asrFailedError: "Could not transcribe your voice right now. Please try speaking again or type your message.",
        partialVoiceNotice: "Some parts of the voice response could not be played. Please read the text above.",
        ttsFailedNotice: "Could not convert the response to voice. Please read the text above."
    },
    hi: {
        listening: "सुन रहा हूँ...",
        transcribing: "आवाज़ को टेक्स्ट में बदला जा रहा है...",
        micPermissionError: "माइक्रोफ़ोन की अनुमति नहीं मिली या यह उपलब्ध नहीं है। कृपया ब्राउज़र की माइक्रोफ़ोन सेटिंग्स जांचें।",
        asrUnavailableFallback: "वॉइस ट्रांसक्रिप्शन सेवा उपलब्ध नहीं है; ब्राउज़र स्पीच रिकॉग्निशन पर स्विच किया जा रहा है।",
        asrFailedError: "अभी आपकी आवाज़ को समझा नहीं जा सका। कृपया फिर से बोलें या नीचे टाइप करें।",
        partialVoiceNotice: "आवाज़ का कुछ हिस्सा चलाया नहीं जा सका। कृपया ऊपर दिया गया टेक्स्ट पढ़ें।",
        ttsFailedNotice: "इस उत्तर को आवाज़ में बदला नहीं जा सका। कृपया ऊपर दिया गया टेक्स्ट पढ़ें।"
    }
};

// Tunable behaviour values — change here to affect the whole app
const CONFIG = {
    minWordsToSend:   1,       // ignore speech shorter than this many words
    silenceWaitMs:    2500,    // ms of silence before auto-sending speech
    forceSendMs:      8000,    // ms cap — send even if silence timer hasn't fired
    autoEndOnSilenceMs: 0,     // 0 = keep mic listening continuously until user toggles off
    maxHistoryMemory: 20,      // max conversation turns kept in browser memory
    historyToBackend: 8,       // how many recent turns are sent with each request
    bargeInThreshold: 0.03,    // @deprecated legacy RMS threshold (kept for legacy fallback only)
    niuattOrigin:     "https://niuatt.niua.in", // legacy trusted postMessage origin
    trustedOrigins: [
        "https://niuatt.niua.in",
        "https://upyog-sandbox.niua.org",
        "https://upyog.niua.org",
        "http://localhost:8090",
        "http://localhost:5000",
        "http://localhost:3000",
        "http://localhost:8080",
        "http://127.0.0.1:8090",
        "http://127.0.0.1:5000",
        "http://127.0.0.1:3000",
        "http://127.0.0.1:8080"
    ]
};

// Two-stage reversible barge-in v2 configuration (controlled by config.yml -> window.BARGE_IN_V2_ENABLED, or top-bar toggle in localStorage)
const BARGE_IN_V2 = {
    enabled:                 (() => {
        try {
            const saved = typeof localStorage !== "undefined" ? localStorage.getItem("upyog_barge_in_v2_enabled") : null;
            if (saved === "true") return true;
            if (saved === "false") return false;
        } catch (_) {}
        return (typeof window !== "undefined" && typeof window.BARGE_IN_V2_ENABLED === "boolean") ? window.BARGE_IN_V2_ENABLED : false;
    })(),
    calibrationMs:           1000,  // Measures room noise floor at start
    graceMs:                 400,   // Ignores VAD right after TTS starts (prevents onset echo/click)
    softPauseMs:             250,   // Continuous speech needed to trigger Stage 1 (Soft Pause)
    hardConfirmMs:           500,   // Continuous VAD duration that confirms Hard Cancel
    confirmWindowMs:         900,   // Max time Web Speech API listens during Stage 2
    vadThreshold:            0.6,   // VAD threshold for Stage 2 (0.0-1.0, higher = more sensitive)
    minSpeechMs:             300,   // Minimum speech duration threshold
    maxFalsePausesPerMinute: 4,     // Auto-disables barge-in for the session if 4 false pauses happen in 60s
    resumeTimeoutMs:         500    // Timeout before resuming on false pause
};

// Bhashini Single Multilingual ASR (STT) configuration (controlled by config.yml -> window.BHASHINI_ASR_ENABLED)
const BHASHINI_ASR = {
    enabled:            (typeof window !== "undefined" && typeof window.BHASHINI_ASR_ENABLED === "boolean") ? window.BHASHINI_ASR_ENABLED : false,
    sampleRate:         16000,
    silenceTimeoutMs:   1800,     // Pause duration after speech before sending audio to Bhashini ASR
    maxUtteranceMs:     15000,    // Hard cap per utterance
    minSpeechMs:        250,      // Ignore tiny clicks/coughs under 250ms
    speechRmsThreshold: 0.015     // Baseline RMS threshold (adapted above room noise)
};

// Avatar video paths, state-to-emotion mapping, and avatar labels
const AVATAR_VIDEOS = {
    idle:      "assets/avatar/idle.mp4",
    listening: "assets/avatar/listening.mp4",
    thinking:  "assets/avatar/thinking.mp4",
    talking:   "assets/avatar/talking.mp4"
};

const STATE_TO_EMOTION = {
    IDLE:             "idle",
    LISTENING:        "listening",
    PROCESSING:       "thinking",
    GENERATING_VOICE: "thinking",
    SPEAKING:         "talking",
    PAUSED_CHECK:     "listening"
};

const EMOTION_LABELS = {
    idle:      "Ready",
    listening: "Listening…",
    thinking:  "Thinking…",
    talking:   "Speaking…"
};
