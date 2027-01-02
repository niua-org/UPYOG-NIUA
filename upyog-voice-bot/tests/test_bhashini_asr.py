"""
Unit tests for single-model multilingual Bhashini ASR, Hinglish normalization, and /asr endpoint guards.
"""

import base64
import io
import os
import subprocess
import sys
import unittest
from unittest.mock import MagicMock, patch

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if PROJECT_ROOT not in sys.path:
    sys.path.insert(0, PROJECT_ROOT)

from app import app
from services.voice_service import transcribe_bhashini_asr, _normalize_asr_to_hinglish


_VALID_TEST_WAV = b"RIFF\x00\x00\x00\x00WAVEfmt " + b"\x00" * 200


class TestBhashiniSingleMultilingualAsr(unittest.TestCase):
    """Tests single-model Bhashini ASR, LLM Hinglish normalization, and /asr endpoint security."""

    def _mock_bhashini_resp(self, text: str):
        resp = MagicMock()
        resp.status_code = 200
        resp.json.return_value = {
            "pipelineResponse": [{"output": [{"source": text}]}]
        }
        return resp

    def test_single_model_english_output(self):
        """Verifies English utterances are transcribed by the single multilingual ASR model."""
        fake_wav = b"RIFF" + b"\x00" * 200
        with patch("services.voice_service.requests.post", return_value=self._mock_bhashini_resp("what is upyog")) as mock_post:
            res = transcribe_bhashini_asr(fake_wav)
            self.assertEqual(mock_post.call_count, 1)
            payload = mock_post.call_args.kwargs["json"]
            self.assertEqual(len(payload["pipelineTasks"]), 1)
            self.assertEqual(payload["pipelineTasks"][0]["taskType"], "asr")
            self.assertIn("transliteration", payload["pipelineTasks"][0]["config"]["postProcessors"])
            self.assertEqual(res["text"], "what is upyog")
            self.assertEqual(res["lang"], "en")

    def test_single_model_hindi_converted_to_hinglish_output(self):
        """Verifies Devanagari Hindi ASR output falls back to offline Romanized Hinglish when LLM is off."""
        fake_wav = b"RIFF" + b"\x00" * 200
        with patch("services.voice_service.requests.post", return_value=self._mock_bhashini_resp("मेरा पानी का बिल बताओ")) as mock_post, \
             patch("services.llm_client.get_llm_client", return_value=MagicMock(is_configured=MagicMock(return_value=False))):
            res = transcribe_bhashini_asr(fake_wav)
            self.assertEqual(mock_post.call_count, 1)
            self.assertFalse(any("\u0900" <= c <= "\u097f" for c in res["text"]))
            self.assertIn("mera", res["text"].lower())
            self.assertEqual(res["lang"], "hi")

    def test_single_model_devanagari_english_restored_via_llm_normalizer(self):
        """Verifies phonetic Devanagari English phrases are restored cleanly via LLM normalization."""
        fake_wav = b"RIFF" + b"\x00" * 200
        mock_llm_resp = MagicMock()
        mock_llm_resp.choices = [MagicMock(message=MagicMock(content="What is the purpose of UPYOG"))]
        mock_client = MagicMock()
        mock_client.is_configured.return_value = True
        mock_client.create_completion.return_value = mock_llm_resp

        with patch("services.voice_service.requests.post", return_value=self._mock_bhashini_resp("व्हाट इज़ द पर्पस ऑफ़ उपयोग")), \
             patch("services.llm_client.get_llm_client", return_value=mock_client):
            res = transcribe_bhashini_asr(fake_wav)
            self.assertEqual(res["text"], "What is the purpose of UPYOG")
            self.assertEqual(res["lang"], "en")

    def test_single_model_hinglish_output(self):
        """Verifies mixed Hindi/English Hinglish output preserves Roman script and Hindi language detection."""
        fake_wav = b"RIFF" + b"\x00" * 200
        with patch("services.voice_service.requests.post", return_value=self._mock_bhashini_resp("mera property tax status batao")) as mock_post:
            res = transcribe_bhashini_asr(fake_wav)
            self.assertEqual(mock_post.call_count, 1)
            self.assertEqual(res["text"], "mera property tax status batao")
            self.assertEqual(res["lang"], "hi")

    def test_asr_endpoint_returns_transcript_and_lang(self):
        """Verifies /asr accepts valid WAV base64 and returns transcript, detected lang, and latency."""
        client = app.test_client()
        wav_b64 = base64.b64encode(_VALID_TEST_WAV).decode("utf-8")
        mock_res = {
            "text": "mera property tax status batao",
            "lang": "hi",
            "service_id": "bhashini/bodhan/asr-transcribe-flex",
        }
        with patch("services.voice_service.transcribe_bhashini_asr", return_value=mock_res) as mock_asr:
            resp = client.post("/asr", json={"audio_wav_base64": wav_b64, "session_id": "s_asr"})
            self.assertEqual(resp.status_code, 200)
            data = resp.get_json()
            self.assertEqual(data["text"], "mera property tax status batao")
            self.assertEqual(data["lang"], "hi")
            self.assertIn("asr_ms", data)
            mock_asr.assert_called_once()

    def test_static_routes_injects_bhashini_asr_flag_and_no_lang_toggle(self):
        """Verifies bundled index injects BHASHINI_ASR_ENABLED and hides the legacy language toggle."""
        import routes.static_routes as sr
        sr._cached_bundled_html = None
        sr._cached_bundled_sig = None
        with patch.object(sr, "_get_bhashini_asr_enabled", return_value=True):
            html = sr.get_bundled_index()
            self.assertIn("window.BHASHINI_ASR_ENABLED = true;", html)
            self.assertIn("BhashiniAsrRecorder", html)
            self.assertNotIn('id="lang-toggle"', html)

    def test_asr_endpoint_disabled_returns_403(self):
        """Verifies /asr rejects requests with HTTP 403 when bhashini_asr.enabled is False."""
        client = app.test_client()
        wav_b64 = base64.b64encode(_VALID_TEST_WAV).decode("utf-8")
        with patch("services.voice_service._get_bhashini_asr_config", return_value={"enabled": False}):
            resp = client.post("/asr", json={"audio_wav_base64": wav_b64, "session_id": "s_disabled"})
        self.assertEqual(resp.status_code, 403)
        self.assertEqual(resp.get_json().get("error"), "ASR_DISABLED")

    def test_asr_endpoint_validates_payload_limits_and_types(self):
        """Verifies /asr returns HTTP 400 for non-object JSON, bad field types, bad WAV, and oversized payloads."""
        client = app.test_client()
        # Non-object JSON body
        resp_arr = client.post("/asr", data="[1, 2]", content_type="application/json")
        self.assertEqual(resp_arr.status_code, 400)
        # Non-string field type
        resp_type = client.post("/asr", json={"audio_wav_base64": 12345, "session_id": "s_bad"})
        self.assertEqual(resp_type.status_code, 400)
        # Non-WAV payload
        bad_wav_b64 = base64.b64encode(b"NOT_A_WAV_FILE_" + b"\x00" * 100).decode("utf-8")
        resp_wav = client.post("/asr", json={"audio_wav_base64": bad_wav_b64, "session_id": "s_badwav"})
        self.assertEqual(resp_wav.status_code, 400)
        # Oversized JSON base64 payload (> custom limit)
        big_b64 = base64.b64encode(_VALID_TEST_WAV + b"\x00" * 2048).decode("utf-8")
        with patch.dict(os.environ, {"ASR_MAX_WAV_BYTES": "1024"}):
            resp_big = client.post("/asr", json={"audio_wav_base64": big_b64, "session_id": "s_big"})
            self.assertEqual(resp_big.status_code, 400)
            # Oversized multipart upload
            resp_mp = client.post(
                "/asr",
                data={"session_id": "s_mp", "audio": (io.BytesIO(_VALID_TEST_WAV + b"\x00" * 2048), "rec.wav")},
                content_type="multipart/form-data",
            )
            self.assertEqual(resp_mp.status_code, 400)

    def test_asr_endpoint_rate_limited_returns_429(self):
        """Verifies /asr returns HTTP 429 once per-session/IP rate limit is exceeded."""
        import routes.chat_routes as cr
        cr._ENDPOINT_RATE_LIMITER._buckets.clear()
        client = app.test_client()
        wav_b64 = base64.b64encode(_VALID_TEST_WAV).decode("utf-8")
        with patch.dict(os.environ, {"ASR_RATE_LIMIT_PER_MIN": "2"}), \
             patch("services.voice_service.transcribe_bhashini_asr", return_value={"text": "ok", "lang": "en", "service_id": "s"}):
            self.assertEqual(client.post("/asr", json={"audio_wav_base64": wav_b64, "session_id": "s_rl"}).status_code, 200)
            self.assertEqual(client.post("/asr", json={"audio_wav_base64": wav_b64, "session_id": "s_rl"}).status_code, 200)
            r3 = client.post("/asr", json={"audio_wav_base64": wav_b64, "session_id": "s_rl"})
            self.assertEqual(r3.status_code, 429)
            self.assertEqual(r3.get_json().get("error"), "RATE_LIMIT_EXCEEDED")

    def test_asr_endpoint_upstream_error_returns_502_while_silence_returns_200(self):
        """Verifies /asr returns 502 on Bhashini upstream error and 200 on genuine empty silence."""
        client = app.test_client()
        wav_b64 = base64.b64encode(_VALID_TEST_WAV).decode("utf-8")
        err_resp = MagicMock(status_code=503, text="Service Unavailable")
        with patch("services.voice_service.requests.post", return_value=err_resp):
            r_err = client.post("/asr", json={"audio_wav_base64": wav_b64, "session_id": "s_err502"})
        self.assertEqual(r_err.status_code, 502)
        self.assertEqual(r_err.get_json().get("error"), "BHASHINI_HTTP_503")

        with patch("services.voice_service.requests.post", return_value=self._mock_bhashini_resp("")):
            r_sil = client.post("/asr", json={"audio_wav_base64": wav_b64, "session_id": "s_silence"})
        self.assertEqual(r_sil.status_code, 200)
        self.assertEqual(r_sil.get_json().get("text"), "")
        self.assertNotIn("error", r_sil.get_json())

    def test_asr_normalizer_truncated_length_falls_back_offline(self):
        """Verifies _normalize_asr_to_hinglish falls back offline when LLM finish_reason=='length'."""
        mock_choice = MagicMock(finish_reason="length", message=MagicMock(content="Mera paani"))
        mock_resp = MagicMock(choices=[mock_choice])
        mock_client = MagicMock(is_configured=MagicMock(return_value=True))
        mock_client.create_completion.return_value = mock_resp

        with patch("services.llm_client.get_llm_client", return_value=mock_client):
            out = _normalize_asr_to_hinglish("मेरा पानी का बिल बताओ")
        self.assertIn("batao", out.lower())
        self.assertFalse(any("\u0900" <= c <= "\u097f" for c in out))

    def test_bhashini_asr_recorder_node_checks(self):
        """Verifies BhashiniAsrRecorder zero-gain node, start/stop race token, and seeded/short speech gating."""
        script = r"""
const assert = require('assert');
global.VAD_WORKLET_CODE = 'class UpyogVadProcessor {}';
const { BhashiniAsrRecorder } = require('./assets/audio-asr.js');

(async () => {
  // 1. start() cancelled by stop() while awaiting getUserMedia releases tracks cleanly
  let stoppedTrack = false;
  let resolveGum;
  const mockMediaDevices = {
    getUserMedia: () => new Promise((res) => { resolveGum = res; })
  };
  global.window = {};
  Object.defineProperty(global, 'navigator', {
    value: { mediaDevices: mockMediaDevices },
    configurable: true
  });
  const recRace = new BhashiniAsrRecorder();
  const startPromise = recRace.start();
  recRace.stop();
  resolveGum({ getTracks: () => [{ stop: () => { stoppedTrack = true; } }] });
  const started = await startPromise;
  assert.strictEqual(started, false);
  assert.strictEqual(stoppedTrack, true);

  // 2. Worklet connects via zero-gain GainNode to destination, disconnected on stop()
  let gainConnectedToDest = false;
  let gainDisconnected = false;
  global.Blob = function() {};
  global.URL = { createObjectURL: () => 'blob:w', revokeObjectURL: () => {} };
  global.AudioWorkletNode = class {
    constructor() { this.port = { onmessage: null }; }
    connect(n) { this._to = n; }
    disconnect() {}
  };
  global.window.AudioContext = class {
    constructor() {
      this.state = 'running';
      this.destination = { _isDest: true };
      this.audioWorklet = { addModule: async () => {} };
    }
    createMediaStreamSource() { return { connect: () => {}, disconnect: () => {} }; }
    createGain() {
      return {
        gain: { value: 1 },
        connect: (d) => { if (d && d._isDest) gainConnectedToDest = true; },
        disconnect: () => { gainDisconnected = true; }
      };
    }
    close() {}
  };
  mockMediaDevices.getUserMedia = async () => ({ getTracks: () => [{ stop: () => {} }] });
  const recOk = new BhashiniAsrRecorder();
  const ok = await recOk.start();
  assert.strictEqual(ok, true);
  assert.strictEqual(gainConnectedToDest, true);
  assert.strictEqual(recOk._muteGainNode.gain.value, 0);
  recOk.stop();
  assert.strictEqual(gainDisconnected, true);

  // 3. Seeded pre-roll + genuine short yes/no are flushed, while single-frame click is dropped
  let fakeNow = 1000;
  Object.defineProperty(global, 'performance', {
    value: { now: () => fakeNow },
    configurable: true
  });
  let flushCount = 0;
  const recGate = new BhashiniAsrRecorder({ minSpeechMs: 250, silenceTimeoutMs: 100, speechRmsThreshold: 0.02 });
  recGate._active = true;
  recGate._flushUtterance = () => {
    flushCount++;
    recGate._utteranceFrames = [];
    recGate._speechStartedAt = 0;
    recGate._lastSpeechAt = 0;
    recGate._hasSeededAudio = false;
    recGate._voicedMs = 0;
    recGate._voicedFrameCount = 0;
  };

  // Seeded utterance followed only by silence must flush
  recGate._hasSeededAudio = true;
  recGate._speechStartedAt = fakeNow;
  recGate._lastSpeechAt = fakeNow;
  recGate._voicedMs = 1500;
  recGate._voicedFrameCount = 46;
  recGate._utteranceFrames = [new Float32Array(2000)];
  fakeNow += 150;
  recGate._handleFrame(new Float32Array(512), 0.001);
  assert.strictEqual(flushCount, 1);

  // Short genuine "yes" (4 voiced frames = 128ms) must flush
  for (let i = 0; i < 4; i++) {
    fakeNow += 32;
    recGate._handleFrame(new Float32Array(512), 0.08);
  }
  fakeNow += 150;
  recGate._handleFrame(new Float32Array(512), 0.001);
  assert.strictEqual(flushCount, 2);

  // Single-frame click (32ms) must be dropped
  fakeNow += 32;
  recGate._handleFrame(new Float32Array(512), 0.08);
  fakeNow += 150;
  recGate._handleFrame(new Float32Array(512), 0.001);
  assert.strictEqual(flushCount, 2);

  console.log('ASR_NODE_OK');
})();
"""
        proc = subprocess.run(
            ["node", "-e", script],
            cwd=PROJECT_ROOT,
            capture_output=True,
            text=True,
            timeout=15,
        )
        self.assertEqual(proc.returncode, 0, f"Node ASR test failed:\nSTDOUT: {proc.stdout}\nSTDERR: {proc.stderr}")
        self.assertIn("ASR_NODE_OK", proc.stdout)

    def test_voice_config_endpoint_and_bundled_injection(self):
        """Verifies GET /voice/config returns config.yml values and bundled HTML injects VOICE_CONFIG."""
        import json
        import routes.static_routes as sr

        custom_cfg = {
            "bhashini_asr": {"enabled": True, "sampling_rate": 16000},
            "voice": {
                "audio": {"sample_rate": 16000, "channels": 1, "frame_size": 512},
                "vad": {
                    "silence_timeout_ms": 1650,
                    "max_utterance_ms": 11000,
                    "min_speech_ms": 300,
                    "speech_rms_threshold": 0.02,
                    "max_pre_frames": 10,
                    "initial_noise_floor": 0.008,
                },
            },
        }
        client = app.test_client()
        with patch("services.voice_service.load_config_yaml", return_value=custom_cfg):
            for path in ("/voice/config", "/upyog-voice-bot/voice/config", "/upyog-voice/voice/config"):
                resp = client.get(path)
                self.assertEqual(resp.status_code, 200)
                data = resp.get_json()
                self.assertEqual(data["audio"], {"sampleRate": 16000, "channels": 1, "frameSize": 512})
                self.assertEqual(
                    data["vad"],
                    {
                        "silenceTimeoutMs": 1650,
                        "maxUtteranceMs": 11000,
                        "minSpeechMs": 300,
                        "speechRmsThreshold": 0.02,
                        "maxPreFrames": 10,
                        "initialNoiseFloor": 0.008,
                    },
                )

            sr._cached_bundled_html = None
            sr._cached_bundled_sig = None
            html = sr.get_bundled_index()
            self.assertIn("window.VOICE_CONFIG = ", html)
            self.assertIn(json.dumps(1650), html)

    def test_frontend_loads_voice_config_without_hardcoded_overrides(self):
        """Verifies loadVoiceConfig() and applyVoiceConfig() update BhashiniAsrRecorder and BHASHINI_ASR."""
        script = r"""
const assert = require('assert');
const { VOICE_CONFIG, BHASHINI_ASR, applyVoiceConfig, loadVoiceConfig } = require('./assets/constants.js');
const { BhashiniAsrRecorder } = require('./assets/audio-asr.js');

(async () => {
  global.fetch = async (url) => {
    assert.strictEqual(url, '/voice/config');
    return {
      ok: true,
      json: async () => ({
        audio: { sampleRate: 8000, channels: 1, frameSize: 256 },
        vad: {
          silenceTimeoutMs: 1750,
          maxUtteranceMs: 9500,
          minSpeechMs: 320,
          speechRmsThreshold: 0.022,
          maxPreFrames: 8,
          initialNoiseFloor: 0.009
        }
      })
    };
  };

  await loadVoiceConfig('');
  assert.strictEqual(VOICE_CONFIG.audio.sampleRate, 8000);
  assert.strictEqual(VOICE_CONFIG.audio.frameSize, 256);
  assert.strictEqual(BHASHINI_ASR.silenceTimeoutMs, 1750);
  assert.strictEqual(BHASHINI_ASR.maxPreFrames, 8);
  assert.strictEqual(BHASHINI_ASR.initialNoiseFloor, 0.009);

  const rec = new BhashiniAsrRecorder();
  assert.strictEqual(rec.sampleRate, 8000);
  assert.strictEqual(rec.channels, 1);
  assert.strictEqual(rec.frameSize, 256);
  assert.strictEqual(rec.silenceTimeoutMs, 1750);
  assert.strictEqual(rec.maxUtteranceMs, 9500);
  assert.strictEqual(rec.minSpeechMs, 320);
  assert.strictEqual(rec.baseThreshold, 0.022);
  assert.strictEqual(rec._maxPreFrames, 8);
  assert.strictEqual(rec._noiseFloor, 0.009);

  console.log('VOICE_CONFIG_NODE_OK');
})();
"""
        proc = subprocess.run(
            ["node", "-e", script],
            cwd=PROJECT_ROOT,
            capture_output=True,
            text=True,
            timeout=15,
        )
        self.assertEqual(proc.returncode, 0, f"Node VOICE_CONFIG test failed:\nSTDOUT: {proc.stdout}\nSTDERR: {proc.stderr}")
        self.assertIn("VOICE_CONFIG_NODE_OK", proc.stdout)


if __name__ == "__main__":
    unittest.main()
