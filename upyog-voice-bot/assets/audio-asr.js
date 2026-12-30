// assets/audio-asr.js — Browser-Only 16kHz Mic Capture + Silence Endpointing for Bhashini Multilingual ASR

/**
 * Captures raw 16kHz mono microphone audio from the browser (no Web Speech API),
 * detects speech onset and end-of-utterance silence, and sends WAV audio to POST /asr
 * for Bhashini single-model multilingual transcription (Hindi, English, and Hinglish mix).
 */
class BhashiniAsrRecorder {
  /**
   * Initializes BhashiniAsrRecorder with callbacks and threshold settings.
   *
   * @param {Object} [options={}] - Lifecycle callbacks and timing options.
   */
  constructor(options = {}) {
    this.sampleRate = options.sampleRate || (typeof BHASHINI_ASR !== 'undefined' ? BHASHINI_ASR.sampleRate : 16000);
    this.silenceTimeoutMs = options.silenceTimeoutMs || (typeof BHASHINI_ASR !== 'undefined' ? BHASHINI_ASR.silenceTimeoutMs : 1400);
    this.maxUtteranceMs = options.maxUtteranceMs || (typeof BHASHINI_ASR !== 'undefined' ? BHASHINI_ASR.maxUtteranceMs : 12000);
    this.minSpeechMs = options.minSpeechMs || (typeof BHASHINI_ASR !== 'undefined' ? BHASHINI_ASR.minSpeechMs : 250);
    this.baseThreshold = options.speechRmsThreshold || (typeof BHASHINI_ASR !== 'undefined' ? BHASHINI_ASR.speechRmsThreshold : 0.015);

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
    this._workletBlobUrl = null;
    this._fetchAbort = null;

    this._preBuffer = [];
    this._maxPreFrames = 12; // ~384ms at 512 samples / 16kHz
    this._utteranceFrames = [];
    this._speechStartedAt = 0;
    this._lastSpeechAt = 0;
    this._noiseFloor = 0.006;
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
    if (this._active) return;
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      throw new Error('getUserMedia is not supported in this browser');
    }

    this._active = true;
    this._transcribing = false;
    this._preBuffer = [];
    if (seedSamples && seedSamples.length >= 512) {
      const now = performance.now();
      this._utteranceFrames = [new Float32Array(seedSamples)];
      this._speechStartedAt = now;
      this._lastSpeechAt = now;
      console.info(`[BHASHINI ASR] Seeded utterance with ${seedSamples.length} pre-roll samples (${(seedSamples.length / this.sampleRate).toFixed(2)}s)`);
      if (typeof this.onSpeechStart === 'function') this.onSpeechStart();
    } else {
      this._utteranceFrames = [];
      this._speechStartedAt = 0;
      this._lastSpeechAt = 0;
    }

    console.info('[BHASHINI ASR] Starting browser 16kHz mic capture (no Web Speech API)');
    try {
      this._mediaStream = await navigator.mediaDevices.getUserMedia({
        audio: {
          echoCancellation: true,
          noiseSuppression: true,
          autoGainControl: false,
          channelCount: 1,
          sampleRate: this.sampleRate
        }
      });

      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      this._audioCtx = new AudioCtx({ sampleRate: this.sampleRate });
      if (this._audioCtx.state === 'suspended') {
        await this._audioCtx.resume();
      }
      this._sourceNode = this._audioCtx.createMediaStreamSource(this._mediaStream);

      if (this._audioCtx.audioWorklet && typeof VAD_WORKLET_CODE !== 'undefined') {
        const blob = new Blob([VAD_WORKLET_CODE], { type: 'application/javascript' });
        this._workletBlobUrl = URL.createObjectURL(blob);
        await this._audioCtx.audioWorklet.addModule(this._workletBlobUrl);
        this._workletNode = new AudioWorkletNode(this._audioCtx, 'upyog-vad-processor', {
          processorOptions: { targetSampleRate: this.sampleRate, frameSize: 512 }
        });
        this._workletNode.port.onmessage = (ev) => {
          if (!this._active || this._transcribing) return;
          const data = ev.data;
          if (data && data.frame) {
            this._handleFrame(data.frame, data.rms || 0);
          }
        };
        this._sourceNode.connect(this._workletNode);
      } else {
        throw new Error('AudioWorklet unavailable for BhashiniAsrRecorder');
      }
    } catch (err) {
      console.error('[BHASHINI ASR] Failed to start mic capture:', err);
      this.stop();
      if (typeof this.onError === 'function') this.onError(err);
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
    const now = performance.now();
    const threshold = Math.max(this.baseThreshold, this._noiseFloor * 2.5);
    const isSpeech = rms > threshold;

    if (!this._speechStartedAt) {
      if (!isSpeech) {
        this._noiseFloor = 0.96 * this._noiseFloor + 0.04 * rms;
      }
      this._preBuffer.push(new Float32Array(frame));
      if (this._preBuffer.length > this._maxPreFrames) {
        this._preBuffer.shift();
      }
      if (isSpeech) {
        this._speechStartedAt = now;
        this._lastSpeechAt = now;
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
    }

    const silenceMs = now - this._lastSpeechAt;
    const totalMs = now - this._speechStartedAt;
    if (silenceMs >= this.silenceTimeoutMs || totalMs >= this.maxUtteranceMs) {
      const speechMs = this._lastSpeechAt - this._speechStartedAt;
      if (speechMs < this.minSpeechMs) {
        this._speechStartedAt = 0;
        this._lastSpeechAt = 0;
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
    const frames = this._utteranceFrames;
    this._utteranceFrames = [];
    this._speechStartedAt = 0;
    this._lastSpeechAt = 0;

    let totalLen = 0;
    for (const f of frames) totalLen += f.length;
    if (totalLen < 1600) return;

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
    const sid = (typeof getSessionIdSafe === 'function') ? getSessionIdSafe() : 'default';
    this._fetchAbort = (typeof AbortController !== 'undefined') ? new AbortController() : null;

    console.info(`[BHASHINI ASR] Sending ${merged.length} samples (${(merged.length / this.sampleRate).toFixed(2)}s) to POST /asr`);
    try {
      const resp = await fetch(`${base}/asr`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          audio_wav_base64: wavB64,
          session_id: sid
        }),
        signal: this._fetchAbort ? this._fetchAbort.signal : undefined
      });
      const data = await resp.json();
      this._fetchAbort = null;
      this._transcribing = false;
      if (!this._active) return;

      const text = (data && data.text) ? String(data.text).trim() : '';
      const lang = (data && data.lang) ? String(data.lang) : 'en';
      console.info(`[BHASHINI ASR] Received transcript: "${text}" (lang=${lang}, asr_ms=${data ? data.asr_ms : 0})`);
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
    this._active = false;
    this._transcribing = false;
    this._preBuffer = [];
    this._utteranceFrames = [];
    this._speechStartedAt = 0;
    this._lastSpeechAt = 0;

    if (this._fetchAbort) {
      try { this._fetchAbort.abort(); } catch (e) { }
      this._fetchAbort = null;
    }
    if (this._workletNode) {
      try { this._workletNode.port.onmessage = null; } catch (e) { }
      try { this._workletNode.disconnect(); } catch (e) { }
      this._workletNode = null;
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

