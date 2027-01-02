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
        moveCloserHint: "Move closer to mic",
        micPermissionError: "Microphone access was denied or is unavailable. Please check your browser microphone permissions.",
        micPermissionHttpsError: "Microphone access was denied or is unavailable. Please check your browser microphone permissions or ensure the connection is HTTPS.",
        micStartError: "Sorry, microphone could not start. Please ensure microphone permissions are granted.",
        speechUnsupportedError: "Speech recognition is not supported in this browser. Please use Google Chrome, Edge, or a WebSpeech-compatible browser.",
        asrUnavailableFallback: "Voice transcription service is unavailable; switching to browser speech recognition.",
        asrFailedError: "Could not transcribe your voice right now. Please try speaking again or type your message.",
        partialVoiceNotice: "Some parts of the voice response could not be played. Please read the text above.",
        ttsFailedNotice: "Could not convert the response to voice. Please read the text above."
    },
    hi: {
        listening: "सुन रहा हूँ...",
        transcribing: "आवाज़ को टेक्स्ट में बदला जा रहा है...",
        moveCloserHint: "माइक के थोड़ा पास बोलें",
        micPermissionError: "माइक्रोफ़ोन की अनुमति नहीं मिली या यह उपलब्ध नहीं है। कृपया ब्राउज़र की माइक्रोफ़ोन सेटिंग्स जांचें।",
        micPermissionHttpsError: "माइक्रोफ़ोन की अनुमति नहीं मिली या यह उपलब्ध नहीं है। कृपया ब्राउज़र की माइक्रोफ़ोन सेटिंग्स या HTTPS कनेक्शन जांचें।",
        micStartError: "क्षमा करें, माइक्रोफ़ोन शुरू नहीं हो सका। कृपया माइक्रोफ़ोन अनुमति जांचें।",
        speechUnsupportedError: "इस ब्राउज़र में स्पीच रिकॉग्निशन समर्थित नहीं है। कृपया Chrome या Edge का उपयोग करें।",
        asrUnavailableFallback: "वॉइस ट्रांसक्रिप्शन सेवा उपलब्ध नहीं है; ब्राउज़र स्पीच रिकॉग्निशन पर स्विच किया जा रहा है।",
        asrFailedError: "अभी आपकी आवाज़ को समझा नहीं जा सका। कृपया फिर से बोलें या नीचे टाइप करें।",
        partialVoiceNotice: "आवाज़ का कुछ हिस्सा चलाया नहीं जा सका। कृपया ऊपर दिया गया टेक्स्ट पढ़ें।",
        ttsFailedNotice: "इस उत्तर को आवाज़ में बदला नहीं जा सका। कृपया ऊपर दिया गया टेक्स्ट पढ़ें।"
    }
};

// App deployment path prefixes & API endpoints
const APP_PATH_PREFIXES = {
    v2:     "/upyog-voice-bot",
    legacy: "/upyog-voice"
};

const API_ENDPOINTS = {
    chat:              "/chat",
    tts:               "/tts",
    asr:               "/asr",
    stop:              "/stop",
    transcribePreroll: "/transcribe_preroll",
    voiceConfig:       "/voice/config",
    sendOtp:           "/api/send-otp",
    verifyOtp:         "/api/verify-otp"
};

const ASSET_PATHS = {
    vadBaseRelative: "assets/vad/",
    vadBaseSuffix:   "/assets/vad/",
    ortWasmScript:   "ort.wasm.min.js",
    sileroModel:     "silero_vad.onnx"
};

const STORAGE_KEYS = {
    speechLang:       "upyog_speech_lang",
    redisPhone:       "upyog_redis_phone",
    authToken:        "upyog_auth_token",
    userInfo:         "upyog_user_info",
    activeSession:    "upyog_active_session",
    baseUrl:          "upyog_base_url",
    parentOrigin:     "upyog_parent_origin",
    bargeInV2Enabled: "upyog_barge_in_v2_enabled",
    debugFlag:        "upyog_debug"
};

const ENV_BASE_URLS = {
    niuatt:        "https://niuatt.niua.in",
    sandbox:       "https://upyog-sandbox.niua.org",
    production:    "https://upyog.niua.org",
    local:         "http://localhost:8080",
    botLocalHosts: ["localhost:8090", "127.0.0.1:8090"]
};

const UI_TEXT = {
    chatInputPlaceholder:   "Ask anything about UPYOG services...",
    convertingToVoiceLabel: "Converting to voice...",
    avatarConvertingLabel:  "Converting to voice…",
    handsFreeOnLabel:       "Hands-Free: ON",
    handsFreeOffLabel:      "Hands-Free: OFF",
    sessionBtnTitles: {
        start:       "Start Session",
        interrupt:   "Interrupt & Ask",
        resume:      "Resume Speaking",
        end:         "End Session"
    },
    sendBtnTitles: {
        send:       "Send message",
        stopTurn:   "Stop Voice & End Session",
        hardCancel: "Hard Cancel & End Turn"
    },
    loginErrors: {
        invalidPhone:     "Invalid phone number. Must be 10 digits.",
        sendOtpFailed:    "Failed to send OTP. Please verify your 10-digit mobile number and try again.",
        sendOtpException: "Error sending OTP. Please try again.",
        invalidOtpLen:    "OTP must be 6 digits.",
        invalidOtp:       "Invalid OTP. Please check the 6-digit code and try again.",
        verifyException:  "Error verifying OTP. Please try again."
    },
    chatErrors: {
        rateLimit:    "The AI assistant has temporarily reached its token limit. Please wait a moment and try again with a shorter message.",
        sessionExpired: "Your login session has expired. Please log in again using the Login button to continue.",
        generic:      "I am currently unable to process your request. Please try again in a few moments."
    }
};

const UI_TIMINGS = {
    loginFocusDelayMs:     100,
    textInputFocusDelayMs: 500,
    phoneDigits:           10,
    otpDigits:             6,
    sessionRandSliceStart: 2,
    sessionRandSliceEnd:   9,
    maxInlineErrLen:       70,
    sensitivitySlider:     { min: "0.3", max: "0.9", step: "0.05" }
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
    niuattOrigin:     ENV_BASE_URLS.niuatt, // legacy trusted postMessage origin
    trustedOrigins: [
        ENV_BASE_URLS.niuatt,
        ENV_BASE_URLS.sandbox,
        ENV_BASE_URLS.production,
        "http://localhost:8090",
        "http://localhost:5000",
        "http://localhost:3000",
        ENV_BASE_URLS.local,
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
            const saved = typeof localStorage !== "undefined" ? localStorage.getItem(STORAGE_KEYS.bargeInV2Enabled) : null;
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

// Backend-driven voice capture & VAD configuration (seeded from window.VOICE_CONFIG or GET /voice/config)
const DEFAULT_VOICE_CONFIG = {
    audio: {
        sampleRate: 16000,
        channels:   1,
        frameSize:  512
    },
    vad: {
        silenceTimeoutMs:   1400,
        maxUtteranceMs:     12000,
        minSpeechMs:        250,
        speechRmsThreshold: 0.015,
        maxPreFrames:       12,
        initialNoiseFloor:  0.006
    }
};

const VOICE_CONFIG = {
    audio: Object.assign({}, DEFAULT_VOICE_CONFIG.audio),
    vad:   Object.assign({}, DEFAULT_VOICE_CONFIG.vad)
};

// Bhashini Single Multilingual ASR (STT) configuration (controlled by config.yml -> window.BHASHINI_ASR_ENABLED & VOICE_CONFIG)
const BHASHINI_ASR = {
    enabled:            (typeof window !== "undefined" && typeof window.BHASHINI_ASR_ENABLED === "boolean") ? window.BHASHINI_ASR_ENABLED : false,
    sampleRate:         VOICE_CONFIG.audio.sampleRate,
    channels:           VOICE_CONFIG.audio.channels,
    frameSize:          VOICE_CONFIG.audio.frameSize,
    silenceTimeoutMs:   VOICE_CONFIG.vad.silenceTimeoutMs,
    maxUtteranceMs:     VOICE_CONFIG.vad.maxUtteranceMs,
    minSpeechMs:        VOICE_CONFIG.vad.minSpeechMs,
    speechRmsThreshold: VOICE_CONFIG.vad.speechRmsThreshold,
    maxPreFrames:       VOICE_CONFIG.vad.maxPreFrames,
    initialNoiseFloor:  VOICE_CONFIG.vad.initialNoiseFloor
};

/**
 * Merges a backend /voice/config payload into VOICE_CONFIG and BHASHINI_ASR.
 *
 * @param {Object|null} cfg - Voice configuration object ({ audio, vad }).
 * @returns {Object} Updated VOICE_CONFIG.
 */
function applyVoiceConfig(cfg) {
    if (!cfg || typeof cfg !== "object") return VOICE_CONFIG;
    if (cfg.audio && typeof cfg.audio === "object") {
        Object.assign(VOICE_CONFIG.audio, cfg.audio);
    }
    if (cfg.vad && typeof cfg.vad === "object") {
        Object.assign(VOICE_CONFIG.vad, cfg.vad);
    }
    BHASHINI_ASR.sampleRate = VOICE_CONFIG.audio.sampleRate;
    BHASHINI_ASR.channels = VOICE_CONFIG.audio.channels;
    BHASHINI_ASR.frameSize = VOICE_CONFIG.audio.frameSize;
    BHASHINI_ASR.silenceTimeoutMs = VOICE_CONFIG.vad.silenceTimeoutMs;
    BHASHINI_ASR.maxUtteranceMs = VOICE_CONFIG.vad.maxUtteranceMs;
    BHASHINI_ASR.minSpeechMs = VOICE_CONFIG.vad.minSpeechMs;
    BHASHINI_ASR.speechRmsThreshold = VOICE_CONFIG.vad.speechRmsThreshold;
    BHASHINI_ASR.maxPreFrames = VOICE_CONFIG.vad.maxPreFrames;
    BHASHINI_ASR.initialNoiseFloor = VOICE_CONFIG.vad.initialNoiseFloor;
    return VOICE_CONFIG;
}

if (typeof window !== "undefined" && window.VOICE_CONFIG) {
    applyVoiceConfig(window.VOICE_CONFIG);
}

/**
 * Fetches backend audio & VAD settings from GET /voice/config and updates VOICE_CONFIG.
 *
 * @param {string} [apiBase=""] - Base URL prefix for the voice bot API.
 * @returns {Promise<Object>} Resolved VOICE_CONFIG.
 */
async function loadVoiceConfig(apiBase = "") {
    if (typeof fetch !== "function") return VOICE_CONFIG;
    try {
        const resp = await fetch(`${apiBase}${API_ENDPOINTS.voiceConfig}`, { cache: "no-store" });
        if (resp && resp.ok) {
            const data = await resp.json();
            applyVoiceConfig(data);
        }
    } catch (_) {
        // Keep injected/default VOICE_CONFIG when offline or during isolated tests
    }
    return VOICE_CONFIG;
}

const AUDIO_CONSTANTS = {
    defaultSessionId:           "default",
    defaultLang:                "en",
    hindiLang:                  "hi",
    speechLangTags:             { en: "en-IN", hi: "hi-IN" },
    vadProcessorName:           "upyog-vad-processor",
    workletBlobMimeType:        "application/javascript",
    wavMimeType:                "audio/wav",
    mp3MimeType:                "audio/mp3",
    wavHeaderPrefix:            "UklGR",
    wavHeaderBytes:             44,
    wavFmtChunkSize:            16,
    wavPcmFormat:               1,
    pcmBitsPerSample:           16,
    pcmBytesPerSample:          2,
    int16MinScale:              0x8000,
    int16MaxScale:              0x7FFF,
    micConstraints: {
        echoCancellation: true,
        noiseSuppression: true,
        autoGainControl:  false
    },
    legacyInactivityTimeoutMs:  5000,
    prerollAwaitTimeoutMs:      400,
    recognitionRestartDelayMs:  100,
    recognitionRecreateDelayMs: 250,
    recognitionErrorRetryMs:    500,
    onTurnCompleteRetryMs:      300,
    interruptDebounceMs:        300,
    interruptRestartDelayMs:    150
};

const ASR_CONSTANTS = {
    noiseFloorMultiplier:  2.5,
    noiseFloorDecay:       0.96,
    noiseFloorAlpha:       0.04,
    shortSpeechMinFrames:  3,
    shortSpeechMinMs:      90,
    minUtteranceSec:       0.1,
    minUtteranceSamples:   Math.round(DEFAULT_VOICE_CONFIG.audio.sampleRate * 0.1)
};

const BARGE_IN_CONSTANTS = {
    preloadAheadCount:         2,
    defaultNoiseFloor:         0.002,
    defaultDynamicThreshold:   0.012,
    prerollDurationMs:         1500,
    minPrerollSamples:         1600,
    prerollTimeoutMs:          1500,
    maxPrerollOverlapWords:    5,
    sileroContextSize:         64,
    sileroStateShape:          [2, 1, 128],
    sileroWasmThreads:         1,
    minDynamicThreshold:       0.008,
    noiseFloorMultiplier:      3,
    noiseFloorOffset:          0.01,
    calibrationTickMs:         50,
    scriptProcessorBufferSize: 1024,
    ambientDriftMultiplier:    1.5,
    ambientDriftWindowMs:      2000,
    debugLogThrottleMs:        200,
    lowRmsThreshold:           0.0015,
    lowRmsHintDelayMs:         5000,
    sentenceOnsetGuardMs:      80,
    interSyllableDipMs:        90,
    confirmMinConfidence:      0.4,
    confirmMinWords:           2,
    falsePauseWindowMs:        60000,
    fallbackSpeechProb:        0.75,
    legacyVoiceFramesThreshold: 4,
    workletRatioEpsilon:       0.01
};

const VAD_FALLBACK_CONSTANTS = {
    fftSize:              256,
    speechBandLowHz:      300,
    speechBandHighHz:     3400,
    fluxSmoothingPrev:    0.7,
    fluxSmoothingCurr:    0.3,
    defaultNoiseFloor:    0.005,
    minSafeFloor:         0.002,
    energyRatioFloor:     1.8,
    energyRatioSpan:      4.0,
    zcrMin:               0.015,
    zcrMax:               0.28,
    zcrUpperSpan:         0.25,
    bandRatioFloor:       0.25,
    bandRatioSpan:        0.45,
    fluxNormMax:          1.5,
    minEnergyGate:        0.05,
    weightEnergy:         0.45,
    weightBand:           0.25,
    weightZcr:            0.15,
    weightFlux:           0.15,
    steadyNoiseFluxGate:  0.12,
    steadyNoiseBandGate:  0.4,
    steadyNoisePenalty:   0.45
};

const AVATAR_CONFIG = {
    b64SliceSize:          8192,
    crossfadeMs:           350,
    micClickCheckDelayMs:  50,
    micWatchdogIntervalMs: 500,
    patchRetryDelayMs:     200,
    videoMimeType:         "video/mp4"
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

if (typeof module !== "undefined" && module.exports) {
    module.exports = {
        BG_LAYERS,
        LANG_OPTIONS,
        LANG_PREFERENCES,
        States,
        STATE_LABELS,
        FIELD_PLACEHOLDERS,
        HINT_MESSAGES,
        AUDIO_UI_MESSAGES,
        APP_PATH_PREFIXES,
        API_ENDPOINTS,
        ASSET_PATHS,
        STORAGE_KEYS,
        ENV_BASE_URLS,
        UI_TEXT,
        UI_TIMINGS,
        CONFIG,
        BARGE_IN_V2,
        DEFAULT_VOICE_CONFIG,
        VOICE_CONFIG,
        BHASHINI_ASR,
        applyVoiceConfig,
        loadVoiceConfig,
        AUDIO_CONSTANTS,
        ASR_CONSTANTS,
        BARGE_IN_CONSTANTS,
        VAD_FALLBACK_CONSTANTS,
        AVATAR_CONFIG,
        AVATAR_VIDEOS,
        STATE_TO_EMOTION,
        EMOTION_LABELS
    };
}
