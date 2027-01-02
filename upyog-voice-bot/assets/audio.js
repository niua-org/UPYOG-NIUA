// assets/audio.js — Audio Recording, Speech Recognition, Barge-in v2, and Voice Playback

const _audDeps = (typeof VOICE_CONFIG === 'undefined' && typeof require === 'function')
  ? require('./constants.js')
  : null;
const _audCfg = () => (typeof CONFIG !== 'undefined') ? CONFIG : _audDeps.CONFIG;
const _audConst = () => (typeof AUDIO_CONSTANTS !== 'undefined') ? AUDIO_CONSTANTS : _audDeps.AUDIO_CONSTANTS;
const _audBargeConst = () => (typeof BARGE_IN_CONSTANTS !== 'undefined') ? BARGE_IN_CONSTANTS : _audDeps.BARGE_IN_CONSTANTS;
const _audVoiceCfg = () => (typeof VOICE_CONFIG !== 'undefined') ? VOICE_CONFIG : _audDeps.VOICE_CONFIG;
const _audBhashini = () => (typeof BHASHINI_ASR !== 'undefined') ? BHASHINI_ASR : _audDeps.BHASHINI_ASR;
const _audUiText = () => (typeof UI_TEXT !== 'undefined') ? UI_TEXT : _audDeps.UI_TEXT;
const _audMsgs = () => (typeof AUDIO_UI_MESSAGES !== 'undefined') ? AUDIO_UI_MESSAGES : _audDeps.AUDIO_UI_MESSAGES;

let recognition = null;
let recognitionGen = 0;
let recognitionStartTimer = null;
let bhashiniAsrRecorder = null;
let lastInterruptAt = 0;

let currentAudio = null;
let currentTranscript = '';
let finalTranscript = '';
let silenceTimer = null;
let forceTimer = null;

const audioPool = [];
let analyser = null;
let micStream = null;
// @deprecated legacy threshold kept for fallback compatibility only
let bargeInThreshold = _audCfg().bargeInThreshold;
let voiceFrames = 0;


/**
 * Clears any pending recognition restart timeout so stale timers cannot fire.
 *
 * @returns {void}
 */
function clearRecognitionStartTimer() {
  if (recognitionStartTimer) {
    clearTimeout(recognitionStartTimer);
    recognitionStartTimer = null;
  }
}


/**
 * Lazily instantiates the shared BargeInController and wires Stage 1 (soft pause),
 * Stage 2 (hard cancel / resume), and auto-disable callbacks to UI state.
 */
function ensureBargeInController() {
  if (!bargeInController) {
    bargeInController = new BargeInController({
      audioQueue: activeAudioQueue,
      onSoftPause: () => {
        if (typeof setState === 'function' && typeof States !== 'undefined') {
          setState(States.PAUSED_CHECK);
        }
        showListeningCheckIndicator(true);
      },
      onHardCancel: () => {
        playbackStopRequested = true;
        showListeningCheckIndicator(false);
        hideInterruptBtn();
        if (typeof currentFetch !== 'undefined' && currentFetch) {
          currentFetch.abort();
          currentFetch = null;
        }
        sendStopToBackend();
        clearTimeout(silenceTimer);
        clearTimeout(forceTimer);
        silenceTimer = null;
        forceTimer = null;

        const carriedFinal = confirmCapturedFinal;
        const carriedInterim = confirmCapturedInterim;
        confirmCapturedFinal = '';
        confirmCapturedInterim = '';

        // Capture pre-roll from ring buffer so the first words aren't lost.
        // In Bhashini ASR mode, pass the raw PCM pre-roll directly into BhashiniAsrRecorder
        // so the barge-in onset + remaining speech form one continuous utterance (no gap/cutoff).
        const prerollSamples = bargeInController ? bargeInController.getRecentAudio(_audBargeConst().prerollDurationMs) : null;
        if (prerollSamples && !isBhashiniAsrEnabled()) {
          startPrerollTranscription(prerollSamples);
        }

        finalTranscript = carriedFinal;
        currentTranscript = '';

        if (typeof sessionActive !== 'undefined' && sessionActive) {
          const gen = ++recognitionGen;
          clearRecognitionStartTimer();
          if (typeof setState === 'function' && typeof States !== 'undefined') {
            setState(States.LISTENING);
          }

          const combinedSeed = (carriedFinal + carriedInterim).trim();
          if (combinedSeed) {
            const interimText = document.getElementById('speech-preview-text');
            const interimDisplay = document.getElementById('speech-preview');
            if (interimText) interimText.innerText = combinedSeed;
            if (interimDisplay) interimDisplay.classList.add('show');
            silenceTimer = setTimeout(() => { attemptSend(combinedSeed); }, CONFIG.silenceWaitMs);
            forceTimer = setTimeout(() => { if (combinedSeed) attemptSend(combinedSeed); }, CONFIG.forceSendMs);
          } else {
            clearInterimDisplay();
          }

          // Seamlessly promote the already-running confirm recognition, or start Bhashini/WebSpeech ASR
          if (!isBhashiniAsrEnabled() && recognition) {
            _attachRecognitionListeners(recognition, gen);
          } else {
            recognitionStartTimer = setTimeout(() => {
              if (gen !== recognitionGen || !sessionActive) return;
              createAndStartRecognition({ seedAudio: prerollSamples });
            }, _audConst().recognitionRestartDelayMs);
          }
        } else {
          clearInterimDisplay();
          destroyRecognition();
          if (typeof setState === 'function' && typeof States !== 'undefined') {
            setState(States.IDLE);
          }
        }
      },
      onResume: () => {
        confirmCapturedFinal = '';
        confirmCapturedInterim = '';
        showListeningCheckIndicator(false);
        if (typeof setState === 'function' && typeof States !== 'undefined') {
          setState(States.SPEAKING);
        }
      },
      onAutoDisable: () => {
        showListeningCheckIndicator(false);
        showInterruptBtn();
      },
      onMoveCloserHint: () => {
        if (typeof showToast === 'function') {
          showToast(getLocalizedAudioMessage('moveCloserHint') || _audMsgs().en.moveCloserHint);
        }
      },
      startConfirmRecognition: () => {
        startConfirmStageRecognition();
      },
      stopConfirmRecognition: () => {
        confirmCapturedFinal = '';
        confirmCapturedInterim = '';
        destroyRecognition();
      }
    });
  }
  return bargeInController;
}

/**
 * Shows or hides the "Listening..." badge during Stage 2 PAUSED_CHECK confirmation.
 *
 * @param {boolean} show - True to display the indicator; false to hide it.
 * @returns {void}
 */
function showListeningCheckIndicator(show) {
  const el = document.getElementById('barge-listening-indicator');
  if (el) {
    el.style.display = show ? 'inline-flex' : 'none';
  }
}

/**
 * Opens Web Speech API during PAUSED_CHECK (up to 900ms) to confirm real user speech
 * and capture early words; uses recognitionGen to ignore stale callbacks after state changes.
 */
function startConfirmStageRecognition() {
  clearRecognitionStartTimer();
  destroyRecognition();
  confirmCapturedFinal = '';
  confirmCapturedInterim = '';
  // When Bhashini ASR is active, Stage 2 confirms via 500ms VAD duration + Bhashini pre-roll ASR
  if (isBhashiniAsrEnabled()) return;
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!SR) return;

  const confirmGen = ++recognitionGen;
  recognition = new SR();
  recognition.continuous = true;
  recognition.interimResults = true;
  recognition.maxAlternatives = 1;
  const ac = _audConst();
  const confirmLang = (typeof getSelectedSpeechLang === 'function') ? getSelectedSpeechLang() : ac.defaultLang;
  recognition.lang = (typeof getSpeechRecognitionLang === 'function')
    ? getSpeechRecognitionLang(confirmLang)
    : (ac.speechLangTags[confirmLang] || ac.speechLangTags[ac.defaultLang]);

  recognition.onresult = (event) => {
    if (confirmGen !== recognitionGen) return;
    if (!bargeInController || !bargeInController.isPausedCheck) return;
    let interim = '';
    let newFinal = '';
    let minConf = 1.0;
    for (let i = event.resultIndex; i < event.results.length; i++) {
      const alt = event.results[i][0];
      const text = alt.transcript || '';
      if (event.results[i].isFinal) newFinal += text + ' ';
      else interim += text;
      if (typeof alt.confidence === 'number' && alt.confidence > 0) {
        minConf = Math.min(minConf, alt.confidence);
      }
    }
    if (newFinal) confirmCapturedFinal += newFinal;
    confirmCapturedInterim = interim;
    const combined = (confirmCapturedFinal + confirmCapturedInterim).trim();
    if (combined) {
      const interimText = document.getElementById('speech-preview-text');
      const interimDisplay = document.getElementById('speech-preview');
      if (interimText) interimText.innerText = combined;
      if (interimDisplay) interimDisplay.classList.add('show');
    }
    bargeInController.onConfirmTranscript(combined, minConf);
  };
  recognition.onerror = () => { };
  recognition.onend = () => { };
  try { recognition.start(); } catch (e) { }
}

// ============== SESSION INACTIVITY TIMER ==============
let sessionInactivityTimer = null;

function startSessionInactivityTimer() {
  clearSessionInactivityTimer();
  const ac = _audConst();
  const cfg = _audCfg();
  const timeoutMs = isBargeInV2Enabled()
    ? (typeof cfg.autoEndOnSilenceMs === 'number' ? cfg.autoEndOnSilenceMs : 0)
    : ac.legacyInactivityTimeoutMs;
  if (timeoutMs > 0 && sessionActive && currentState === States.LISTENING) {
    sessionInactivityTimer = setTimeout(() => {
      if (sessionActive && currentState === States.LISTENING) {
        endSessionAuto();
      }
    }, timeoutMs);
  }
}

function clearSessionInactivityTimer() {
  if (sessionInactivityTimer) {
    clearTimeout(sessionInactivityTimer);
    sessionInactivityTimer = null;
  }
}

function endSessionAuto() {
  if (!sessionActive) return;
  sessionActive = false;
  clearTimeout(silenceTimer);
  clearTimeout(forceTimer);
  clearSessionInactivityTimer();
  clearRecognitionStartTimer();

  destroyRecognition();
  activeAudioQueue.clear();
  if (bargeInController) bargeInController.resetSession();

  if (currentAudio) {
    currentAudio.pause();
    currentAudio.src = '';
    currentAudio = null;
  }

  if (micStream) {
    micStream.getTracks().forEach(t => t.stop());
    micStream = null;
  }

  updateSessionBtnIcon(false);
  setState(States.IDLE);
}

// ============== SPEECH RECOGNITION ==============
/** Returns true when browser-mic -> Bhashini Multilingual ASR is enabled. */
function isBhashiniAsrEnabled() {
  return Boolean(_audBhashini().enabled);
}

/**
 * Returns the currently selected UI speech language code ("hi" or "en").
 *
 * @returns {string} Language code ("hi" or "en").
 */
function getSelectedSpeechLang() {
  const ac = _audConst();
  return (typeof currentLang !== 'undefined' && (currentLang === ac.hindiLang || currentLang === ac.defaultLang))
    ? currentLang
    : ac.defaultLang;
}

/**
 * Returns a localized audio/ASR status or error string from AUDIO_UI_MESSAGES.
 *
 * @param {string} key - Message key in AUDIO_UI_MESSAGES.
 * @param {string|null} [langOverride=null] - Optional language code ("hi" or "en").
 * @returns {string} Localized message string.
 */
function getLocalizedAudioMessage(key, langOverride = null) {
  const ac = _audConst();
  const selected = getSelectedSpeechLang();
  const detected = (typeof lastDetectedLang !== 'undefined' && lastDetectedLang === ac.hindiLang) ? ac.hindiLang : ac.defaultLang;
  const lang = langOverride || (selected === ac.hindiLang || (isBhashiniAsrEnabled() && detected === ac.hindiLang) ? ac.hindiLang : ac.defaultLang);
  const msgs = _audMsgs();
  if (msgs) {
    const table = msgs[lang] || msgs[ac.defaultLang];
    if (table && table[key]) return table[key];
    if (msgs[ac.defaultLang] && msgs[ac.defaultLang][key]) return msgs[ac.defaultLang][key];
  }
  return '';
}

/**
 * Increments recognitionGen, clears any pending restart timer, and aborts the
 * active Web Speech API or BhashiniAsrRecorder instance so stale callbacks cannot fire.
 *
 * @returns {void}
 */
function destroyRecognition() {
  recognitionGen++;
  clearRecognitionStartTimer();
  pendingPrerollText = '';
  pendingPrerollPromise = null;
  if (bhashiniAsrRecorder) {
    try { bhashiniAsrRecorder.stop(); } catch (e) { }
  }
  if (recognition) {
    recognition.onstart = null;
    recognition.onresult = null;
    recognition.onspeechend = null;
    recognition.onend = null;
    recognition.onerror = null;
    try { recognition.abort(); } catch (e) { }
    recognition = null;
  }
}

/**
 * Binds onstart, onresult, onspeechend, onend, and onerror handlers to a SpeechRecognition
 * instance, guarded by the recognitionGen token to prevent stale-timer races.
 *
 * @param {SpeechRecognition} rec - Active Web Speech API instance.
 * @param {number} myGen - Generation token captured when rec was created.
 * @returns {void}
 */
function _attachRecognitionListeners(rec, myGen) {
  if (!rec) return;
  rec.onstart = function onRecognitionStart() {
    if (myGen !== recognitionGen) return;
    setState(States.LISTENING);
  };
  rec.onresult = handleResult;
  rec.onspeechend = handleSpeechEnd;
  rec.onend = function onRecognitionEnd() {
    if (myGen !== recognitionGen) return;
    if (sessionActive && currentState === States.LISTENING) {
      clearRecognitionStartTimer();
      recognitionStartTimer = setTimeout(() => {
        if (myGen !== recognitionGen) return;
        if (sessionActive && currentState === States.LISTENING) {
          try {
            if (recognition) {
              recognition.start();
            } else {
              createRecognition(lastDetectedLang);
              if (recognition) recognition.start();
            }
          } catch (e) {
            console.warn('[UPYOG SPEECH] Recognition restart failed, recreating listener:', e);
            recognitionStartTimer = setTimeout(() => {
              if (myGen !== recognitionGen || !sessionActive || currentState !== States.LISTENING) return;
              createRecognition(lastDetectedLang);
              try {
                if (recognition) recognition.start();
              } catch (e2) {
                console.warn('[UPYOG SPEECH] Recognition recreate failed:', e2);
              }
            }, _audConst().recognitionRecreateDelayMs);
          }
        }
      }, _audConst().recognitionRestartDelayMs);
    } else if (!sessionActive && currentState === States.LISTENING) {
      setState(States.IDLE);
    }
  };
  rec.onerror = function onRecognitionError(e) {
    if (myGen !== recognitionGen) return;
    console.warn('[UPYOG SPEECH] Recognition error:', e.error);
    if (e.error === 'no-speech' || e.error === 'aborted') return;
    if (e.error === 'not-allowed' || e.error === 'service-not-allowed' || e.error === 'audio-capture') {
      sessionActive = false;
      updateSessionBtnIcon(false);
      setState(States.IDLE);
      if (typeof addBotMessage === 'function') {
        addBotMessage(getLocalizedAudioMessage('micPermissionHttpsError') || _audMsgs().en.micPermissionHttpsError, 'error', null, null, null);
      }
      return;
    }
    clearRecognitionStartTimer();
    recognitionStartTimer = setTimeout(() => {
      if (myGen !== recognitionGen) return;
      if (sessionActive && currentState === States.LISTENING) {
        createRecognition(lastDetectedLang);
        try { if (recognition) recognition.start(); } catch (err) { }
      }
    }, _audConst().recognitionErrorRetryMs);
  };
}

/**
 * Creates a fresh SpeechRecognition instance configured with getSpeechRecognitionLang().
 *
 * @param {string} [lang] - Optional language override ("hi" or "en").
 * @returns {SpeechRecognition|null} Configured SpeechRecognition instance or null if unsupported.
 */
function createRecognition(lang) {
  destroyRecognition();
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!SR) {
    console.warn('Speech recognition not supported in this browser');
    if (typeof addBotMessage === 'function') {
      addBotMessage(getLocalizedAudioMessage('speechUnsupportedError') || _audMsgs().en.speechUnsupportedError, 'error', null, null, null);
    }
    return null;
  }

  const ac = _audConst();
  const myGen = ++recognitionGen;
  recognition = new SR();
  recognition.continuous = true;
  recognition.interimResults = true;
  recognition.maxAlternatives = 1;
  const resolvedLang = lang || (typeof getSelectedSpeechLang === 'function' ? getSelectedSpeechLang() : ac.defaultLang);
  recognition.lang = (typeof getSpeechRecognitionLang === 'function')
    ? getSpeechRecognitionLang(resolvedLang)
    : (ac.speechLangTags[resolvedLang] || ac.speechLangTags[ac.defaultLang]);
  console.info('[UPYOG SPEECH] Initialized SpeechRecognition with lang=' + recognition.lang);
  _attachRecognitionListeners(recognition, myGen);
  return recognition;
}

/**
 * Starts Channel A (Web Speech API) in LISTENING state using the current
 * speech language (en-IN in Hands-Free mode, or selected English/Hindi otherwise).
 *
 * @returns {void}
 */
function createAndStartRecognition(options = {}) {
  const seedAudio = (options && options.seedAudio) ? options.seedAudio : null;
  const forceWebSpeech = Boolean(options && options.forceWebSpeech);

  const handleAsrFatalOrFallback = (err) => {
    const name = (err && err.name) ? String(err.name) : '';
    const code = (err && err.code) ? String(err.code) : '';
    const isMicHardwareOrPermErr = (
      name === 'NotAllowedError' ||
      name === 'NotFoundError' ||
      name === 'NotReadableError' ||
      name === 'OverconstrainedError' ||
      name === 'SecurityError' ||
      code === 'audio-capture'
    );

    clearInterimDisplay();
    if (bhashiniAsrRecorder) {
      try { bhashiniAsrRecorder.stop(); } catch (e) { }
    }

    if (isMicHardwareOrPermErr) {
      sessionActive = false;
      updateSessionBtnIcon(false);
      setState(States.IDLE);
      if (typeof addBotMessage === 'function') {
        addBotMessage(getLocalizedAudioMessage('micPermissionError') || _audMsgs().en.micPermissionError, 'error', null, null, null);
      }
      return;
    }

    const hasWebSpeech = (typeof window !== 'undefined') && Boolean(window.SpeechRecognition || window.webkitSpeechRecognition);
    const shouldFallbackToWebSpeech = hasWebSpeech && code !== 'RATE_LIMIT_EXCEEDED';
    if (shouldFallbackToWebSpeech && sessionActive) {
      console.warn('[BHASHINI ASR] Falling back to Web Speech recognizer:', code || name || (err && err.message));
      if (typeof showToast === 'function') {
        const toastMsg = getLocalizedAudioMessage('asrUnavailableFallback');
        if (toastMsg) showToast(toastMsg);
      }
      createAndStartRecognition({ forceWebSpeech: true });
      return;
    }

    sessionActive = false;
    updateSessionBtnIcon(false);
    setState(States.IDLE);
    const msgKey = (code === 'AUDIO_CAPTURE_UNSUPPORTED') ? 'micPermissionError' : 'asrFailedError';
    const fallbackText = getLocalizedAudioMessage(msgKey) || _audMsgs().en[msgKey];
    if (typeof addBotMessage === 'function') {
      addBotMessage(fallbackText, 'error', null, null, null);
    }
  };

  if (!forceWebSpeech && isBhashiniAsrEnabled() && typeof BhashiniAsrRecorder !== 'undefined') {
    if (bhashiniAsrRecorder) {
      try { bhashiniAsrRecorder.stop(); } catch (e) { }
    }
    setState(States.LISTENING);
    const myGen = ++recognitionGen;
    bhashiniAsrRecorder = new BhashiniAsrRecorder({
      onSpeechStart: () => {
        if (myGen !== recognitionGen) return;
        clearSessionInactivityTimer();
        const interimText = document.getElementById('speech-preview-text');
        const interimDisplay = document.getElementById('speech-preview');
        if (interimText) interimText.innerText = getLocalizedAudioMessage('listening') || _audMsgs().en.listening;
        if (interimDisplay) interimDisplay.classList.add('show');
      },
      onTranscribing: () => {
        if (myGen !== recognitionGen) return;
        const interimText = document.getElementById('speech-preview-text');
        const interimDisplay = document.getElementById('speech-preview');
        if (interimText) interimText.innerText = getLocalizedAudioMessage('transcribing') || _audMsgs().en.transcribing;
        if (interimDisplay) interimDisplay.classList.add('show');
      },
      onTranscript: (text) => {
        if (myGen !== recognitionGen) return;
        if (!text || !text.trim()) {
          clearInterimDisplay();
          return;
        }
        const interimText = document.getElementById('speech-preview-text');
        const interimDisplay = document.getElementById('speech-preview');
        if (interimText) interimText.innerText = text;
        if (interimDisplay) interimDisplay.classList.add('show');
        if (bhashiniAsrRecorder) {
          try { bhashiniAsrRecorder.stop(); } catch (e) { }
        }
        attemptSend(text);
      },
      onError: (err) => {
        if (myGen !== recognitionGen) return;
        handleAsrFatalOrFallback(err);
      }
    });
    Promise.resolve(bhashiniAsrRecorder.start(seedAudio)).catch((err) => {
      if (myGen !== recognitionGen) return;
      handleAsrFatalOrFallback(err);
    });
    return;
  }

  const lang = getSelectedSpeechLang();
  createRecognition(lang);
  if (recognition) {
    try {
      recognition.start();
    } catch (e) {
      console.error('[UPYOG MIC] Error starting recognition:', e);
      if (typeof addBotMessage === 'function') {
        addBotMessage(getLocalizedAudioMessage('micStartError') || _audMsgs().en.micStartError, null, null, null, null);
      }
      sessionActive = false;
      updateSessionBtnIcon(false);
      setState(States.IDLE);
    }
  } else {
    sessionActive = false;
    updateSessionBtnIcon(false);
    setState(States.IDLE);
  }
}

function handleResult(event) {
  clearTimeout(silenceTimer);
  clearTimeout(forceTimer);
  silenceTimer = null;
  forceTimer = null;
  let interim = '';
  let newFinal = '';
  for (let i = event.resultIndex; i < event.results.length; i++) {
    const transcript = event.results[i][0].transcript;
    if (event.results[i].isFinal) newFinal += transcript + ' ';
    else interim += transcript;
  }
  if (newFinal) finalTranscript += newFinal;
  const displayText = mergePrerollAndLiveTranscript(pendingPrerollText, finalTranscript + interim);
  if (displayText) {
    clearSessionInactivityTimer();
    const interimText = document.getElementById('speech-preview-text');
    const interimDisplay = document.getElementById('speech-preview');
    if (interimText) interimText.innerText = displayText;
    if (interimDisplay) interimDisplay.classList.add('show');
  }
  const textToSend = (finalTranscript + interim).trim();
  if (textToSend || pendingPrerollText) {
    const sendArg = textToSend || pendingPrerollText;
    silenceTimer = setTimeout(() => { attemptSend(sendArg); }, CONFIG.silenceWaitMs);
    forceTimer = setTimeout(() => { if (sendArg) attemptSend(sendArg); }, CONFIG.forceSendMs);
  }
}

function handleSpeechEnd() { }

/**
 * Finalizes the current speech utterance (merging any pre-roll ASR text), stops timers
 * and recognition, and dispatches the query to sendQuery().
 *
 * @param {string} text - Recognized transcript to send.
 * @returns {Promise<void>}
 */
async function attemptSend(text) {
  clearTimeout(silenceTimer);
  clearTimeout(forceTimer);
  silenceTimer = null;
  forceTimer = null;

  if (pendingPrerollPromise && !pendingPrerollText) {
    await Promise.race([
      pendingPrerollPromise,
      new Promise(r => setTimeout(r, _audConst().prerollAwaitTimeoutMs))
    ]);
  }
  const merged = mergePrerollAndLiveTranscript(pendingPrerollText, text);
  pendingPrerollText = '';
  pendingPrerollPromise = null;

  const words = merged.trim().split(/\s+/).filter(Boolean);
  if (words.length < CONFIG.minWordsToSend) return;
  try { if (recognition) recognition.stop(); } catch (e) { }
  finalTranscript = '';
  currentTranscript = '';
  sendQuery(merged.trim());
}

/**
 * Called when bot TTS playback finishes: stops Channel B mic monitoring and
 * returns to LISTENING (if sessionActive) or IDLE.
 *
 * @returns {void}
 */
function onTurnComplete() {
  turnCount++;
  finalTranscript = '';
  currentTranscript = '';
  pendingPrerollText = '';
  pendingPrerollPromise = null;
  clearTimeout(silenceTimer);
  clearTimeout(forceTimer);
  silenceTimer = null;
  forceTimer = null;
  if (!sessionActive) {
    setState(States.IDLE);
    return;
  }

  destroyRecognition();
  if (isBhashiniAsrEnabled()) {
    createAndStartRecognition();
    setState(States.LISTENING);
    return;
  }
  createRecognition(getSelectedSpeechLang());

  try {
    recognition.start();
    setState(States.LISTENING);
  } catch (e) {
    if (e.name === 'InvalidStateError') {
      setState(States.LISTENING);
    } else {
      const gen = recognitionGen;
      clearRecognitionStartTimer();
      recognitionStartTimer = setTimeout(() => {
        if (gen !== recognitionGen || !sessionActive) return;
        destroyRecognition();
        createRecognition(isBargeInV2Enabled() ? lastDetectedLang : getSelectedSpeechLang());
        try { if (recognition) recognition.start(); } catch (err) { }
        setState(States.LISTENING);
      }, _audConst().onTurnCompleteRetryMs);
    }
  }
}

// ============== LEGACY BARGE-IN MONITOR (DEPRECATED — UNCALLED) ==============
/**
 * @deprecated Replaced by BargeInController (AudioWorklet + Silero VAD). Kept uncalled for Phase 1 safety.
 */
async function startBargeInMonitor() {
  try {
    const vc = _audVoiceCfg();
    const ac = _audConst();
    const bc = _audBargeConst();
    micStream = await navigator.mediaDevices.getUserMedia({
      audio: Object.assign({}, ac.micConstraints, {
        channelCount: vc.audio.channels,
        sampleRate: vc.audio.sampleRate
      })
    });
    const audioCtx = new AudioContext();
    const source = audioCtx.createMediaStreamSource(micStream);
    analyser = audioCtx.createAnalyser();
    analyser.fftSize = vc.audio.frameSize;
    source.connect(analyser);
    const buffer = new Float32Array(analyser.fftSize);

    function checkVolume() {
      if (!sessionActive) return;
      analyser.getFloatTimeDomainData(buffer);
      const rms = Math.sqrt(buffer.reduce((s, v) => s + v * v, 0) / buffer.length);
      if (currentState === States.SPEAKING) {
        if (rms > bargeInThreshold) {
          voiceFrames++;
          if (voiceFrames > bc.legacyVoiceFramesThreshold) {
            triggerBargeIn();
            voiceFrames = 0;
            requestAnimationFrame(checkVolume);
            return;
          }
        } else {
          voiceFrames = 0;
        }
      } else {
        voiceFrames = 0;
      }
      requestAnimationFrame(checkVolume);
    }
    checkVolume();
  } catch (e) { }
}

/**
 * @deprecated Replaced by BargeInController.hardCancel(). Kept uncalled for Phase 1 safety.
 */
function triggerBargeIn() {
  if (currentAudio) {
    currentAudio.onerror = null;
    currentAudio.onended = null;
    currentAudio.pause();
    currentAudio.src = '';
    currentAudio = null;
  }
  if (currentFetch) {
    currentFetch.abort();
    currentFetch = null;
  }
  sendStopToBackend();

  finalTranscript = '';
  currentTranscript = '';
  clearTimeout(silenceTimer);
  clearTimeout(forceTimer);
  silenceTimer = null;
  forceTimer = null;
  destroyRecognition();
  setState(States.LISTENING);
  clearInterimDisplay();
  const gen = recognitionGen;
  clearRecognitionStartTimer();
  recognitionStartTimer = setTimeout(() => {
    if (gen !== recognitionGen) return;
    if (sessionActive) {
      createRecognition(lastDetectedLang);
      try { if (recognition) recognition.start(); } catch (e) { }
    }
  }, _audConst().onTurnCompleteRetryMs);
}

function clearInterimDisplay() {
  const interimDisplay = document.getElementById('speech-preview');
  const interimText = document.getElementById('speech-preview-text');
  if (interimDisplay) {
    interimDisplay.classList.remove('show');
  }
  if (interimText) {
    interimText.innerText = '';
  }
}

// ============== INTERRUPT & STOP VOICE BUTTONS ==============
function showInterruptBtn() {
  if (typeof BARGE_IN_V2 !== 'undefined' && !BARGE_IN_V2.enabled) return;
  const interruptWrapper = document.getElementById('interrupt-wrapper');
  if (interruptWrapper) interruptWrapper.classList.add('visible');
}

function hideInterruptBtn() {
  const interruptWrapper = document.getElementById('interrupt-wrapper');
  if (interruptWrapper) interruptWrapper.classList.remove('visible');
}

/**
 * Manual Stop handler: aborts in-flight fetch, sends per-session POST /stop,
 * clears AudioQueue, stops Channel B monitoring, and ends the session to IDLE.
 *
 * @returns {void}
 */
function handleStopVoiceClick() {
  console.log('[UPYOG STOP] handleStopVoiceClick invoked — stopping audio and ending session');
  playbackStopRequested = true;
  removeThinkingIndicator();
  if (bargeInController) bargeInController.resetSession();
  activeAudioQueue.clear();
  showListeningCheckIndicator(false);

  if (currentAudio) {
    currentAudio.onended = null;
    currentAudio.onerror = null;
    currentAudio.pause();
    currentAudio.src = '';
    currentAudio = null;
  }

  if (currentFetch) {
    currentFetch.abort();
    currentFetch = null;
  }

  sendStopToBackend();

  audioPool.forEach(u => { try { URL.revokeObjectURL(u); } catch (e) { } });
  audioPool.length = 0;

  clearTimeout(silenceTimer);
  clearTimeout(forceTimer);
  silenceTimer = null;
  forceTimer = null;
  destroyRecognition();

  if (micStream) {
    micStream.getTracks().forEach(t => t.stop());
    micStream = null;
  }

  sessionActive = false;
  updateSessionBtnIcon(false);

  hideInterruptBtn();
  setState(States.IDLE);
}

/**
 * Manual Interrupt handler: during PAUSED_CHECK resumes playback; during SPEAKING
 * or PROCESSING stops playback/fetch and returns to LISTENING or IDLE.
 *
 * @returns {void}
 */
function handleInterruptClick() {
  const ac = _audConst();
  const now = Date.now();
  if (now - lastInterruptAt < ac.interruptDebounceMs) {
    console.log(`[UPYOG INTERRUPT] Ignored duplicate interrupt within ${ac.interruptDebounceMs}ms`);
    return;
  }
  if (typeof States !== 'undefined' && currentState === States.PAUSED_CHECK && bargeInController && bargeInController.isPausedCheck) {
    const elapsedPaused = bargeInController._now() - bargeInController.softPauseTime;
    if (elapsedPaused < ac.interruptDebounceMs) {
      console.log(`[UPYOG INTERRUPT] Ignored second interrupt within ${ac.interruptDebounceMs}ms while in PAUSED_CHECK`);
      return;
    }
  }
  lastInterruptAt = now;
  playbackStopRequested = true;

  console.log('[UPYOG INTERRUPT] handleInterruptClick invoked — pausing voice and starting listening');
  removeThinkingIndicator();
  if (bargeInController) bargeInController.stopMonitoring();
  activeAudioQueue.clear();
  showListeningCheckIndicator(false);

  if (currentAudio) {
    currentAudio.onended = null;
    currentAudio.onerror = null;
    currentAudio.pause();
    currentAudio.src = '';
    currentAudio = null;
  }

  if (currentFetch) {
    currentFetch.abort();
    currentFetch = null;
  }

  sendStopToBackend();

  audioPool.forEach(u => { try { URL.revokeObjectURL(u); } catch (e) { } });
  audioPool.length = 0;

  finalTranscript = '';
  currentTranscript = '';
  clearTimeout(silenceTimer);
  clearTimeout(forceTimer);
  silenceTimer = null;
  forceTimer = null;

  hideInterruptBtn();

  if (sessionActive) {
    destroyRecognition();
    const gen = recognitionGen;
    setState(States.LISTENING);
    clearInterimDisplay();
    clearRecognitionStartTimer();
    if (isBhashiniAsrEnabled()) {
      recognitionStartTimer = setTimeout(() => {
        if (gen !== recognitionGen || !sessionActive) return;
        createAndStartRecognition();
      }, ac.interruptRestartDelayMs);
    } else {
      createRecognition(isBargeInV2Enabled() ? lastDetectedLang : getSelectedSpeechLang());
      recognitionStartTimer = setTimeout(() => {
        if (gen !== recognitionGen) return;
        if (sessionActive && recognition) {
          try { recognition.start(); } catch (e) { }
        }
      }, ac.interruptRestartDelayMs);
    }
  }
}

// ============== AUDIO PLAYBACK ==============
let playbackStopRequested = false;

// Retire old playback locally. Sending /stop here could cancel the incoming turn.
function stopPreviousReply() {
  clearTimeout(silenceTimer);
  clearTimeout(forceTimer);
  if (bargeInController) bargeInController.stopMonitoring();
  activeAudioQueue.clear();
  if (currentAudio) {
    currentAudio.onended = null;
    currentAudio.onerror = null;
    currentAudio.pause();
    currentAudio.src = '';
    currentAudio = null;
  }
}

/**
 * Shared setup for AudioQueue playback (both pre-buffered chunks and live streaming chunks):
 * removes voice-conversion indicator, switches UI to SPEAKING, stops ASR, wires queue
 * callbacks, and starts Channel B monitoring when Hands-Free is enabled.
 *
 * @returns {void}
 */
function _prepareAudioQueuePlayback() {
  playbackStopRequested = false;
  if (typeof removeThinkingIndicator === 'function') removeThinkingIndicator();
  setState(States.SPEAKING);
  destroyRecognition();
  showInterruptBtn();
  showListeningCheckIndicator(false);

  if (currentAudio) {
    currentAudio.onerror = null;
    currentAudio.onended = null;
    try { currentAudio.pause(); } catch (e) { }
    currentAudio.src = '';
    currentAudio = null;
  }
  audioPool.forEach(url => { try { URL.revokeObjectURL(url); } catch (e) { } });
  audioPool.length = 0;

  activeAudioQueue.clear();
  const ctrl = isBargeInV2Enabled() ? ensureBargeInController() : null;

  activeAudioQueue.callbacks = {
    onSentenceStart: () => {
      if (ctrl) ctrl.notifySentenceStart();
    },
    onSentenceEnd: () => {
      if (playbackStopRequested || (!sessionActive && currentState === States.IDLE)) {
        return false;
      }
      return true;
    },
    onQueueComplete: () => {
      if (ctrl) ctrl.stopMonitoring();
      showListeningCheckIndicator(false);
      hideInterruptBtn();
      currentAudio = null;
      if (sessionActive) {
        setState(States.LISTENING);
        onTurnComplete();
      } else {
        setState(States.IDLE);
      }
    },
    onError: (err) => {
      console.warn('[UPYOG AUDIO] Chunk playback error:', err);
    }
  };

  if (ctrl && sessionActive && !ctrl.autoDisabled) {
    ctrl.startMonitoring().catch((err) => {
      console.warn('[BARGE-IN v2] Monitoring unavailable:', err);
    });
  }
}

/**
 * Starts streaming sentence-by-sentence playback via AudioQueue so speech begins
 * as soon as the first sentence audio chunk arrives from /tts.
 *
 * @returns {Promise<void>} Resolves when all streamed chunks finish playing or queue is stopped.
 */
function beginStreamingAudioPlayback() {
  _prepareAudioQueuePlayback();
  activeAudioQueue.beginStream();
  return activeAudioQueue.play();
}

/**
 * Enqueues a newly arrived sentence chunk into the active streaming AudioQueue.
 *
 * @param {{sentence_index?: number, text?: string, audio_base64: string, is_last?: boolean}} chunk - Sentence audio chunk.
 * @returns {void}
 */
function pushStreamingAudioChunk(chunk) {
  activeAudioQueue.pushChunk(chunk);
}

/**
 * Signals that no more sentence chunks will arrive for the current streaming turn.
 *
 * @returns {void}
 */
function endStreamingAudioPlayback() {
  activeAudioQueue.endStream();
}

/**
 * Plays synthesized sentence audio chunks via AudioQueue while running BargeInController
 * monitoring for hands-free voice interruption, then triggers onTurnComplete().
 *
 * @param {Array<{sentence_index: number, text: string, audio_base64: string, is_last: boolean}>} audioChunks - Ordered sentence TTS chunks.
 * @returns {Promise<void>}
 */
async function playAudioChunks(audioChunks) {
  if (!Array.isArray(audioChunks) || audioChunks.length === 0) {
    hideInterruptBtn();
    if (sessionActive) {
      setState(States.LISTENING);
      onTurnComplete();
    } else {
      setState(States.IDLE);
    }
    return;
  }

  _prepareAudioQueuePlayback();
  activeAudioQueue.enqueue(audioChunks);
  await activeAudioQueue.play();
}

async function playAudio(base64) {
  if (isBargeInV2Enabled() && base64) {
    return playAudioChunks([{
      sentence_index: 0,
      text: '',
      audio_base64: base64,
      is_last: true
    }]);
  }

  setState(States.SPEAKING);

  destroyRecognition();
  showInterruptBtn();

  let audio;
  try {
    if (currentAudio) {
      currentAudio.onerror = null;
      currentAudio.onended = null;
      currentAudio.pause();
      currentAudio.src = '';
      currentAudio.load();
      currentAudio = null;
    }
    audioPool.forEach(url => { try { URL.revokeObjectURL(url); } catch (e) { } });
    audioPool.length = 0;

    const url = base64ToAudioBlobUrl(base64);
    audioPool.push(url);

    audio = currentAudio = new Audio(url);
    let audioHandled = false;

    function afterAudioDone() {
      if (audioHandled || currentAudio !== audio) return;
      audioHandled = true;
      URL.revokeObjectURL(url);
      currentAudio = null;
      hideInterruptBtn();
      if (sessionActive) {
        setState(States.LISTENING);
        onTurnComplete();
      } else {
        setState(States.IDLE);
      }
    }

    audio.onended = afterAudioDone;
    audio.onerror = afterAudioDone;

    await currentAudio.play();
  } catch (e) {
    if (audio && currentAudio !== audio) return;
    hideInterruptBtn();
    if (sessionActive) {
      setState(States.LISTENING);
      onTurnComplete();
    } else {
      setState(States.IDLE);
    }
  }
}

function updateSessionBtnIcon(active) {
  const sessionBtn = document.getElementById('session-toggle-btn');
  if (!sessionBtn) return;
  const titles = _audUiText().sessionBtnTitles;
  if (!active) {
    sessionBtn.className = 'icon-button voice-button start';
    sessionBtn.innerHTML = ICONS.mic;
    sessionBtn.title = titles.start;
    return;
  }

  if (currentState === States.SPEAKING) {
    sessionBtn.className = 'icon-button voice-button end speaking';
    sessionBtn.innerHTML = ICONS.pause;
    sessionBtn.title = titles.interrupt;
  } else if (currentState === States.PAUSED_CHECK) {
    sessionBtn.className = 'icon-button voice-button end speaking';
    sessionBtn.innerHTML = ICONS.pause;
    sessionBtn.title = titles.resume;
  } else if (currentState === States.PROCESSING || currentState === States.GENERATING_VOICE) {
    sessionBtn.className = 'icon-button voice-button end processing';
    sessionBtn.innerHTML = ICONS.mic;
    sessionBtn.title = titles.end;
  } else if (currentState === States.LISTENING) {
    sessionBtn.className = 'icon-button voice-button end listening';
    sessionBtn.innerHTML = ICONS.mic;
    sessionBtn.title = titles.end;
  } else {
    sessionBtn.className = 'icon-button voice-button end';
    sessionBtn.innerHTML = ICONS.mic;
    sessionBtn.title = titles.end;
  }
}

async function handleSessionToggle() {
  if (currentState === States.PAUSED_CHECK && bargeInController && bargeInController.isPausedCheck) {
    bargeInController.resume();
    return;
  }
  if (currentState === States.SPEAKING || currentState === States.GENERATING_VOICE) {
    handleInterruptClick();
    return;
  }

  if (sessionActive) {
    sessionActive = false;
    updateSessionBtnIcon(false);
    clearTimeout(silenceTimer);
    clearTimeout(forceTimer);
    clearSessionInactivityTimer();
    destroyRecognition();
    activeAudioQueue.clear();
    if (bargeInController) bargeInController.resetSession();
    if (currentAudio) {
      currentAudio.onerror = null;
      currentAudio.onended = null;
      currentAudio.pause();
      currentAudio.src = '';
      currentAudio = null;
    }
    if (micStream) {
      micStream.getTracks().forEach(t => t.stop());
      micStream = null;
    }
    setState(States.IDLE);
  } else {
    sessionActive = true;
    updateSessionBtnIcon(true);
    turnCount = 0;
    finalTranscript = '';
    currentTranscript = '';
    try {
      if (isBargeInV2Enabled()) {
        const ctrl = ensureBargeInController();
        ctrl.resetSession();
        // Warm VAD model asynchronously so mic listening starts with zero delay
        ctrl._ensureVadReady().catch(() => { });
      }
      createAndStartRecognition();
      setState(States.LISTENING);
    } catch (e) {
      sessionActive = false;
      updateSessionBtnIcon(false);
      setState(States.IDLE);
    }
  }
}

// Bind audio buttons
function bindAudioControls() {
  const stopVoiceBtn = document.getElementById('stop-voice-btn');
  const interruptMicBtn = document.getElementById('interrupt-mic-btn');
  const sessionBtn = document.getElementById('session-toggle-btn');

  if (stopVoiceBtn && !stopVoiceBtn.dataset.bound) {
    stopVoiceBtn.dataset.bound = "true";
    stopVoiceBtn.addEventListener('click', handleStopVoiceClick);
  }
  if (interruptMicBtn && !interruptMicBtn.dataset.bound) {
    interruptMicBtn.dataset.bound = "true";
    interruptMicBtn.addEventListener('click', handleInterruptClick);
  }
  if (sessionBtn && !sessionBtn.dataset.bound) {
    sessionBtn.dataset.bound = "true";
    sessionBtn.addEventListener('click', handleSessionToggle);
  }
}

if (typeof document !== 'undefined') {
  if (typeof onDOMReady === 'function') {
    onDOMReady(bindAudioControls);
  } else if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', bindAudioControls);
  } else {
    bindAudioControls();
  }
}


if (typeof window !== 'undefined') {
  window.ensureBargeInController = ensureBargeInController;
  window.playAudioChunks = playAudioChunks;
  window.beginStreamingAudioPlayback = beginStreamingAudioPlayback;
  window.pushStreamingAudioChunk = pushStreamingAudioChunk;
  window.endStreamingAudioPlayback = endStreamingAudioPlayback;
  window.getLocalizedAudioMessage = getLocalizedAudioMessage;
}
if (typeof module !== 'undefined' && module.exports) {
  module.exports = require('./audio-barge-in.js');
}
