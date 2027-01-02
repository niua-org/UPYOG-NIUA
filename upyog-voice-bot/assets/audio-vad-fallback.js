// assets/audio-vad-fallback.js — Local Energy + Zero-Crossing + Spectral Flux VAD Fallback
// Used automatically if Silero ONNX / onnxruntime-web fails to load or initialize.

(function (global) {
  'use strict';

  const _vadDeps = (typeof VOICE_CONFIG === 'undefined' && typeof require === 'function')
    ? require('./constants.js')
    : null;
  const _getVadConst = () => (typeof VAD_FALLBACK_CONSTANTS !== 'undefined')
    ? VAD_FALLBACK_CONSTANTS
    : _vadDeps.VAD_FALLBACK_CONSTANTS;
  const _getVoiceCfg = () => (typeof VOICE_CONFIG !== 'undefined')
    ? VOICE_CONFIG
    : _vadDeps.VOICE_CONFIG;

  /**
   * Local signal-processing Voice Activity Detector (RMS energy + Zero-Crossing Rate +
   * 256-point FFT spectral flux) used automatically when Silero ONNX/WASM is unavailable.
   */
  class FallbackSpectralVAD {
    /**
     * Initializes FFT Hann window and precomputed radix-2 sin/cos lookup tables.
     *
     * @param {Object} [options={}] - Sample rate and FFT size overrides.
     */
    constructor(options = {}) {
      const vadConst = _getVadConst();
      const voiceCfg = _getVoiceCfg();
      this.sampleRate = options.sampleRate || voiceCfg.audio.sampleRate;
      this.fftSize = options.fftSize || vadConst.fftSize;
      this.prevMagnitudes = null;
      this.smoothedFlux = 0;
      this.hannWindow = new Float32Array(this.fftSize);
      for (let i = 0; i < this.fftSize; i++) {
        this.hannWindow[i] = 0.5 * (1 - Math.cos((2 * Math.PI * i) / (this.fftSize - 1)));
      }
      // Precompute sin/cos tables for 256-point radix-2 FFT
      this._cosTable = new Float32Array(this.fftSize / 2);
      this._sinTable = new Float32Array(this.fftSize / 2);
      for (let i = 0; i < this.fftSize / 2; i++) {
        const angle = (-2 * Math.PI * i) / this.fftSize;
        this._cosTable[i] = Math.cos(angle);
        this._sinTable[i] = Math.sin(angle);
      }
      if (typeof console !== 'undefined' && console.info) {
        console.info(`[VAD FALLBACK] Initialized FallbackSpectralVAD (sampleRate=${this.sampleRate}, fftSize=${this.fftSize})`);
      }
    }

    /**
     * Resets previous frame magnitudes and smoothed spectral flux between turns.
     *
     * @returns {void}
     */
    reset() {
      this.prevMagnitudes = null;
      this.smoothedFlux = 0;
    }

    /**
     * Computes Root Mean Square (RMS) loudness of a 16 kHz PCM audio frame.
     *
     * @param {Float32Array} frame - Audio frame samples.
     * @returns {number} RMS amplitude.
     */
    computeRMS(frame) {
      if (!frame || frame.length === 0) return 0;
      let sum = 0;
      for (let i = 0; i < frame.length; i++) {
        const v = frame[i];
        sum += v * v;
      }
      return Math.sqrt(sum / frame.length);
    }

    /**
     * Computes Zero-Crossing Rate (ZCR) to help distinguish speech from steady hums.
     *
     * @param {Float32Array} frame - Audio frame samples.
     * @returns {number} Normalized zero-crossing rate in [0, 1].
     */
    computeZeroCrossingRate(frame) {
      if (!frame || frame.length < 2) return 0;
      let crossings = 0;
      for (let i = 1; i < frame.length; i++) {
        if ((frame[i - 1] >= 0 && frame[i] < 0) || (frame[i - 1] < 0 && frame[i] >= 0)) {
          crossings++;
        }
      }
      return crossings / (frame.length - 1);
    }

    /**
     * Applies a Hann window and computes half-spectrum magnitudes via 256-point radix-2 FFT.
     *
     * @param {Float32Array} frame - Time-domain 16 kHz PCM samples.
     * @returns {Float32Array} Magnitude values for bins [0..fftSize/2 - 1].
     */
    _computeMagnitudes(frame) {
      const N = this.fftSize;
      const real = new Float32Array(N);
      const imag = new Float32Array(N);
      const copyLen = Math.min(frame.length, N);
      for (let i = 0; i < copyLen; i++) {
        real[i] = frame[i] * this.hannWindow[i];
      }

      // Bit-reversal permutation
      let j = 0;
      for (let i = 0; i < N; i++) {
        if (i < j) {
          const tr = real[i];
          real[i] = real[j];
          real[j] = tr;
        }
        let m = N >> 1;
        while (m >= 1 && j >= m) {
          j -= m;
          m >>= 1;
        }
        j += m;
      }

      // Cooley-Tukey radix-2 FFT
      for (let size = 2; size <= N; size <<= 1) {
        const half = size >> 1;
        const step = N / size;
        for (let i = 0; i < N; i += size) {
          for (let k = 0; k < half; k++) {
            const idx = k * step;
            const c = this._cosTable[idx];
            const s = this._sinTable[idx];
            const tr = real[i + k + half] * c - imag[i + k + half] * s;
            const ti = real[i + k + half] * s + imag[i + k + half] * c;
            real[i + k + half] = real[i + k] - tr;
            imag[i + k + half] = imag[i + k] - ti;
            real[i + k] += tr;
            imag[i + k] += ti;
          }
        }
      }

      const halfBins = N >> 1;
      const mags = new Float32Array(halfBins);
      for (let k = 0; k < halfBins; k++) {
        mags[k] = Math.sqrt(real[k] * real[k] + imag[k] * imag[k]);
      }
      return mags;
    }

    /**
     * Computes speech-band energy ratio (300Hz-3400Hz) and half-wave rectified spectral flux
     * to distinguish dynamic human speech from steady background hums (fan/AC).
     *
     * @param {Float32Array} frame - Time-domain 16 kHz PCM samples.
     * @returns {{speechBandRatio: number, spectralFlux: number, smoothedFlux: number}} Spectral features.
     */
    computeSpectralFeatures(frame) {
      const vadConst = _getVadConst();
      const mags = this._computeMagnitudes(frame);
      const binHz = this.sampleRate / this.fftSize;
      const speechLowBin = Math.max(1, Math.floor(vadConst.speechBandLowHz / binHz));
      const speechHighBin = Math.min(mags.length - 1, Math.ceil(vadConst.speechBandHighHz / binHz));

      let totalEnergy = 0;
      let speechEnergy = 0;
      let flux = 0;

      for (let k = 1; k < mags.length; k++) {
        const m = mags[k];
        const e = m * m;
        totalEnergy += e;
        if (k >= speechLowBin && k <= speechHighBin) {
          speechEnergy += e;
          if (this.prevMagnitudes) {
            const diff = m - this.prevMagnitudes[k];
            if (diff > 0) flux += diff;
          }
        }
      }

      this.prevMagnitudes = mags;
      const speechBandRatio = totalEnergy > 1e-9 ? speechEnergy / totalEnergy : 0;
      this.smoothedFlux = vadConst.fluxSmoothingPrev * this.smoothedFlux + vadConst.fluxSmoothingCurr * flux;

      return {
        speechBandRatio,
        spectralFlux: flux,
        smoothedFlux: this.smoothedFlux
      };
    }

    /**
     * Scores a 16 kHz audio frame using RMS energy, ZCR, 300-3400 Hz band ratio,
     * and spectral flux to estimate speech probability when Silero ONNX is unavailable.
     *
     * @param {Float32Array} frame - Audio frame samples.
     * @param {number} [noiseFloor] - Calibrated ambient RMS noise floor.
     * @returns {Promise<{probability: number, rms: number, zcr: number, speechBandRatio: number, spectralFlux: number}>}
     */
    async processFrame(frame, noiseFloor) {
      const vadConst = _getVadConst();
      const effectiveFloor = (typeof noiseFloor === 'number' && noiseFloor > 0) ? noiseFloor : vadConst.defaultNoiseFloor;
      const rms = this.computeRMS(frame);
      const zcr = this.computeZeroCrossingRate(frame);
      const { speechBandRatio, spectralFlux } = this.computeSpectralFeatures(frame);

      const safeFloor = Math.max(vadConst.minSafeFloor, effectiveFloor);
      const energyRatio = rms / safeFloor;

      // Energy score: rises smoothly once RMS exceeds noise floor threshold
      const energyScore = Math.max(0, Math.min(1, (energyRatio - vadConst.energyRatioFloor) / vadConst.energyRatioSpan));

      // ZCR score: human voiced speech typically falls within [zcrMin, zcrMax]
      let zcrScore = 0;
      if (zcr >= vadConst.zcrMin && zcr <= vadConst.zcrMax) {
        zcrScore = 1.0;
      } else if (zcr < vadConst.zcrMin) {
        zcrScore = zcr / vadConst.zcrMin;
      } else {
        zcrScore = Math.max(0, 1 - (zcr - vadConst.zcrMax) / vadConst.zcrUpperSpan);
      }

      // Speech band ratio score (300Hz-3400Hz concentration)
      const bandScore = Math.max(0, Math.min(1, (speechBandRatio - vadConst.bandRatioFloor) / vadConst.bandRatioSpan));

      // Spectral flux score (distinguishes dynamic speech from steady fan/AC hum)
      const fluxScore = Math.max(0, Math.min(1, spectralFlux / vadConst.fluxNormMax));

      let probability = 0;
      if (energyScore > vadConst.minEnergyGate) {
        probability = (
          (vadConst.weightEnergy * energyScore) +
          (vadConst.weightBand * bandScore) +
          (vadConst.weightZcr * zcrScore) +
          (vadConst.weightFlux * fluxScore)
        );
        // Penalize steady low-flux noise (fan / TV drone)
        if (fluxScore < vadConst.steadyNoiseFluxGate && bandScore < vadConst.steadyNoiseBandGate) {
          probability *= vadConst.steadyNoisePenalty;
        }
      }

      probability = Math.max(0, Math.min(1, probability));
      return { probability, rms, zcr, speechBandRatio, spectralFlux };
    }
  }

  global.FallbackSpectralVAD = FallbackSpectralVAD;
  if (typeof module !== 'undefined' && module.exports) {
    module.exports = { FallbackSpectralVAD };
  }
})(typeof window !== 'undefined' ? window : globalThis);
