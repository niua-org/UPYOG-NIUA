// assets/audio-barge-in.js — AudioQueue, BargeInController, Silero/Worklet VAD, and Pre-Roll Helpers

const _biDeps = (typeof VOICE_CONFIG === 'undefined' && typeof require === 'function')
  ? require('./constants.js')
  : null;
const _biVoiceCfg = () => (typeof VOICE_CONFIG !== 'undefined') ? VOICE_CONFIG : _biDeps.VOICE_CONFIG;
const _biBargeInV2 = () => (typeof BARGE_IN_V2 !== 'undefined') ? BARGE_IN_V2 : _biDeps.BARGE_IN_V2;
const _biBargeConst = () => (typeof BARGE_IN_CONSTANTS !== 'undefined') ? BARGE_IN_CONSTANTS : _biDeps.BARGE_IN_CONSTANTS;
const _biAudioConst = () => (typeof AUDIO_CONSTANTS !== 'undefined') ? AUDIO_CONSTANTS : _biDeps.AUDIO_CONSTANTS;
const _biEndpoints = () => (typeof API_ENDPOINTS !== 'undefined') ? API_ENDPOINTS : _biDeps.API_ENDPOINTS;
const _biAssetPaths = () => (typeof ASSET_PATHS !== 'undefined') ? ASSET_PATHS : _biDeps.ASSET_PATHS;
const _biStorageKeys = () => (typeof STORAGE_KEYS !== 'undefined') ? STORAGE_KEYS : _biDeps.STORAGE_KEYS;

// ============== INLINE AUDIOWORKLET SOURCE (avoids Zuul 401 on extra fetches) ==============
const VAD_WORKLET_CODE = `
/**
 * AudioWorkletProcessor running on the Web Audio rendering thread: downsamples mic input
 * to targetSampleRate, frames it into frameSize chunks, computes RMS, and posts {frame, rms}.
 */
class UpyogVadProcessor extends AudioWorkletProcessor {
  constructor(options) {
    super();
    const opts = (options && options.processorOptions) || {};
    this.targetRate = opts.targetSampleRate || ${_biVoiceCfg().audio.sampleRate};
    this.frameSize = opts.frameSize || ${_biVoiceCfg().audio.frameSize};
    this.sourceRate = sampleRate || ${_biVoiceCfg().audio.sampleRate};
    this.ratio = this.sourceRate / this.targetRate;
    this._accum = [];
    this._phase = 0;
    this._outBuffer = new Float32Array(this.frameSize);
    this._outIdx = 0;
  }
  process(inputs) {
    const input = inputs && inputs[0];
    if (!input || !input[0] || input[0].length === 0) return true;
    const channel = input[0];
    if (Math.abs(this.ratio - 1) < ${_biBargeConst().workletRatioEpsilon}) {
      for (let i = 0; i < channel.length; i++) {
        this._outBuffer[this._outIdx++] = channel[i];
        if (this._outIdx >= this.frameSize) this._emitFrame();
      }
    } else {
      for (let i = 0; i < channel.length; i++) this._accum.push(channel[i]);
      while (this._phase + 1 < this._accum.length) {
        const idx0 = Math.floor(this._phase);
        const frac = this._phase - idx0;
        const s0 = this._accum[idx0];
        const s1 = this._accum[idx0 + 1];
        this._outBuffer[this._outIdx++] = s0 + (s1 - s0) * frac;
        this._phase += this.ratio;
        if (this._outIdx >= this.frameSize) this._emitFrame();
      }
      const consumed = Math.floor(this._phase);
      if (consumed > 0) {
        this._accum.splice(0, consumed);
        this._phase -= consumed;
      }
    }
    return true;
  }
  _emitFrame() {
    let sumSq = 0;
    const frame = new Float32Array(this.frameSize);
    for (let i = 0; i < this.frameSize; i++) {
      const v = this._outBuffer[i];
      frame[i] = v;
      sumSq += v * v;
    }
    const rms = Math.sqrt(sumSq / this.frameSize);
    this.port.postMessage({ frame, rms }, [frame.buffer]);
    this._outIdx = 0;
  }
}
registerProcessor('${_biAudioConst().vadProcessorName}', UpyogVadProcessor);
`;


/**
 * Checks whether Barge-In v2 (Hands-Free voice interruption) is currently enabled.
 *
 * @returns {boolean} True if BARGE_IN_V2 is defined and enabled; otherwise false.
 */
function isBargeInV2Enabled() {
  return Boolean(_biBargeInV2().enabled);
}

/**
 * Checks whether verbose UI/barge-in debug logging & badges are enabled.
 *
 * @returns {boolean} True when localStorage debug flag is '1'.
 */
function isUpyogDebugEnabled() {
  try {
    return typeof localStorage !== 'undefined' && localStorage.getItem(_biStorageKeys().debugFlag) === '1';
  } catch (_) {
    return false;
  }
}

/**
 * Logs a timestamped [BARGE] diagnostic message to the console when upyog_debug=1.
 *
 * @param {string} msg - The log message to output.
 * @param {...*} args - Optional additional values to log.
 * @returns {void}
 */
function bargeLog(msg, ...args) {
  if (!isUpyogDebugEnabled()) return;
  const ts = new Date().toISOString();
  console.log(`[BARGE] ${ts} ${msg}`, ...args);
}

bargeLog(`flag enabled=${isBargeInV2Enabled()}`);

/**
 * Creates (if needed) and updates the on-screen [BARGE] debug badge showing
 * current state, monitoring status, VAD probability, RMS, and dynamic threshold
 * when localStorage.getItem('upyog_debug') === '1'.
 *
 * @param {Object} [patch={}] - Partial state fields to merge into the badge.
 * @returns {void}
 */
function updateBargeDebugBadge(patch = {}) {
  if (typeof document === 'undefined') return;
  if (!isUpyogDebugEnabled() || !isBargeInV2Enabled()) {
    const existing = document.getElementById('barge-debug-badge');
    if (existing) existing.style.display = 'none';
    return;
  }

  let badge = document.getElementById('barge-debug-badge');
  if (!badge) {
    badge = document.createElement('div');
    badge.id = 'barge-debug-badge';
    badge.style.cssText = [
      'position:fixed',
      'bottom:86px',
      'right:16px',
      'z-index:9999',
      'background:rgba(15,23,42,0.88)',
      'color:#e2e8f0',
      'font-family:monospace',
      'font-size:11px',
      'line-height:1.4',
      'padding:6px 10px',
      'border-radius:8px',
      'border:1px solid rgba(148,163,184,0.35)',
      'pointer-events:none',
      'display:none',
      'white-space:pre'
    ].join(';');
    document.body.appendChild(badge);
  }

  const state = patch.state !== undefined ? patch.state : (typeof currentState !== 'undefined' ? currentState : 'IDLE');
  const monitoring = patch.monitoring !== undefined ? patch.monitoring : Boolean(bargeInController && bargeInController.monitoring);
  const prob = patch.prob !== undefined ? patch.prob : (bargeInController && typeof bargeInController._lastProb === 'number' ? bargeInController._lastProb : 0);
  const rms = patch.rms !== undefined ? patch.rms : (bargeInController && typeof bargeInController._lastRms === 'number' ? bargeInController._lastRms : 0);
  const thresh = patch.thresh !== undefined ? patch.thresh : (bargeInController ? bargeInController.dynamicThreshold : 0);

  const visible = (state === 'SPEAKING' || state === 'PAUSED_CHECK');
  badge.style.display = visible ? 'block' : 'none';
  if (visible) {
    badge.textContent =
      `State: ${state}\n` +
      `Monitoring: ${monitoring ? 'ON' : 'OFF'}\n` +
      `VAD prob: ${Number(prob).toFixed(2)}\n` +
      `RMS: ${Number(rms).toFixed(4)}\n` +
      `Threshold: ${Number(thresh).toFixed(4)}`;
  }
}

/**
 * Safely retrieves the active conversation session ID for per-session backend calls.
 *
 * @returns {string} Active session ID, or "default" if none is set.
 */
function getSessionIdSafe() {
  if (typeof ensureSessionId === 'function') return ensureSessionId();
  if (typeof conversationSessionId !== 'undefined' && conversationSessionId) return conversationSessionId;
  return _biAudioConst().defaultSessionId;
}

/**
 * Sends a fire-and-forget POST /stop request for the active session_id
 * to halt backend TTS synthesis without affecting other sessions.
 *
 * @returns {void}
 */
function sendStopToBackend() {
  const sid = getSessionIdSafe();
  const base = (typeof API_URL !== 'undefined') ? API_URL : '';
  return fetch(`${base}${_biEndpoints().stop}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ session_id: sid })
  }).catch(() => { });
}

/**
 * Converts a base64-encoded WAV or MP3 audio string into an object Blob URL.
 *
 * @param {string} base64 - Base64-encoded audio payload.
 * @returns {string} Object URL suitable for HTMLAudioElement.src.
 */
function base64ToAudioBlobUrl(base64) {
  const ac = _biAudioConst();
  const mimeType = base64.startsWith(ac.wavHeaderPrefix) ? ac.wavMimeType : ac.mp3MimeType;
  const byteCharacters = atob(base64);
  const byteNumbers = new Array(byteCharacters.length);
  for (let i = 0; i < byteCharacters.length; i++) {
    byteNumbers[i] = byteCharacters.charCodeAt(i);
  }
  const byteArray = new Uint8Array(byteNumbers);
  const blob = new Blob([byteArray], { type: mimeType });
  return URL.createObjectURL(blob);
}

// ============== AUDIO QUEUE (SENTENCE-LEVEL PLAYBACK) ==============
/**
 * Sentence-level HTMLAudioElement playback queue supporting local pause/resume at the
 * exact sentence index for two-stage reversible barge-in.
 */
class AudioQueue {
  /**
   * Initializes an empty sentence-level AudioQueue.
   *
   * @param {Object} [callbacks={}] - Optional lifecycle callbacks (onSentenceStart, onSentenceEnd, onQueueComplete, onError).
   */
  constructor(callbacks = {}) {
    this.items = [];
    this.currentSentenceIndex = 0;
    this._activeAudio = null;
    this._activeUrl = null;
    this._blobUrls = [];
    this._playing = false;
    this._paused = false;
    this._stopped = false;
    this._playToken = 0;
    this._resolveWait = null;
    this._streamOpen = false;
    this._waitingForChunkResolve = null;
    this.callbacks = callbacks || {};
  }

  /**
   * Returns the zero-based index of the sentence currently playing or paused.
   *
   * @returns {number} Current sentence index.
   */
  getCurrentSentenceIndex() {
    return this.currentSentenceIndex;
  }

  /**
   * Updates the current sentence index.
   *
   * @param {number} idx - Zero-based sentence index to set.
   * @returns {void}
   */
  setCurrentSentenceIndex(idx) {
    if (typeof idx === 'number' && idx >= 0 && idx < this.items.length) {
      this.currentSentenceIndex = idx;
    } else if (typeof idx === 'number' && idx >= 0) {
      this.currentSentenceIndex = idx;
    }
  }

  /**
   * Appends synthesized sentence audio chunks to the playback queue.
   *
   * @param {Array<{sentence_index?: number, text?: string, audio_base64: string, is_last?: boolean}>} chunks - Sentence chunks from /tts.
   * @returns {void}
   */
  enqueue(chunks) {
    if (!Array.isArray(chunks)) return;
    for (const chunk of chunks) {
      if (chunk && chunk.audio_base64) {
        this.items.push({
          sentence_index: typeof chunk.sentence_index === 'number' ? chunk.sentence_index : this.items.length,
          text: chunk.text || '',
          audio_base64: chunk.audio_base64,
          is_last: Boolean(chunk.is_last)
        });
      }
    }
  }

  /**
   * Checks whether the queue is currently playing and not paused.
   *
   * @returns {boolean} True if playing.
   */
  isPlaying() {
    return this._playing && !this._paused;
  }

  /**
   * Checks whether playback is currently paused (e.g. during Stage 1 soft pause).
   *
   * @returns {boolean} True if paused.
   */
  isPaused() {
    return this._paused;
  }

  /**
   * Opens the queue in streaming mode so playback begins on the first pushed chunk
   * and waits for subsequent sentence chunks until endStream() is called.
   *
   * @returns {void}
   */
  beginStream() {
    this._streamOpen = true;
    this._stopped = false;
    this._paused = false;
  }

  /**
   * Pushes a single synthesized sentence chunk into the queue and wakes up playback
   * if it was waiting for the next streamed packet.
   *
   * @param {{sentence_index?: number, text?: string, audio_base64: string, is_last?: boolean}} chunk - Sentence chunk from /tts stream.
   * @returns {void}
   */
  pushChunk(chunk) {
    if (this._stopped || !chunk || !chunk.audio_base64) return;
    this.items.push({
      sentence_index: typeof chunk.sentence_index === 'number' ? chunk.sentence_index : this.items.length,
      text: chunk.text || '',
      audio_base64: chunk.audio_base64,
      is_last: Boolean(chunk.is_last)
    });
    if (this._playing) {
      this._preloadAhead(this.currentSentenceIndex, _biBargeConst().preloadAheadCount);
    }
    this._resolveWaitingForChunk('chunk');
  }

  /**
   * Pre-decodes base64 Blob URLs and warms HTMLAudioElement buffers for up to `count`
   * upcoming sentences so transitions between sentences have minimal gap.
   *
   * @param {number} startIdx - Index currently playing or about to play.
   * @param {number} [count] - Number of lookahead items to preload.
   * @returns {void}
   */
  _preloadAhead(startIdx, count = _biBargeConst().preloadAheadCount) {
    const end = Math.min(this.items.length, startIdx + count + 1);
    const AudioCtor = (typeof window !== 'undefined' && window.Audio)
      ? window.Audio
      : (typeof Audio !== 'undefined' ? Audio : null);
    for (let i = startIdx; i < end; i++) {
      const item = this.items[i];
      if (!item || item._preloadedAudio) continue;
      try {
        if (!item._preloadedUrl) {
          item._preloadedUrl = this._createBlobUrl(item.audio_base64);
        }
        if (AudioCtor) {
          const a = new AudioCtor(item._preloadedUrl);
          a.preload = 'auto';
          if (typeof a.load === 'function') {
            try { a.load(); } catch (_) { }
          }
          item._preloadedAudio = a;
        }
      } catch (_) { }
    }
  }

  /**
   * Marks the streaming TTS response as complete and wakes playback if waiting.
   *
   * @returns {void}
   */
  endStream() {
    this._streamOpen = false;
    this._resolveWaitingForChunk('ended');
  }

  /**
   * Suspends _playIndex until either a new chunk arrives or endStream()/clear()/pause() fires.
   *
   * @returns {Promise<string>} Wakeup reason.
   */
  _waitForNextChunkOrEnd() {
    if (!this._streamOpen || this._stopped || this._paused) {
      return Promise.resolve('closed');
    }
    this._resolveWaitingForChunk('superseded');
    return new Promise((resolve) => {
      this._waitingForChunkResolve = resolve;
    });
  }

  /**
   * Resolves any pending _waitForNextChunkOrEnd promise with the given reason.
   *
   * @param {string} [reason='updated'] - Wakeup reason.
   * @returns {void}
   */
  _resolveWaitingForChunk(reason = 'updated') {
    if (this._waitingForChunkResolve) {
      const fn = this._waitingForChunkResolve;
      this._waitingForChunkResolve = null;
      fn(reason);
    }
  }

  /**
   * Starts sequential sentence playback from currentSentenceIndex.
   *
   * @returns {Promise<void>} Resolves when the queue finishes, pauses, or is cleared.
   */
  async play() {
    if (this._stopped) this._stopped = false;
    this._paused = false;
    if (this.currentSentenceIndex >= this.items.length && !this._streamOpen) {
      this._playing = false;
      if (typeof this.callbacks.onQueueComplete === 'function') {
        this.callbacks.onQueueComplete();
      }
      return;
    }

    this._playing = true;
    const token = ++this._playToken;
    await this._playIndex(this.currentSentenceIndex, token);
  }

  /**
   * Plays the sentence chunk at the given index and advances recursively until complete.
   *
   * @param {number} idx - Zero-based sentence index to play.
   * @param {number} token - Playback generation token used to ignore superseded runs.
   * @returns {Promise<void>}
   */
  async _playIndex(idx, token) {
    if (this._stopped || this._paused || token !== this._playToken) return;
    if (idx >= this.items.length) {
      if (this._streamOpen && !this._stopped && !this._paused && token === this._playToken) {
        await this._waitForNextChunkOrEnd();
        if (this._stopped || this._paused || token !== this._playToken) return;
        return this._playIndex(idx, token);
      }
      this._playing = false;
      if (typeof this.callbacks.onQueueComplete === 'function') {
        this.callbacks.onQueueComplete();
      }
      return;
    }

    this.currentSentenceIndex = idx;
    const item = this.items[idx];
    if (typeof this.callbacks.onSentenceStart === 'function') {
      this.callbacks.onSentenceStart(idx, item);
    }

    try {
      this._cleanupActiveAudioOnly();
      this._preloadAhead(idx, _biBargeConst().preloadAheadCount);
      const url = item._preloadedUrl || this._createBlobUrl(item.audio_base64);
      item._preloadedUrl = null;
      this._activeUrl = url;
      const AudioCtor = (typeof window !== 'undefined' && window.Audio) ? window.Audio : Audio;
      const audio = item._preloadedAudio || new AudioCtor(url);
      item._preloadedAudio = null;
      this._activeAudio = audio;
      if (typeof currentAudio !== 'undefined') currentAudio = audio;

      await this._awaitAudioCompletion(audio, true);

      if (this._stopped || this._paused || token !== this._playToken) {
        return;
      }

      if (typeof this.callbacks.onSentenceEnd === 'function') {
        const shouldContinue = this.callbacks.onSentenceEnd(idx, item);
        if (shouldContinue === false) return;
      }

      this.currentSentenceIndex = idx + 1;
      await this._playIndex(this.currentSentenceIndex, token);
    } catch (err) {
      if (typeof this.callbacks.onError === 'function') this.callbacks.onError(err);
      if (!this._stopped && !this._paused && token === this._playToken) {
        this.currentSentenceIndex = idx + 1;
        await this._playIndex(this.currentSentenceIndex, token);
      }
    }
  }

  /**
   * Awaits completion of an HTMLAudioElement, resolving on ended, error, pause, or replacement.
   *
   * @param {HTMLAudioElement} audio - Audio element to monitor.
   * @param {boolean} [startPlay=false] - Whether to invoke audio.play() immediately.
   * @returns {Promise<string>} Resolution reason ("ended", "error", "paused", or "replaced").
   */
  _awaitAudioCompletion(audio, startPlay = false) {
    this._resolvePendingWait('replaced');
    return new Promise((resolve) => {
      let settled = false;
      const finish = (reason) => {
        if (settled) return;
        settled = true;
        if (this._resolveWait === finish) {
          this._resolveWait = null;
        }
        resolve(reason);
      };
      this._resolveWait = finish;
      audio.onended = () => finish('ended');
      audio.onerror = () => finish('error');
      if (audio.ended) {
        finish('ended');
        return;
      }
      if (startPlay) {
        const p = audio.play();
        if (p && typeof p.catch === 'function') {
          p.catch((err) => {
            if (typeof this.callbacks.onError === 'function') this.callbacks.onError(err);
            finish('error');
          });
        }
      }
    });
  }

  /**
   * Resolves any pending _awaitAudioCompletion wait with the specified reason.
   *
   * @param {string} reason - Reason string passed to the waiting promise.
   * @returns {void}
   */
  _resolvePendingWait(reason) {
    if (this._resolveWait) {
      const fn = this._resolveWait;
      this._resolveWait = null;
      fn(reason);
    }
  }

  /**
   * Creates a Blob URL from base64 audio and tracks it for later revocation.
   *
   * @param {string} base64 - Base64-encoded audio payload.
   * @returns {string} Created Blob URL.
   */
  _createBlobUrl(base64) {
    const url = base64ToAudioBlobUrl(base64);
    this._blobUrls.push(url);
    return url;
  }

  /**
   * Stops, detaches event handlers from, and revokes the currently active Audio element.
   *
   * @returns {void}
   */
  _cleanupActiveAudioOnly() {
    if (this._activeAudio) {
      this._activeAudio.onended = null;
      this._activeAudio.onerror = null;
      try { this._activeAudio.pause(); } catch (e) { }
      try { this._activeAudio.src = ''; } catch (e) { }
      this._activeAudio = null;
      if (typeof currentAudio !== 'undefined' && currentAudio) currentAudio = null;
    }
    if (this._activeUrl) {
      try { URL.revokeObjectURL(this._activeUrl); } catch (e) { }
      this._activeUrl = null;
    }
  }

  /**
   * Pauses the current sentence audio in-place without advancing currentSentenceIndex,
   * allowing Stage 2 false-pause recovery to resume from the exact same sentence.
   */
  pause() {
    if (!this._playing || this._paused) return;
    this._paused = true;
    this._playToken++;
    if (this._activeAudio) {
      try { this._activeAudio.pause(); } catch (e) { }
    }
    bargeLog(`AudioQueue paused at sentence=${this.currentSentenceIndex}`);
    this._resolvePendingWait('paused');
    this._resolveWaitingForChunk('paused');
  }

  /**
   * Resumes playback from currentSentenceIndex (either unpausing the active element or
   * restarting the current sentence chunk if it was not yet playing).
   */
  async resume() {
    if (this._stopped) return;
    if (!this._paused) return;
    this._paused = false;
    this._playing = true;
    bargeLog(`AudioQueue resuming at sentence=${this.currentSentenceIndex}`);
    const token = ++this._playToken;
    if (this._activeAudio && !this._activeAudio.ended) {
      try {
        await this._awaitAudioCompletion(this._activeAudio, true);
        if (this._stopped || this._paused || token !== this._playToken) return;
        const item = this.items[this.currentSentenceIndex];
        if (typeof this.callbacks.onSentenceEnd === 'function') {
          const shouldContinue = this.callbacks.onSentenceEnd(this.currentSentenceIndex, item);
          if (shouldContinue === false) return;
        }
        this.currentSentenceIndex += 1;
        await this._playIndex(this.currentSentenceIndex, token);
        return;
      } catch (e) {
        // Fallback to replaying currentSentenceIndex from start
      }
    }
    await this._playIndex(this.currentSentenceIndex, token);
  }

  /**
   * Stops playback, revokes all tracked Blob URLs, and resets queue state to index 0.
   *
   * @returns {void}
   */
  clear() {
    this._stopped = true;
    this._streamOpen = false;
    this._playing = false;
    this._paused = false;
    this._playToken++;
    this._resolvePendingWait('cleared');
    this._resolveWaitingForChunk('cleared');
    this._cleanupActiveAudioOnly();
    for (const item of this.items) {
      if (item && item._preloadedAudio) {
        try { item._preloadedAudio.pause(); } catch (_) { }
        try { item._preloadedAudio.src = ''; } catch (_) { }
        item._preloadedAudio = null;
      }
      if (item && item._preloadedUrl) {
        try { URL.revokeObjectURL(item._preloadedUrl); } catch (_) { }
        item._preloadedUrl = null;
      }
    }
    for (const u of this._blobUrls) {
      try { URL.revokeObjectURL(u); } catch (e) { }
    }
    this._blobUrls.length = 0;
    this.items = [];
    this.currentSentenceIndex = 0;
  }
}

// ============== BARGE-IN CONTROLLER (CHANNEL B + TWO-STAGE REVERSIBLE) ==============
/**
 * Coordinates Channel B 16 kHz mic monitoring, ambient noise calibration, Silero/Fallback VAD,
 * and two-stage reversible barge-in (softPause -> confirm -> hardCancel or resume).
 */
class BargeInController {
  /**
   * Creates a BargeInController for Channel B mic monitoring and two-stage barge-in gating.
   *
   * @param {Object} [options={}] - Configuration overrides, AudioQueue instance, and lifecycle callbacks.
   */
  constructor(options = {}) {
    const cfg = _biBargeInV2();
    const bc = _biBargeConst();
    const vc = _biVoiceCfg();
    this.config = Object.assign({}, cfg, options.config || {});
    this.audioQueue = options.audioQueue || null;
    this.callbacks = {
      onSoftPause: options.onSoftPause || null,
      onHardCancel: options.onHardCancel || null,
      onResume: options.onResume || null,
      onAutoDisable: options.onAutoDisable || null,
      onMoveCloserHint: options.onMoveCloserHint || null,
      startConfirmRecognition: options.startConfirmRecognition || null,
      stopConfirmRecognition: options.stopConfirmRecognition || null,
      now: options.now || (() => (typeof performance !== 'undefined' ? performance.now() : Date.now()))
    };

    // Session-level adaptive threshold & calibration
    this.calibrated = false;
    this.noiseFloor = bc.defaultNoiseFloor;
    this.dynamicThreshold = bc.defaultDynamicThreshold;
    this.autoDisabled = false;
    this.falsePauseTimestamps = [];

    // Ring buffer: configured pre-roll duration at backend audio sampleRate
    this.sampleRate = vc.audio.sampleRate;
    this.channels = vc.audio.channels;
    this.frameSize = vc.audio.frameSize;
    this.ringCapacity = Math.floor((this.sampleRate * bc.prerollDurationMs) / 1000);
    this.ringBuffer = new Float32Array(this.ringCapacity);
    this.ringWritePos = 0;
    this.ringFilled = 0;

    // Monitoring & VAD runtime state
    this.monitoring = false;
    this.isPausedCheck = false;
    this.ttsStartTime = 0;
    this.lastSentenceStartTime = 0;
    this.speechActiveStartTime = 0;
    this.lastSpeechFrameTime = 0;
    this.pausedVadActiveSince = 0;
    this.lastPausedSpeechTime = 0;
    this.silenceSince = 0;
    this.softPauseTime = 0;
    this.confirmTranscriptWords = 0;
    this.lowRmsSince = 0;
    this.lowRmsHintShown = false;

    // Ambient drift recalibration tracker (2 seconds >50% rise)
    this.ambientRiseStart = 0;
    this.ambientSamples = [];

    // Timers & WebAudio handles
    this.confirmTimer = null;
    this.silencePollTimer = null;
    this.calibrationTimer = null;
    this._mediaStream = null;
    this._audioCtx = null;
    this._sourceNode = null;
    this._workletNode = null;
    this._scriptNode = null;
    this._muteGainNode = null;
    this._workletBlobUrl = null;
    this._lastLogAt = 0;
    this._lastProb = 0;
    this._lastRms = 0;

    // Silero ONNX & Fallback VAD state
    this._ortSession = null;
    this._sileroState = null;
    this._sileroContext = new Float32Array(bc.sileroContextSize);
    this._vadLoadPromise = null;
    this._inferInFlight = false;
    this.useFallbackVad = false;
    this._fallbackVad = (typeof FallbackSpectralVAD !== 'undefined')
      ? new FallbackSpectralVAD({ sampleRate: this.sampleRate })
      : null;
  }

  /**
   * Returns the current monotonic timestamp in milliseconds.
   *
   * @returns {number} Current time in milliseconds.
   */
  _now() {
    return this.callbacks.now();
  }

  /**
   * Builds getUserMedia audio constraints with echoCancellation, noiseSuppression,
   * autoGainControl disabled, mono channel, and configured sample rate.
   *
   * @returns {MediaStreamConstraints} Constraints object for navigator.mediaDevices.getUserMedia.
   */
  getMicConstraints() {
    return {
      audio: Object.assign({}, _biAudioConst().micConstraints, {
        channelCount: this.channels,
        sampleRate: this.sampleRate
      })
    };
  }

  /**
   * Appends a 16 kHz PCM frame into the rolling pre-roll ring buffer.
   *
   * @param {Float32Array} frame - Audio frame samples.
   * @returns {void}
   */
  appendRingBuffer(frame) {
    if (!frame || frame.length === 0) return;
    for (let i = 0; i < frame.length; i++) {
      this.ringBuffer[this.ringWritePos] = frame[i];
      this.ringWritePos = (this.ringWritePos + 1) % this.ringCapacity;
      if (this.ringFilled < this.ringCapacity) this.ringFilled++;
    }
  }

  /**
   * Extracts the most recent durationMs of 16 kHz mic audio from the rolling ring buffer.
   *
   * @param {number} [durationMs] - Duration in milliseconds to extract.
   * @returns {Float32Array} Contiguous Float32Array of recent PCM samples.
   */
  getRecentAudio(durationMs = _biBargeConst().prerollDurationMs) {
    const count = Math.min(this.ringFilled, Math.floor((this.sampleRate * durationMs) / 1000));
    const out = new Float32Array(count);
    const start = (this.ringWritePos - count + this.ringCapacity) % this.ringCapacity;
    for (let i = 0; i < count; i++) {
      out[i] = this.ringBuffer[(start + i) % this.ringCapacity];
    }
    return out;
  }

  /**
   * Resets per-session barge-in state, including calibration, false-pause history, and autoDisable.
   *
   * @returns {void}
   */
  resetSession() {
    const bc = _biBargeConst();
    this.stopMonitoring();
    this.calibrated = false;
    this.noiseFloor = bc.defaultNoiseFloor;
    this.dynamicThreshold = bc.defaultDynamicThreshold;
    this.autoDisabled = false;
    this.falsePauseTimestamps = [];
    this.lowRmsHintShown = false;
    this.ringWritePos = 0;
    this.ringFilled = 0;
  }

  /**
   * Records the start time of a new TTS sentence to guard against onset echo.
   *
   * @returns {void}
   */
  notifySentenceStart() {
    this.lastSentenceStartTime = this._now();
  }

  /**
   * Ensures a VAD engine is initialized: loads local Silero VAD ONNX/WASM,
   * or falls back to FallbackSpectralVAD if ONNX/WASM fails.
   *
   * @returns {Promise<void>}
   */
  async _ensureVadReady() {
    if (this._ortSession || this.useFallbackVad) return;
    if (this._vadLoadPromise) return this._vadLoadPromise;

    this._vadLoadPromise = (async () => {
      try {
        const ap = _biAssetPaths();
        const bc = _biBargeConst();
        const base = (typeof API_URL !== 'undefined' && API_URL) ? API_URL : '';
        const vadBase = base ? `${base}${ap.vadBaseSuffix}` : ap.vadBaseRelative;

        if (typeof window !== 'undefined' && typeof window.ort === 'undefined') {
          await new Promise((resolve, reject) => {
            const script = document.createElement('script');
            script.src = `${vadBase}${ap.ortWasmScript}`;
            script.async = true;
            script.onload = resolve;
            script.onerror = () => reject(new Error(`Failed to load ${ap.ortWasmScript}`));
            document.head.appendChild(script);
          });
        }

        if (typeof window === 'undefined' || !window.ort) {
          throw new Error('onnxruntime-web global not available');
        }

        window.ort.env.wasm.wasmPaths = vadBase;
        window.ort.env.wasm.numThreads = bc.sileroWasmThreads;

        const resp = await fetch(`${vadBase}${ap.sileroModel}`);
        if (!resp.ok) throw new Error(`HTTP ${resp.status} loading ${ap.sileroModel}`);
        const modelBuf = await resp.arrayBuffer();

        this._ortSession = await window.ort.InferenceSession.create(modelBuf, {
          executionProviders: ['wasm']
        });
        this._resetSileroState();
        this.useFallbackVad = false;
        bargeLog(`Silero loaded=true, fallback VAD active=false, model path=${vadBase}${ap.sileroModel}`);
      } catch (err) {
        bargeLog(`Silero loaded=false, fallback VAD active=true, model path=none (${err && err.message ? err.message : err})`);
        this.useFallbackVad = true;
        if (!this._fallbackVad && typeof FallbackSpectralVAD !== 'undefined') {
          this._fallbackVad = new FallbackSpectralVAD({ sampleRate: this.sampleRate });
        }
      }
    })();

    return this._vadLoadPromise;
  }

  /**
   * Resets Silero VAD LSTM hidden state and context tensors between turns.
   *
   * @returns {void}
   */
  _resetSileroState() {
    const bc = _biBargeConst();
    if (typeof window !== 'undefined' && window.ort) {
      const dims = bc.sileroStateShape;
      const total = dims.reduce((a, b) => a * b, 1);
      this._sileroState = new window.ort.Tensor('float32', new Float32Array(total), dims);
    }
    this._sileroContext = new Float32Array(bc.sileroContextSize);
  }

  /**
   * Runs voice activity detection on a single audio frame.
   *
   * @param {Float32Array} frame - 16 kHz PCM audio frame.
   * @returns {Promise<number>} Speech probability in [0, 1].
   */
  async _inferVad(frame) {
    const bc = _biBargeConst();
    let sumSq = 0;
    for (let i = 0; i < frame.length; i++) sumSq += frame[i] * frame[i];
    const rms = Math.sqrt(sumSq / Math.max(1, frame.length));

    if (!this.useFallbackVad && this._ortSession && typeof window !== 'undefined' && window.ort) {
      try {
        const ort = window.ort;
        const ctxSize = bc.sileroContextSize;
        const inputLen = frame.length + ctxSize;
        const combined = new Float32Array(inputLen);
        combined.set(this._sileroContext, 0);
        combined.set(frame, ctxSize);
        this._sileroContext.set(frame.subarray(frame.length - ctxSize));

        const inputTensor = new ort.Tensor('float32', combined, [1, inputLen]);
        const srTensor = new ort.Tensor('int64', BigInt64Array.from([BigInt(this.sampleRate)]), [1]);
        const out = await this._ortSession.run({
          input: inputTensor,
          state: this._sileroState,
          sr: srTensor
        });
        if (out.stateN) this._sileroState = out.stateN;
        const probability = out.output && out.output.data ? Number(out.output.data[0]) : 0;
        return { probability, rms };
      } catch (err) {
        console.warn('[BARGE-IN v2] Silero inference failed, switching to fallback VAD:', err);
        this.useFallbackVad = true;
        if (!this._fallbackVad && typeof FallbackSpectralVAD !== 'undefined') {
          this._fallbackVad = new FallbackSpectralVAD({ sampleRate: this.sampleRate });
        }
      }
    }

    if (this._fallbackVad) {
      return this._fallbackVad.processFrame(frame, this.noiseFloor);
    }
    return { probability: rms > this.dynamicThreshold ? bc.fallbackSpeechProb : 0.0, rms };
  }

  /**
   * Computes the dynamic RMS speech threshold from the calibrated ambient noise floor.
   *
   * @param {number} noiseFloor - Measured ambient RMS noise floor.
   * @returns {number} Dynamic RMS threshold.
   */
  computeThresholdFromNoiseFloor(noiseFloor) {
    const bc = _biBargeConst();
    return Math.max(bc.minDynamicThreshold, noiseFloor * bc.noiseFloorMultiplier + bc.noiseFloorOffset);
  }

  /**
   * Measures ~1000 ms of ambient microphone RMS at session start to calibrate noiseFloor
   * and dynamicThreshold.
   *
   * @returns {Promise<number>} Calibrated dynamicThreshold.
   */
  async startCalibration() {
    if (this.calibrated || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      return this.dynamicThreshold;
    }

    let stream = null;
    let ctx = null;
    let source = null;
    let proc = null;

    try {
      const bc = _biBargeConst();
      await this._ensureVadReady();
      stream = await navigator.mediaDevices.getUserMedia(this.getMicConstraints());
      const Ctx = window.AudioContext || window.webkitAudioContext;
      ctx = new Ctx({ sampleRate: this.sampleRate });
      source = ctx.createMediaStreamSource(stream);
      const samples = [];

      // Collect ambient RMS for calibrationMs
      const analyserNode = ctx.createAnalyser();
      analyserNode.fftSize = this.frameSize;
      source.connect(analyserNode);
      const buf = new Float32Array(analyserNode.fftSize);

      await new Promise((resolve) => {
        const startedAt = this._now();
        const sampleTick = () => {
          analyserNode.getFloatTimeDomainData(buf);
          let sumSq = 0;
          for (let i = 0; i < buf.length; i++) sumSq += buf[i] * buf[i];
          samples.push(Math.sqrt(sumSq / buf.length));
          if (this._now() - startedAt >= this.config.calibrationMs) {
            resolve();
          } else {
            this.calibrationTimer = setTimeout(sampleTick, bc.calibrationTickMs);
          }
        };
        sampleTick();
      });

      if (samples.length > 0) {
        const avgRms = samples.reduce((a, b) => a + b, 0) / samples.length;
        this.noiseFloor = avgRms;
        this.dynamicThreshold = this.computeThresholdFromNoiseFloor(avgRms);
        this.calibrated = true;
        console.info(`[BARGE-IN v2] Calibration complete: noiseFloor=${this.noiseFloor.toFixed(4)}, dynamicThreshold=${this.dynamicThreshold.toFixed(4)}`);
      }
    } catch (err) {
      console.warn('[BARGE-IN v2] Calibration skipped:', err);
    } finally {
      if (this.calibrationTimer) {
        clearTimeout(this.calibrationTimer);
        this.calibrationTimer = null;
      }
      if (proc) { try { proc.disconnect(); } catch (e) { } }
      if (source) { try { source.disconnect(); } catch (e) { } }
      if (ctx) { try { await ctx.close(); } catch (e) { } }
      if (stream) { stream.getTracks().forEach(t => t.stop()); }
    }
    return this.dynamicThreshold;
  }

  /**
   * Starts Channel B raw microphone monitoring during SPEAKING using getUserMedia,
   * AudioWorklet (UpyogVadProcessor), and Silero/Fallback VAD.
   *
   * @returns {Promise<void>}
   */
  async startMonitoring() {
    bargeLog(`startMonitoring called (autoDisabled=${this.autoDisabled}, monitoring=${this.monitoring})`);
    if (this.autoDisabled) return false;
    if (this.monitoring) return true;
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      bargeLog('getUserMedia fail: navigator.mediaDevices.getUserMedia unavailable');
      return false;
    }

    this.stopMonitoring();
    await this._ensureVadReady();
    this._resetSileroState();
    if (this._fallbackVad) this._fallbackVad.reset();

    try {
      const bc = _biBargeConst();
      const ac = _biAudioConst();
      this._mediaStream = await navigator.mediaDevices.getUserMedia(this.getMicConstraints());
      const tracks = this._mediaStream.getAudioTracks();
      const t0 = tracks[0];
      bargeLog(`getUserMedia success (tracks=${tracks.length}, readyState=${t0 ? t0.readyState : 'none'}, enabled=${t0 ? t0.enabled : false}, muted=${t0 ? t0.muted : false})`);

      const Ctx = window.AudioContext || window.webkitAudioContext;
      try {
        this._audioCtx = new Ctx({ sampleRate: this.sampleRate });
      } catch (rateErr) {
        bargeLog(`AudioContext(${this.sampleRate}) unsupported, falling back to default sampleRate:`, rateErr && rateErr.message ? rateErr.message : rateErr);
        this._audioCtx = new Ctx();
      }
      if (this._audioCtx.state === 'suspended') {
        bargeLog('AudioContext was suspended — calling resume()');
        await this._audioCtx.resume();
      }
      bargeLog(`AudioContext state=${this._audioCtx.state}, sampleRate=${this._audioCtx.sampleRate}`);

      this._sourceNode = this._audioCtx.createMediaStreamSource(this._mediaStream);

      const now = this._now();
      this.monitoring = true;
      this.isPausedCheck = false;
      this.ttsStartTime = now;
      this.lastSentenceStartTime = now;
      this.speechActiveStartTime = 0;
      this.pausedVadActiveSince = 0;
      this.silenceSince = 0;
      this.lowRmsSince = now;
      this.ambientRiseStart = 0;
      this.ambientSamples = [];
      updateBargeDebugBadge({ monitoring: true, thresh: this.dynamicThreshold });

      const handleFrame = async (frame, rms) => {
        if (!this.monitoring) return;
        this.appendRingBuffer(frame);
        if (this._inferInFlight) return;
        this._inferInFlight = true;
        try {
          const res = await this._inferVad(frame);
          if (this.monitoring) {
            this.processVadFrame(res.probability, typeof rms === 'number' ? rms : res.rms, this._now());
          }
        } finally {
          this._inferInFlight = false;
        }
      };

      let workletAttached = false;
      if (this._audioCtx.audioWorklet && typeof this._audioCtx.audioWorklet.addModule === 'function') {
        try {
          const blob = new Blob([VAD_WORKLET_CODE], { type: ac.workletBlobMimeType });
          this._workletBlobUrl = URL.createObjectURL(blob);
          await this._audioCtx.audioWorklet.addModule(this._workletBlobUrl);
          this._workletNode = new AudioWorkletNode(this._audioCtx, ac.vadProcessorName, {
            processorOptions: { targetSampleRate: this.sampleRate, frameSize: this.frameSize }
          });
          this._workletNode.port.onmessage = (event) => {
            if (event.data && event.data.frame) {
              handleFrame(event.data.frame, event.data.rms);
            }
          };
          // Connect through a zero-gain node to destination so Chromium's WebAudio graph always pulls process()
          this._muteGainNode = this._audioCtx.createGain();
          this._muteGainNode.gain.value = 0;
          this._sourceNode.connect(this._workletNode);
          this._workletNode.connect(this._muteGainNode);
          this._muteGainNode.connect(this._audioCtx.destination);
          workletAttached = true;
          bargeLog('AudioWorklet attached and connected to muted destination');
        } catch (workletErr) {
          bargeLog('AudioWorklet failed, falling back to ScriptProcessor:', workletErr && workletErr.message ? workletErr.message : workletErr);
          if (this._workletBlobUrl) {
            try { URL.revokeObjectURL(this._workletBlobUrl); } catch (e) { }
            this._workletBlobUrl = null;
          }
        }
      }

      if (!workletAttached && typeof this._audioCtx.createScriptProcessor === 'function') {
        const frameSize = this.frameSize;
        this._scriptNode = this._audioCtx.createScriptProcessor(bc.scriptProcessorBufferSize, this.channels, this.channels);
        const ratio = (this._audioCtx.sampleRate || this.sampleRate) / this.sampleRate;
        let accum = [];
        let phase = 0;
        this._scriptNode.onaudioprocess = (ev) => {
          if (!this.monitoring) return;
          const ch = ev.inputBuffer.getChannelData(0);
          for (let i = 0; i < ch.length; i++) accum.push(ch[i]);
          while (accum.length - phase >= frameSize * ratio) {
            const frame = new Float32Array(frameSize);
            let sumSq = 0;
            for (let k = 0; k < frameSize; k++) {
              const idx = Math.floor(phase + k * ratio);
              const val = accum[idx] || 0;
              frame[k] = val;
              sumSq += val * val;
            }
            phase += frameSize * ratio;
            const consumed = Math.floor(phase);
            if (consumed > 0) {
              accum.splice(0, consumed);
              phase -= consumed;
            }
            handleFrame(frame, Math.sqrt(sumSq / frameSize));
          }
        };
        this._muteGainNode = this._audioCtx.createGain();
        this._muteGainNode.gain.value = 0;
        this._sourceNode.connect(this._scriptNode);
        this._scriptNode.connect(this._muteGainNode);
        this._muteGainNode.connect(this._audioCtx.destination);
        bargeLog('ScriptProcessor attached and connected to muted destination');
      }

      return true;
    } catch (err) {
      bargeLog('getUserMedia/AudioContext fail:', err && err.name ? `${err.name}: ${err.message}` : err);
      this.stopMonitoring();
      return false;
    }
  }

  /**
   * Dynamically recalibrates noiseFloor if non-speech ambient RMS rises by >50% for 2 seconds.
   *
   * @param {number} rms - Current frame RMS.
   * @param {number} probability - Current frame VAD probability.
   * @param {number} now - Current timestamp in milliseconds.
   * @returns {void}
   */
  _updateAmbientCalibration(rms, probability, now) {
    const bc = _biBargeConst();
    // Only update ambient noise floor when NOT speech
    if (probability >= this.config.vadThreshold) {
      this.ambientRiseStart = 0;
      this.ambientSamples = [];
      return;
    }

    if (rms > this.noiseFloor * bc.ambientDriftMultiplier) {
      if (!this.ambientRiseStart) this.ambientRiseStart = now;
      this.ambientSamples.push(rms);
      if (now - this.ambientRiseStart >= bc.ambientDriftWindowMs && this.ambientSamples.length > 0) {
        const newFloor = this.ambientSamples.reduce((a, b) => a + b, 0) / this.ambientSamples.length;
        this.noiseFloor = newFloor;
        this.dynamicThreshold = this.computeThresholdFromNoiseFloor(newFloor);
        this.ambientRiseStart = 0;
        this.ambientSamples = [];
        console.info(`[BARGE-IN v2] Recalibrated ambient floor=${this.noiseFloor.toFixed(4)}, threshold=${this.dynamicThreshold.toFixed(4)}`);
      }
    } else {
      this.ambientRiseStart = 0;
      this.ambientSamples = [];
    }
  }

  /**
   * Core two-stage barge-in state machine: evaluates each VAD frame against grace period,
   * dynamicThreshold, Stage 1 softPause, and Stage 2 hardCancel or resume.
   *
   * @param {number} probability - Speech probability in [0, 1].
   * @param {number} rms - Frame RMS loudness.
   * @param {number|null} [nowOverride=null] - Optional timestamp override for deterministic tests.
   * @returns {void}
   */
  processVadFrame(probability, rms, nowOverride = null) {
    if (!this.monitoring || this.autoDisabled) return;
    const bc = _biBargeConst();
    const now = (nowOverride !== null) ? nowOverride : this._now();
    this._lastProb = probability;
    this._lastRms = rms;
    if ((now - this._lastLogAt) >= bc.debugLogThrottleMs) {
      this._lastLogAt = now;
      bargeLog(`VAD prob=${Number(probability).toFixed(3)}, RMS=${Number(rms).toFixed(4)}, dynamicThreshold=${Number(this.dynamicThreshold).toFixed(4)}, pausedCheck=${this.isPausedCheck}`);
      updateBargeDebugBadge({ monitoring: this.monitoring, prob: probability, rms: rms, thresh: this.dynamicThreshold });
    }

    // Very low mic RMS check -> gentle hint, never auto-stop
    if (rms < bc.lowRmsThreshold) {
      if (!this.lowRmsSince) this.lowRmsSince = now;
      if (!this.lowRmsHintShown && (now - this.lowRmsSince >= bc.lowRmsHintDelayMs)) {
        this.lowRmsHintShown = true;
        if (typeof this.callbacks.onMoveCloserHint === 'function') {
          this.callbacks.onMoveCloserHint();
        }
      }
    } else {
      this.lowRmsSince = now;
    }

    if (!this.isPausedCheck) {
      // Grace period after TTS start to avoid onset click and echo
      if ((now - this.ttsStartTime) < this.config.graceMs) {
        this.speechActiveStartTime = 0;
        return;
      }

      this._updateAmbientCalibration(rms, probability, now);

      const isSpeech = (probability > this.config.vadThreshold) && (rms > this.dynamicThreshold);
      if (isSpeech) {
        // Echo reference check: ignore transient spike right at TTS sentence onset
        if (!this.speechActiveStartTime && (now - this.lastSentenceStartTime) < bc.sentenceOnsetGuardMs) {
          return;
        }
        if (!this.speechActiveStartTime) {
          this.speechActiveStartTime = now;
        }
        this.lastSpeechFrameTime = now;
        if ((now - this.speechActiveStartTime) >= this.config.softPauseMs) {
          this.onVadSpeechStart(now);
        }
      } else if (this.speechActiveStartTime && (now - this.lastSpeechFrameTime) > bc.interSyllableDipMs) {
        // Allow brief inter-syllable dips without resetting the speech window
        this.speechActiveStartTime = 0;
      }
    } else {
      // Stage 2: PAUSED_CHECK — confirm or resume (require RMS > dynamicThreshold too so low-volume background speech resumes)
      if ((probability > this.config.vadThreshold) && (rms > this.dynamicThreshold)) {
        this.silenceSince = 0;
        if (!this.pausedVadActiveSince) {
          this.pausedVadActiveSince = now;
        }
        this.lastPausedSpeechTime = now;
        if ((now - this.pausedVadActiveSince) >= this.config.hardConfirmMs) {
          this.hardCancel();
        }
      } else {
        if (this.pausedVadActiveSince && (now - this.lastPausedSpeechTime) > bc.interSyllableDipMs) {
          this.pausedVadActiveSince = 0;
        }
        if (!this.silenceSince) {
          this.silenceSince = now;
        }
        this.onVadSpeechEnd(now);
      }
    }
  }

  /**
   * Marks the start of sustained speech when VAD crosses threshold.
   *
   * @param {number|null} [nowOverride=null] - Optional timestamp override.
   * @returns {void}
   */
  onVadSpeechStart(nowOverride = null) {
    if (!this.monitoring || this.isPausedCheck || this.autoDisabled) return;
    this.softPause(nowOverride);
  }

  /**
   * Clears active speech onset tracking when VAD drops below threshold.
   *
   * @param {number|null} [nowOverride=null] - Optional timestamp override.
   * @returns {void}
   */
  onVadSpeechEnd(nowOverride = null) {
    if (!this.isPausedCheck) return;
    const bc = _biBargeConst();
    const now = (nowOverride !== null) ? nowOverride : this._now();
    if (this.silenceSince && (now - this.silenceSince) >= this.config.resumeTimeoutMs && this.confirmTranscriptWords < bc.confirmMinWords) {
      this.resume();
    }
  }

  /**
   * Stage 1 (Soft Pause): pauses AudioQueue immediately at the current sentence,
   * enters PAUSED_CHECK, and schedules Stage 2 confirmation.
   *
   * @param {number|null} [nowOverride=null] - Optional timestamp override.
   * @returns {void}
   */
  softPause(nowOverride = null) {
    if (!this.monitoring || this.isPausedCheck || this.autoDisabled) return;
    const now = (nowOverride !== null) ? nowOverride : this._now();
    bargeLog('soft pause triggered=yes');
    this.isPausedCheck = true;
    this.softPauseTime = now;
    this.pausedVadActiveSince = now;
    this.silenceSince = 0;
    this.confirmTranscriptWords = 0;

    if (this.audioQueue) {
      this.audioQueue.pause();
    }
    if (typeof this.callbacks.onSoftPause === 'function') {
      this.callbacks.onSoftPause();
    }
    if (typeof this.callbacks.startConfirmRecognition === 'function') {
      this.callbacks.startConfirmRecognition();
    }

    this._clearConfirmTimers();
    this.confirmTimer = setTimeout(() => {
      if (this.isPausedCheck) {
        this.resume();
      }
    }, this.config.confirmWindowMs);
  }

  /**
   * Stage 2 confirmation handler for Web Speech API interim/final transcripts.
   * Triggers hardCancel() only if >=2 words are recognized with confidence >= 0.4.
   *
   * @param {string} transcript - Recognized speech text.
   * @param {number} [confidence=1.0] - Recognition confidence in [0, 1].
   * @returns {void}
   */
  onConfirmTranscript(transcript, confidence = 1.0) {
    if (!this.isPausedCheck) return;
    const bc = _biBargeConst();
    // Ignore low-confidence ASR transcripts when confidence score is supplied
    if (typeof confidence === 'number' && confidence > 0 && confidence < bc.confirmMinConfidence) {
      return;
    }
    const words = String(transcript || '').trim().split(/\s+/).filter(Boolean);
    this.confirmTranscriptWords = Math.max(this.confirmTranscriptWords, words.length);
    if (this.confirmTranscriptWords >= bc.confirmMinWords) {
      this.hardCancel();
    }
  }

  /**
   * Stage 2 (Hard Cancel): clears AudioQueue, stops mic monitoring, and invokes onHardCancel.
   *
   * @returns {void}
   */
  hardCancel() {
    if (!this.monitoring && !this.isPausedCheck) return;
    bargeLog('hard confirm=yes -> cancelling playback');
    this._clearConfirmTimers();
    this.isPausedCheck = false;
    this.stopMonitoring();
    if (this.audioQueue) {
      this.audioQueue.clear();
    }
    if (typeof this.callbacks.onHardCancel === 'function') {
      this.callbacks.onHardCancel();
    }
  }

  /**
   * Stage 2 (False Pause Recovery): reverses soft pause, records a false pause,
   * and resumes AudioQueue from the exact same sentence index.
   *
   * @returns {void}
   */
  resume() {
    if (!this.isPausedCheck) return;
    bargeLog('hard confirm=no, resume=yes -> resuming same sentence');
    this._clearConfirmTimers();
    this.isPausedCheck = false;
    this.speechActiveStartTime = 0;
    this.lastSpeechFrameTime = 0;
    this.pausedVadActiveSince = 0;
    this.lastPausedSpeechTime = 0;
    this.silenceSince = 0;
    this.confirmTranscriptWords = 0;

    if (typeof this.callbacks.stopConfirmRecognition === 'function') {
      this.callbacks.stopConfirmRecognition();
    }

    const disabledNow = this.recordFalsePause();
    const now = this._now();
    this.ttsStartTime = now;
    this.lastSentenceStartTime = now;

    if (this.audioQueue) {
      this.audioQueue.resume();
    }
    if (typeof this.callbacks.onResume === 'function') {
      this.callbacks.onResume(disabledNow);
    }
  }

  /**
   * Records a false pause timestamp within the sliding window and triggers
   * autoDisable() if maxFalsePausesPerMinute is reached.
   *
   * @returns {void}
   */
  recordFalsePause() {
    const bc = _biBargeConst();
    const now = this._now();
    this.falsePauseTimestamps.push(now);
    this.falsePauseTimestamps = this.falsePauseTimestamps.filter(ts => (now - ts) <= bc.falsePauseWindowMs);
    if (this.falsePauseTimestamps.length >= this.config.maxFalsePausesPerMinute) {
      this.autoDisable();
      return true;
    }
    return false;
  }

  /**
   * Disables automatic barge-in for the remainder of the session after repeated false pauses.
   *
   * @returns {void}
   */
  autoDisable() {
    if (this.autoDisabled) return;
    this.autoDisabled = true;
    bargeLog(`autoDisable=true after ${this.config.maxFalsePausesPerMinute} false pauses in ${_biBargeConst().falsePauseWindowMs / 1000}s`);
    console.warn('[BARGE-IN v2] Auto-disabled after too many false pauses in 60s; falling back to manual Tap to Interrupt.');
    this.stopMonitoring();
    if (typeof this.callbacks.onAutoDisable === 'function') {
      this.callbacks.onAutoDisable();
    }
  }

  /**
   * Clears any active Stage 2 confirmation or resume timers.
   *
   * @returns {void}
   */
  _clearConfirmTimers() {
    if (this.confirmTimer) {
      clearTimeout(this.confirmTimer);
      this.confirmTimer = null;
    }
    if (this.silencePollTimer) {
      clearTimeout(this.silencePollTimer);
      this.silencePollTimer = null;
    }
  }

  /**
   * Stops mic monitoring and releases all audio resources (AudioWorklet, AudioContext,
   * MediaStreamTracks, Blob URL, and timers).
   *
   * @returns {void}
   */
  stopMonitoring() {
    this.monitoring = false;
    this.isPausedCheck = false;
    this._inferInFlight = false;
    this._clearConfirmTimers();
    if (this.calibrationTimer) {
      clearTimeout(this.calibrationTimer);
      this.calibrationTimer = null;
    }

    if (this._workletNode) {
      try { this._workletNode.port.onmessage = null; } catch (e) { }
      try { this._workletNode.disconnect(); } catch (e) { }
      this._workletNode = null;
    }
    if (this._scriptNode) {
      try { this._scriptNode.onaudioprocess = null; } catch (e) { }
      try { this._scriptNode.disconnect(); } catch (e) { }
      this._scriptNode = null;
    }
    if (this._muteGainNode) {
      try { this._muteGainNode.disconnect(); } catch (e) { }
      this._muteGainNode = null;
    }
    updateBargeDebugBadge({ monitoring: false });
    if (this._sourceNode) {
      try { this._sourceNode.disconnect(); } catch (e) { }
      this._sourceNode = null;
    }
    if (this._workletBlobUrl) {
      try { URL.revokeObjectURL(this._workletBlobUrl); } catch (e) { }
      this._workletBlobUrl = null;
    }
    if (this._audioCtx) {
      try { this._audioCtx.close(); } catch (e) { }
      this._audioCtx = null;
    }
    if (this._mediaStream) {
      try { this._mediaStream.getTracks().forEach(t => t.stop()); } catch (e) { }
      this._mediaStream = null;
    }
  }
}

// Instantiate shared queue & controller in browser
const activeAudioQueue = new AudioQueue();
let bargeInController = null;
let confirmCapturedFinal = '';
let confirmCapturedInterim = '';
let pendingPrerollText = '';
let pendingPrerollPromise = null;

/**
 * Encodes a 16kHz Float32Array PCM buffer into a base64 WAV string for /transcribe_preroll.
 *
 * @param {Float32Array} samples - 16 kHz mono PCM samples.
 * @param {number} [sampleRate=16000] - PCM sample rate in Hz.
 * @returns {string} Base64-encoded RIFF/WAVE audio string.
 */
function encodeFloat32ToWavBase64(samples, sampleRate = _biVoiceCfg().audio.sampleRate) {
  if (!samples || samples.length === 0) return '';
  const ac = _biAudioConst();
  const channels = _biVoiceCfg().audio.channels;
  const numSamples = samples.length;
  const byteDepth = ac.pcmBytesPerSample;
  const blockAlign = channels * byteDepth;
  const byteRate = sampleRate * blockAlign;
  const dataSize = numSamples * byteDepth;
  const headerSize = ac.wavHeaderBytes;
  const buffer = new ArrayBuffer(headerSize + dataSize);
  const view = new DataView(buffer);
  const writeStr = (offset, str) => {
    for (let i = 0; i < str.length; i++) view.setUint8(offset + i, str.charCodeAt(i));
  };
  writeStr(0, 'RIFF');
  view.setUint32(4, (headerSize - 8) + dataSize, true);
  writeStr(8, 'WAVE');
  writeStr(12, 'fmt ');
  view.setUint32(16, ac.wavFmtChunkSize, true);
  view.setUint16(20, ac.wavPcmFormat, true);
  view.setUint16(22, channels, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, byteRate, true);
  view.setUint16(32, blockAlign, true);
  view.setUint16(34, ac.pcmBitsPerSample, true);
  writeStr(36, 'data');
  view.setUint32(40, dataSize, true);
  for (let i = 0; i < numSamples; i++) {
    const s = Math.max(-1, Math.min(1, samples[i]));
    view.setInt16(headerSize + i * byteDepth, s < 0 ? s * ac.int16MinScale : s * ac.int16MaxScale, true);
  }
  const bytes = new Uint8Array(buffer);
  let binary = '';
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary);
}

/**
 * Merges pre-roll Whisper transcript with live Web Speech API transcript,
 * deduplicating up to maxPrerollOverlapWords overlapping boundary words.
 *
 * @param {string} prerollText - Transcript from the pre-roll buffer.
 * @param {string} liveText - Transcript from live Web Speech API.
 * @returns {string} Combined deduplicated transcript.
 */
function mergePrerollAndLiveTranscript(prerollText, liveText) {
  const p = String(prerollText || '').trim();
  const l = String(liveText || '').trim();
  if (!p) return l;
  if (!l) return p;

  const cleanTok = (w) => w.toLowerCase().replace(/^[^\p{L}\p{N}]+|[^\p{L}\p{N}]+$/gu, '');
  const pWords = p.split(/\s+/).filter(Boolean);
  const lWords = l.split(/\s+/).filter(Boolean);
  const maxOverlap = Math.min(_biBargeConst().maxPrerollOverlapWords, pWords.length, lWords.length);

  for (let k = maxOverlap; k >= 1; k--) {
    let match = true;
    for (let i = 0; i < k; i++) {
      const pw = cleanTok(pWords[pWords.length - k + i]);
      const lw = cleanTok(lWords[i]);
      if (!pw || pw !== lw) {
        match = false;
        break;
      }
    }
    if (match) {
      return [...pWords, ...lWords.slice(k)].join(' ').trim();
    }
  }
  return `${p} ${l}`.trim();
}

/**
 * Sends the pre-roll mic ring buffer captured before hard-cancel to /transcribe_preroll
 * so the user's opening 1-2 words during barge-in are not lost while Web Speech API restarts.
 *
 * @param {Float32Array} samples - 16 kHz PCM samples extracted from the ring buffer.
 * @returns {void}
 */
function startPrerollTranscription(samples) {
  const bc = _biBargeConst();
  const vc = _biVoiceCfg();
  const ep = _biEndpoints();
  pendingPrerollText = '';
  pendingPrerollPromise = null;
  if (!samples || samples.length < bc.minPrerollSamples || typeof fetch !== 'function') return;

  const wavB64 = encodeFloat32ToWavBase64(samples, vc.audio.sampleRate);
  if (!wavB64) return;
  bargeLog(`sending preroll buffer (${samples.length} samples) to ${ep.transcribePreroll}`);
  const base = (typeof API_URL !== 'undefined') ? API_URL : '';
  const ac = (typeof AbortController !== 'undefined') ? new AbortController() : null;
  const timer = ac ? setTimeout(() => ac.abort(), bc.prerollTimeoutMs) : null;

  pendingPrerollPromise = fetch(`${base}${ep.transcribePreroll}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ audio_wav_base64: wavB64, session_id: getSessionIdSafe() }),
    signal: ac ? ac.signal : undefined
  })
    .then(r => r.ok ? r.json() : { text: '' })
    .then(d => {
      const txt = (d && d.text) ? String(d.text).trim() : '';
      pendingPrerollText = txt;
      bargeLog(`preroll ASR="${txt}"`);
      if (txt && typeof document !== 'undefined') {
        const interimText = document.getElementById('speech-preview-text');
        const interimDisplay = document.getElementById('speech-preview');
        if (interimText) {
          const merged = mergePrerollAndLiveTranscript(txt, interimText.innerText || '');
          if (merged) {
            interimText.innerText = merged;
            if (interimDisplay) interimDisplay.classList.add('show');
          }
        }
      }
      return txt;
    })
    .catch(() => '')
    .finally(() => {
      if (timer) clearTimeout(timer);
    });
}


if (typeof window !== 'undefined') {
  window.AudioQueue = AudioQueue;
  window.BargeInController = BargeInController;
  window.activeAudioQueue = activeAudioQueue;
}
if (typeof module !== 'undefined' && module.exports) {
  module.exports = { AudioQueue, BargeInController, encodeFloat32ToWavBase64, mergePrerollAndLiveTranscript };
}
