// assets/audio-asr.js — Browser-Only 16kHz Mic Capture + Silence Endpointing for Bhashini Multilingual ASR

const _asrDeps = (typeof VOICE_CONFIG === 'undefined' && typeof require === 'function')
  ? require('./constants.js')
  : null;

/**
 * Captures raw 16kHz mono microphone audio from the browser (no Web Speech API),
 * detects speech onset and end-of-utterance silence, and sends WAV audio to POST /asr
 * for Bhashini single-model multilingual transcription (Hindi, English, and Hinglish mix).
 */
class BhashiniAsrRecorder {
  /**
   * Initializes BhashiniAsrRecorder with callbacks and threshold settings from VOICE_CONFIG / constants.js.
   *
   * @param {Object} [options={}] - Lifecycle callbacks and timing options.
   */
  constructor(options = {}) {
    const voiceCfg = (typeof VOICE_CONFIG !== 'undefined') ? VOICE_CONFIG : _asrDeps.VOICE_CONFIG;
    const audioCfg = voiceCfg.audio;
    const vadCfg = voiceCfg.vad;

    this.sampleRate = options.sampleRate || audioCfg.sampleRate;
    this.channels = options.channels || audioCfg.channels;
    this.frameSize = options.frameSize || audioCfg.frameSize;
    this.silenceTimeoutMs = options.silenceTimeoutMs || vadCfg.silenceTimeoutMs;
    this.maxUtteranceMs = options.maxUtteranceMs || vadCfg.maxUtteranceMs;
    this.minSpeechMs = options.minSpeechMs || vadCfg.minSpeechMs;
    this.baseThreshold = options.speechRmsThreshold || vadCfg.speechRmsThreshold;

    this.onSpeechStart = options.onSpeechStart || null;
    this.onTranscribing = options.onTranscribing || null;
    this.onTranscript = options.onTranscript || null;
    this.onError = options.onError || null;

    this._active = false;
    this._transcribing = false;
    this._mediaStream = null;
    this._audioCtx = null;
    this._sourceNode = null;
    this._workletNode = null;
    this._muteGainNode = null;
    this._workletBlobUrl = null;
    this._fetchAbort = null;
    this._startGen = 0;

    this._preBuffer = [];
    this._maxPreFrames = (typeof options.maxPreFrames === 'number') ? options.maxPreFrames : vadCfg.maxPreFrames;
    this._utteranceFrames = [];
    this._speechStartedAt = 0;
    this._lastSpeechAt = 0;
    this._voicedMs = 0;
    this._voicedFrameCount = 0;
    this._hasSeededAudio = false;
    this._noiseFloor = (typeof options.initialNoiseFloor === 'number') ? options.initialNoiseFloor : vadCfg.initialNoiseFloor;
  }

  /**
   * Returns true while the recorder is actively listening to the microphone.
   *
   * @returns {boolean}
   */
  isActive() {
    return this._active;
  }

  /**
   * Opens 16kHz mono microphone capture and starts streaming frames for speech detection.
   * If seedSamples (e.g. barge-in pre-roll audio) is provided, prepends it to the utterance
   * so opening words spoken during interruption are never lost.
   *
   * @param {Float32Array|null} [seedSamples=null] - Optional pre-roll 16kHz PCM audio buffer.
   * @returns {Promise<void>}
   */
  async start(seedSamples = null) {
    if (this._active) return false;

    this._active = true;
    const startGen = this._startGen;
    this._transcribing = false;
    this._preBuffer = [];
    if (seedSamples && seedSamples.length >= this.frameSize) {
      const now = performance.now();
      this._utteranceFrames = [new Float32Array(seedSamples)];
      this._speechStartedAt = now;
      this._lastSpeechAt = now;
      this._hasSeededAudio = true;
      this._voicedMs = (seedSamples.length / this.sampleRate) * 1000;
      this._voicedFrameCount = Math.max(1, Math.round(seedSamples.length / this.frameSize));
      console.info(`[BHASHINI ASR] Seeded utterance with ${seedSamples.length} pre-roll samples (${(seedSamples.length / this.sampleRate).toFixed(2)}s)`);
      if (typeof this.onSpeechStart === 'function') this.onSpeechStart();
    } else {
      this._utteranceFrames = [];
      this._speechStartedAt = 0;
      this._lastSpeechAt = 0;
      this._hasSeededAudio = false;
      this._voicedMs = 0;
      this._voicedFrameCount = 0;
    }

    let acquiredStream = null;
    let acquiredCtx = null;
    let acquiredSource = null;
    let acquiredWorklet = null;
    let acquiredGain = null;
    let acquiredBlobUrl = null;

    const releaseAcquired = () => {
      if (acquiredWorklet) {
        try { acquiredWorklet.port.onmessage = null; } catch (e) { }
        try { acquiredWorklet.disconnect(); } catch (e) { }
        acquiredWorklet = null;
      }
      if (acquiredGain) {
        try { acquiredGain.disconnect(); } catch (e) { }
        acquiredGain = null;
      }
      if (acquiredSource) {
        try { acquiredSource.disconnect(); } catch (e) { }
        acquiredSource = null;
      }
      if (acquiredBlobUrl) {
        try { URL.revokeObjectURL(acquiredBlobUrl); } catch (e) { }
        acquiredBlobUrl = null;
      }
      if (acquiredCtx) {
        try { acquiredCtx.close(); } catch (e) { }
        acquiredCtx = null;
      }
      if (acquiredStream) {
        try { acquiredStream.getTracks().forEach(t => t.stop()); } catch (e) { }
        acquiredStream = null;
      }
    };

    console.info('[BHASHINI ASR] Starting browser 16kHz mic capture (no Web Speech API)');
    try {
      if (typeof navigator === 'undefined' || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        const unsupErr = new Error('getUserMedia is not supported in this browser');
        unsupErr.code = 'AUDIO_CAPTURE_UNSUPPORTED';
        throw unsupErr;
      }

      const audioConst = (typeof AUDIO_CONSTANTS !== 'undefined') ? AUDIO_CONSTANTS : _asrDeps.AUDIO_CONSTANTS;
      acquiredStream = await navigator.mediaDevices.getUserMedia({
        audio: Object.assign({}, audioConst.micConstraints, {
          channelCount: this.channels,
          sampleRate: this.sampleRate
        })
      });
      if (this._startGen !== startGen || !this._active) {
        releaseAcquired();
        return false;
      }
      this._mediaStream = acquiredStream;

      const AudioCtx = (typeof window !== 'undefined') ? (window.AudioContext || window.webkitAudioContext) : null;
      if (!AudioCtx) {
        const ctxErr = new Error('AudioContext is not supported in this browser');
        ctxErr.code = 'AUDIOCONTEXT_UNSUPPORTED';
        throw ctxErr;
      }
      try {
        acquiredCtx = new AudioCtx({ sampleRate: this.sampleRate });
      } catch (rateErr) {
        console.warn(`[BHASHINI ASR] AudioContext({sampleRate:${this.sampleRate}}) unsupported, falling back to default rate:`, rateErr);
        acquiredCtx = new AudioCtx();
      }
      this._audioCtx = acquiredCtx;

      if (acquiredCtx.state === 'suspended') {
        await acquiredCtx.resume();
        if (this._startGen !== startGen || !this._active) {
          releaseAcquired();
          return false;
        }
      }

      acquiredSource = acquiredCtx.createMediaStreamSource(acquiredStream);
      this._sourceNode = acquiredSource;

      if (acquiredCtx.audioWorklet && typeof VAD_WORKLET_CODE !== 'undefined') {
        const audioConst = (typeof AUDIO_CONSTANTS !== 'undefined') ? AUDIO_CONSTANTS : _asrDeps.AUDIO_CONSTANTS;
        const blob = new Blob([VAD_WORKLET_CODE], { type: audioConst.workletBlobMimeType });
        acquiredBlobUrl = URL.createObjectURL(blob);
        this._workletBlobUrl = acquiredBlobUrl;
        await acquiredCtx.audioWorklet.addModule(acquiredBlobUrl);
        if (this._startGen !== startGen || !this._active) {
          releaseAcquired();
          return false;
        }

        acquiredWorklet = new AudioWorkletNode(acquiredCtx, audioConst.vadProcessorName, {
          processorOptions: { targetSampleRate: this.sampleRate, frameSize: this.frameSize }
        });
        acquiredWorklet.port.onmessage = (ev) => {
          if (!this._active || this._transcribing || this._startGen !== startGen) return;
          const data = ev.data;
          if (data && data.frame) {
            this._handleFrame(data.frame, data.rms || 0);
          }
        };
        // Connect through a zero-gain node to destination so Chromium always pulls AudioWorklet.process()
        acquiredGain = acquiredCtx.createGain();
        acquiredGain.gain.value = 0;
        acquiredSource.connect(acquiredWorklet);
        acquiredWorklet.connect(acquiredGain);
        acquiredGain.connect(acquiredCtx.destination);

        this._workletNode = acquiredWorklet;
        this._muteGainNode = acquiredGain;
        return true;
      } else {
        const workletErr = new Error('AudioWorklet unavailable for BhashiniAsrRecorder');
        workletErr.code = 'AUDIOWORKLET_UNSUPPORTED';
        throw workletErr;
      }
    } catch (err) {
      const wasStoppedExternally = (this._startGen !== startGen);
      releaseAcquired();
      if (!wasStoppedExternally) {
        console.error('[BHASHINI ASR] Failed to start mic capture:', err);
        this.stop();
        if (typeof this.onError === 'function') this.onError(err);
      }
      return false;
    }
  }

  /**
   * Processes a 512-sample 16kHz audio frame, tracking speech onset and silence end.
   *
   * @param {Float32Array} frame - 16kHz PCM audio frame.
   * @param {number} rms - Frame RMS loudness.
   * @returns {void}
   */
  _handleFrame(frame, rms) {
    const asrConst = (typeof ASR_CONSTANTS !== 'undefined') ? ASR_CONSTANTS : _asrDeps.ASR_CONSTANTS;
    const now = performance.now();
    const frameMs = (frame.length / Math.max(1, this.sampleRate)) * 1000;
    const threshold = Math.max(this.baseThreshold, this._noiseFloor * asrConst.noiseFloorMultiplier);
    const isSpeech = rms > threshold;

    if (!this._speechStartedAt) {
      if (!isSpeech) {
        this._noiseFloor = asrConst.noiseFloorDecay * this._noiseFloor + asrConst.noiseFloorAlpha * rms;
      }
      this._preBuffer.push(new Float32Array(frame));
      if (this._preBuffer.length > this._maxPreFrames) {
        this._preBuffer.shift();
      }
      if (isSpeech) {
        this._speechStartedAt = now;
        this._lastSpeechAt = now;
        this._voicedMs = frameMs;
        this._voicedFrameCount = 1;
        this._utteranceFrames = [...this._preBuffer];
        this._preBuffer = [];
        console.info(`[BHASHINI ASR] Speech onset detected (rms=${rms.toFixed(4)} > thr=${threshold.toFixed(4)})`);
        if (typeof this.onSpeechStart === 'function') this.onSpeechStart();
      }
      return;
    }

    this._utteranceFrames.push(new Float32Array(frame));
    if (isSpeech) {
      this._lastSpeechAt = now;
      this._voicedMs += frameMs;
      this._voicedFrameCount += 1;
    }

    const silenceMs = now - this._lastSpeechAt;
    const totalMs = now - this._speechStartedAt;
    if (silenceMs >= this.silenceTimeoutMs || totalMs >= this.maxUtteranceMs) {
      const speechSpanMs = this._lastSpeechAt - this._speechStartedAt;
      const effectiveSpeechMs = Math.max(speechSpanMs, this._voicedMs);
      const isShortGenuineSpeech = (
        this._voicedFrameCount >= asrConst.shortSpeechMinFrames &&
        this._voicedMs >= asrConst.shortSpeechMinMs
      );
      if (!this._hasSeededAudio && effectiveSpeechMs < this.minSpeechMs && !isShortGenuineSpeech) {
        this._speechStartedAt = 0;
        this._lastSpeechAt = 0;
        this._voicedMs = 0;
        this._voicedFrameCount = 0;
        this._utteranceFrames = [];
        return;
      }
      this._flushUtterance();
    }
  }

  /**
   * Concatenates recorded frames into a 16kHz WAV payload and sends it to POST /asr.
   *
   * @returns {Promise<void>}
   */
  async _flushUtterance() {
    if (!this._active || this._transcribing) return;
    const asrConst = (typeof ASR_CONSTANTS !== 'undefined') ? ASR_CONSTANTS : _asrDeps.ASR_CONSTANTS;
    const audioConst = (typeof AUDIO_CONSTANTS !== 'undefined') ? AUDIO_CONSTANTS : _asrDeps.AUDIO_CONSTANTS;
    const endpoints = (typeof API_ENDPOINTS !== 'undefined') ? API_ENDPOINTS : _asrDeps.API_ENDPOINTS;

    const frames = this._utteranceFrames;
    this._utteranceFrames = [];
    this._speechStartedAt = 0;
    this._lastSpeechAt = 0;
    this._hasSeededAudio = false;
    this._voicedMs = 0;
    this._voicedFrameCount = 0;

    let totalLen = 0;
    for (const f of frames) totalLen += f.length;
    const minSamples = Math.round(this.sampleRate * asrConst.minUtteranceSec);
    if (totalLen < minSamples) return;

    const merged = new Float32Array(totalLen);
    let offset = 0;
    for (const f of frames) {
      merged.set(f, offset);
      offset += f.length;
    }

    const wavB64 = (typeof encodeFloat32ToWavBase64 === 'function')
      ? encodeFloat32ToWavBase64(merged, this.sampleRate)
      : '';
    if (!wavB64) return;

    this._transcribing = true;
    if (typeof this.onTranscribing === 'function') this.onTranscribing();

    const base = (typeof API_URL !== 'undefined') ? API_URL : '';
    const sid = (typeof getSessionIdSafe === 'function') ? getSessionIdSafe() : audioConst.defaultSessionId;
    this._fetchAbort = (typeof AbortController !== 'undefined') ? new AbortController() : null;

    console.info(`[BHASHINI ASR] Sending ${merged.length} samples (${(merged.length / this.sampleRate).toFixed(2)}s) to POST ${endpoints.asr}`);
    try {
      const resp = await fetch(`${base}${endpoints.asr}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          audio_wav_base64: wavB64,
          session_id: sid
        }),
        signal: this._fetchAbort ? this._fetchAbort.signal : undefined
      });
      let data = null;
      try {
        data = await resp.json();
      } catch (_) {
        data = null;
      }
      this._fetchAbort = null;
      this._transcribing = false;
      if (!this._active) return;

      if (!resp.ok || (data && data.error)) {
        const asrErr = new Error((data && data.error) ? `ASR error: ${data.error}` : `ASR HTTP ${resp.status}`);
        asrErr.code = (data && data.error) ? String(data.error) : `ASR_HTTP_${resp.status}`;
        asrErr.status = resp.status;
        console.warn(`[BHASHINI ASR] Server/upstream ASR error (${asrErr.code}, HTTP ${resp.status})`);
        if (typeof this.onError === 'function') this.onError(asrErr);
        return;
      }

      const text = (data && data.text) ? String(data.text).trim() : '';
      const lang = (data && data.lang) ? String(data.lang) : audioConst.defaultLang;
      console.info(`[BHASHINI ASR] Transcript ready (len=${text.length}, lang=${lang}, asr_ms=${data ? data.asr_ms : 0})`);
      if (typeof this.onTranscript === 'function') {
        this.onTranscript(text, lang);
      }
    } catch (err) {
      this._fetchAbort = null;
      this._transcribing = false;
      if (err && err.name === 'AbortError') return;
      console.warn('[BHASHINI ASR] Transcription request failed:', err);
      if (typeof this.onError === 'function') this.onError(err);
    }
  }

  /**
   * Stops mic capture, aborts any in-flight /asr request, and releases all audio resources.
   *
   * @returns {void}
   */
  stop() {
    this._startGen++;
    this._active = false;
    this._transcribing = false;
    this._preBuffer = [];
    this._utteranceFrames = [];
    this._speechStartedAt = 0;
    this._lastSpeechAt = 0;
    this._hasSeededAudio = false;
    this._voicedMs = 0;
    this._voicedFrameCount = 0;

    if (this._fetchAbort) {
      try { this._fetchAbort.abort(); } catch (e) { }
      this._fetchAbort = null;
    }
    if (this._workletNode) {
      try { this._workletNode.port.onmessage = null; } catch (e) { }
      try { this._workletNode.disconnect(); } catch (e) { }
      this._workletNode = null;
    }
    if (this._muteGainNode) {
      try { this._muteGainNode.disconnect(); } catch (e) { }
      this._muteGainNode = null;
    }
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

if (typeof window !== 'undefined') {
  window.BhashiniAsrRecorder = BhashiniAsrRecorder;
}
if (typeof module !== 'undefined' && module.exports) {
  module.exports = { BhashiniAsrRecorder };
}

