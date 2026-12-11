// assets/vad/vad-worklet.js — AudioWorkletProcessor emitting 16kHz 512-sample frames
class UpyogVadProcessor extends AudioWorkletProcessor {
  constructor(options) {
    super();
    const opts = (options && options.processorOptions) || {};
    this.targetRate = opts.targetSampleRate || 16000;
    this.frameSize = opts.frameSize || 512;
    this.sourceRate = sampleRate || 16000;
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

    if (Math.abs(this.ratio - 1) < 0.01) {
      for (let i = 0; i < channel.length; i++) {
        this._outBuffer[this._outIdx++] = channel[i];
        if (this._outIdx >= this.frameSize) {
          this._emitFrame();
        }
      }
    } else {
      // Linear resampling from sourceRate -> 16000 Hz
      for (let i = 0; i < channel.length; i++) {
        this._accum.push(channel[i]);
      }
      while (this._phase + 1 < this._accum.length) {
        const idx0 = Math.floor(this._phase);
        const frac = this._phase - idx0;
        const s0 = this._accum[idx0];
        const s1 = this._accum[idx0 + 1];
        this._outBuffer[this._outIdx++] = s0 + (s1 - s0) * frac;
        this._phase += this.ratio;
        if (this._outIdx >= this.frameSize) {
          this._emitFrame();
        }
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

registerProcessor('upyog-vad-processor', UpyogVadProcessor);
