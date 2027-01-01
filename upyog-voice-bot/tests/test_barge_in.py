"""
Unit tests for Barge-In v2:
- split_into_sentences()
- Per-session stop isolation during /chat synthesis (never returning partial audio)
- Preservation of workflow draft / MemorySaver on stop
- BargeInController gating logic (via Node against real assets/audio.js)
- AudioQueue pause/resume at same sentence index (via Node against real assets/audio.js)
"""

import json
import os
import subprocess
import unittest
from unittest.mock import patch, MagicMock

from app import app
from services.voice_service import (
    split_into_sentences,
    register_stop_event,
    request_stop,
    clear_stop,
    is_stop_requested,
)

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


class TestSplitIntoSentences(unittest.TestCase):
    """Tests sentence-splitting rules for TTS chunking."""

    def test_basic_punctuation_and_hindi_danda(self):
        """Verifies splitting on ., !, ? and Hindi danda."""
        text = "Hello! How can I help you? Please tell me। धन्यवाद।"
        sents = split_into_sentences(text)
        self.assertEqual(sents, [
            "Hello!",
            "How can I help you?",
            "Please tell me।",
            "धन्यवाद।",
        ])

    def test_protects_numbers_abbreviations_and_urls(self):
        """Verifies numbers, URLs, and abbreviations are not split mid-token."""
        text = (
            "Dr. Sharma paid Rs. 1250.75 for e.g. property tax. "
            "Visit https://upyog.niua.org/citizen/login for details."
        )
        sents = split_into_sentences(text)
        self.assertEqual(len(sents), 2)
        self.assertIn("Dr. Sharma", sents[0])
        self.assertIn("Rs. 1250.75", sents[0])
        self.assertIn("e.g.", sents[0])
        self.assertIn("https://upyog.niua.org/citizen/login", sents[1])

    def test_keeps_sentences_under_180_chars(self):
        """Verifies long sentences are wrapped under 180 characters."""
        long_sentence = (
            "Please submit your property tax assessment form along with identity proof, "
            "address proof, previous tax receipt, building plan approval, and ownership "
            "certificate at the municipal ward office before the end of this month."
        )
        sents = split_into_sentences(long_sentence)
        self.assertGreater(len(sents), 1)
        for s in sents:
            self.assertLessEqual(len(s), 180, f"Sentence exceeded 180 chars: {len(s)}")


class TestChatBargeInBackend(unittest.TestCase):
    """Tests /chat and /transcribe_preroll barge-in backend behavior."""

    def tearDown(self):
        """Clears test session stop events after each test."""
        for sid in ["sess_v2_on", "sess_v2_off", "sess_abort", "sess_draft"]:
            clear_stop(sid)

    @patch("services.rag_service.resources_ready_event")
    @patch("services.rag_service.model", new=MagicMock())
    @patch("services.rag_service.data", new=MagicMock())
    @patch("services.rag_service.index", new=MagicMock())
    @patch("routes.chat_routes.resolve_auth_and_profile", return_value=("9876543210", "tok", None, True))
    @patch("routes.chat_routes.detect_active_workflow", return_value=None)
    @patch("routes.chat_routes.dispatch_chat_request")
    @patch("services.voice_service.text_to_speech", return_value="UklGRg==")
    def test_chat_returns_audio_chunks_when_flag_on(
        self, mock_tts, mock_dispatch, _mock_active, _mock_auth, mock_ready
    ):
        """Verifies /chat returns audio_chunks when barge_in_v2 is enabled."""
        mock_ready.is_set.return_value = True
        mock_dispatch.return_value = {
            "response": "First sentence. Second sentence.",
            "lang": "en",
            "mode": "faq",
            "audio": None,
        }

        with patch.dict("services.intent_service._SYSTEM_CONFIG", {"barge_in_v2": {"enabled": True}}):
            client = app.test_client()
            resp = client.post("/chat", json={"query": "help", "session_id": "sess_v2_on"})

        self.assertEqual(resp.status_code, 200)
        data = resp.get_json()
        self.assertEqual(data["audio"], "UklGRg==")
        self.assertIn("audio_chunks", data)
        self.assertEqual(len(data["audio_chunks"]), 2)
        self.assertEqual(data["audio_chunks"][0]["sentence_index"], 0)
        self.assertFalse(data["audio_chunks"][0]["is_last"])
        self.assertEqual(data["audio_chunks"][1]["sentence_index"], 1)
        self.assertTrue(data["audio_chunks"][1]["is_last"])

    @patch("services.rag_service.resources_ready_event")
    @patch("services.rag_service.model", new=MagicMock())
    @patch("services.rag_service.data", new=MagicMock())
    @patch("services.rag_service.index", new=MagicMock())
    @patch("routes.chat_routes.resolve_auth_and_profile", return_value=("9876543210", "tok", None, True))
    @patch("routes.chat_routes.detect_active_workflow", return_value=None)
    @patch("routes.chat_routes.dispatch_chat_request")
    def test_chat_legacy_mode_when_flag_off(
        self, mock_dispatch, _mock_active, _mock_auth, mock_ready
    ):
        """Verifies /chat omits audio_chunks when barge_in_v2 is disabled."""
        mock_ready.is_set.return_value = True
        mock_dispatch.return_value = {
            "response": "Hello citizen.",
            "lang": "en",
            "mode": "greeting",
            "audio": "FULL_BLOB_B64",
        }

        with patch.dict("services.intent_service._SYSTEM_CONFIG", {"barge_in_v2": {"enabled": False}}):
            client = app.test_client()
            resp = client.post("/chat", json={"query": "hello", "session_id": "sess_v2_off"})

        self.assertEqual(resp.status_code, 200)
        data = resp.get_json()
        self.assertEqual(data["audio"], "FULL_BLOB_B64")
        self.assertNotIn("audio_chunks", data)

    @patch("services.rag_service.resources_ready_event")
    @patch("services.rag_service.model", new=MagicMock())
    @patch("services.rag_service.data", new=MagicMock())
    @patch("services.rag_service.index", new=MagicMock())
    @patch("routes.chat_routes.resolve_auth_and_profile", return_value=("9876543210", "tok", None, True))
    @patch("routes.chat_routes.detect_active_workflow", return_value=None)
    @patch("routes.chat_routes.dispatch_chat_request")
    @patch("services.voice_service.text_to_speech")
    def test_chat_never_returns_partial_audio_chunks_on_stop(
        self, mock_tts, mock_dispatch, _mock_active, _mock_auth, mock_ready
    ):
        """Verifies stopped /chat turn does not return partial audio chunks."""
        mock_ready.is_set.return_value = True
        mock_dispatch.return_value = {
            "response": "Sentence one. Sentence two.",
            "lang": "en",
            "mode": "faq",
            "audio": None,
        }

        calls = {"n": 0}

        def _tts_side_effect(text, lang, gender="female"):
            calls["n"] += 1
            if calls["n"] == 1:
                # Simulate /stop arriving after first sentence
                request_stop("sess_abort")
            return "CHUNK_1"

        mock_tts.side_effect = _tts_side_effect

        with patch.dict("services.intent_service._SYSTEM_CONFIG", {"barge_in_v2": {"enabled": True}}):
            client = app.test_client()
            resp = client.post("/chat", json={"query": "help", "session_id": "sess_abort"})

        self.assertEqual(resp.status_code, 200)
        data = resp.get_json()
        self.assertTrue(data.get("stopped"))
        self.assertIsNone(data.get("audio"))
        self.assertEqual(data.get("audio_chunks"), [])

    def test_draft_preserved_when_stop_requested_in_dispatcher(self):
        """Verifies workflow draft state is preserved when a session is stopped."""
        from services.chat_handlers import dispatch_chat_request

        mock_graph = MagicMock()
        workflows = {"grievance": mock_graph}
        register_stop_event("sess_draft")
        request_stop("sess_draft")

        res = dispatch_chat_request(
            user_input="9876543210",
            user_language="en",
            detected_script="english",
            history=[],
            session_id="sess_draft",
            phone_anchor="9876543210",
            is_authenticated=True,
            cached_info=None,
            workflows=workflows,
            services_registry=[],
            system_config={},
            skip_tts=True,
        )
        self.assertTrue(res.get("stopped"))
        mock_graph.update_state.assert_not_called()
        mock_graph.stream.assert_not_called()

    @patch("services.voice_service.transcribe_preroll_audio", return_value="Tell me about")
    def test_transcribe_preroll_endpoint(self, mock_asr):
        """Verifies /transcribe_preroll decodes WAV base64 and returns Whisper text."""
        import base64
        client = app.test_client()
        wav_b64 = base64.b64encode(b"RIFF" + b"\x00" * 100).decode("utf-8")
        resp = client.post("/transcribe_preroll", json={"audio_wav_base64": wav_b64, "session_id": "s1"})
        self.assertEqual(resp.status_code, 200)
        self.assertEqual(resp.get_json(), {"text": "Tell me about"})
        mock_asr.assert_called_once()

    @patch("services.voice_service.text_to_speech", return_value="LONG_AUDIO_B64")
    def test_tts_endpoint_handles_long_text(self, mock_tts):
        """Verifies /tts synthesizes responses longer than 2000 chars instead of returning 413."""
        client = app.test_client()
        long_text = "UPYOG provides civic services. " * 90  # > 2000 chars
        resp = client.post("/tts", json={"text": long_text, "lang": "en", "session_id": "s_long", "chunked": False})
        self.assertEqual(resp.status_code, 200)
        data = resp.get_json()
        self.assertEqual(data.get("audio"), "LONG_AUDIO_B64")
        mock_tts.assert_called_once()

    @patch("services.voice_service.text_to_speech", side_effect=["CHUNK_A", "CHUNK_B"])
    def test_tts_stream_ndjson_sentences(self, mock_tts):
        """Verifies /tts with stream=True streams sentence NDJSON packets incrementally."""
        import json
        client = app.test_client()
        resp = client.post(
            "/tts",
            json={
                "text": "First sentence here. Second sentence here.",
                "lang": "en",
                "session_id": "s_stream",
                "stream": True,
            },
        )
        self.assertEqual(resp.status_code, 200)
        self.assertIn("application/x-ndjson", resp.content_type)
        lines = [json.loads(line) for line in resp.get_data(as_text=True).strip().splitlines() if line.strip()]
        audio_events = [item for item in lines if item.get("audio_base64")]
        self.assertEqual(len(audio_events), 2)
        self.assertEqual(audio_events[0]["sentence_index"], 0)
        self.assertEqual(audio_events[0]["audio_base64"], "CHUNK_A")
        self.assertFalse(audio_events[0]["is_last"])
        self.assertEqual(audio_events[1]["sentence_index"], 1)
        self.assertEqual(audio_events[1]["audio_base64"], "CHUNK_B")
        self.assertTrue(audio_events[1]["is_last"])
        self.assertEqual(lines[-1].get("event"), "done")
        self.assertEqual(mock_tts.call_count, 2)

    @patch("services.voice_service.text_to_speech", side_effect=lambda txt, lang, gender="female": f"AUDIO({txt[:12]})")
    def test_tts_stream_ndjson_parallel_order_and_grouping(self, mock_tts):
        """Verifies packet 0 streams first, tiny fragments coalesce, and chunk order is preserved."""
        import json
        client = app.test_client()
        text = (
            "Here are the services provided by UPYOG. "
            "Property Tax. Pay online easily. "
            "Trade License. Apply and renew anytime. "
            "Water Charges. Check bills online. "
            "Building Plan. Submit applications digitally."
        )
        resp = client.post(
            "/tts",
            json={"text": text, "lang": "en", "session_id": "s_par", "stream": True},
        )
        self.assertEqual(resp.status_code, 200)
        lines = [json.loads(line) for line in resp.get_data(as_text=True).strip().splitlines() if line.strip()]
        audio_events = [item for item in lines if item.get("audio_base64")]
        self.assertGreaterEqual(len(audio_events), 2)
        self.assertEqual([item["sentence_index"] for item in audio_events], list(range(len(audio_events))))
        self.assertEqual(audio_events[0]["text"], "Here are the services provided by UPYOG.")
        self.assertTrue(audio_events[-1]["is_last"])
        self.assertEqual(lines[-1].get("event"), "done")

    def test_tts_endpoint_rejects_oversized_text_and_enforces_rate_limit(self):
        """Verifies /tts enforces configured max_chars (413) and rate limiting (429)."""
        import routes.chat_routes as cr
        cr._ENDPOINT_RATE_LIMITER._buckets.clear()
        client = app.test_client()
        with patch.dict(os.environ, {"TTS_MAX_CHARS": "50"}):
            r_big = client.post("/tts", json={"text": "x" * 60, "lang": "en", "session_id": "s_tts_cap"})
            self.assertEqual(r_big.status_code, 413)
            self.assertEqual(r_big.get_json().get("error"), "TEXT_TOO_LONG")

        with patch.dict(os.environ, {"TTS_RATE_LIMIT_PER_MIN": "1"}), \
             patch("services.voice_service.text_to_speech", return_value="OK_B64"):
            self.assertEqual(client.post("/tts", json={"text": "hi", "lang": "en", "session_id": "s_tts_rl"}).status_code, 200)
            r_rl = client.post("/tts", json={"text": "hi", "lang": "en", "session_id": "s_tts_rl"})
            self.assertEqual(r_rl.status_code, 429)
            self.assertEqual(r_rl.get_json().get("error"), "RATE_LIMIT_EXCEEDED")

    def test_tts_stream_emits_partial_and_error_on_chunk_failures(self):
        """Verifies NDJSON stream emits partial event on partial failure and error event when all chunks fail."""
        import json
        import routes.chat_routes as cr
        cr._ENDPOINT_RATE_LIMITER._buckets.clear()
        client = app.test_client()

        with patch("services.voice_service.text_to_speech", side_effect=["CHUNK_1", None]):
            r_part = client.post(
                "/tts",
                json={
                    "text": "First long sentence for testing. Second long sentence for testing.",
                    "lang": "en",
                    "session_id": "s_part",
                    "stream": True,
                },
            )
            self.assertEqual(r_part.status_code, 200)
            events = [json.loads(line) for line in r_part.get_data(as_text=True).strip().splitlines() if line.strip()]
            self.assertEqual(events[0]["audio_base64"], "CHUNK_1")
            self.assertEqual(events[-2]["event"], "partial")
            self.assertEqual(events[-2]["failed_chunks"], 1)
            self.assertEqual(events[-1]["event"], "done")

        with patch("services.voice_service.text_to_speech", side_effect=[None, None]):
            r_err = client.post(
                "/tts",
                json={
                    "text": "First long sentence for testing. Second long sentence for testing.",
                    "lang": "en",
                    "session_id": "s_allfail",
                    "stream": True,
                },
            )
            self.assertEqual(r_err.status_code, 200)
            events = [json.loads(line) for line in r_err.get_data(as_text=True).strip().splitlines() if line.strip()]
            self.assertEqual(events[-1]["event"], "error")
            self.assertEqual(events[-1]["error"], "TTS_FAILED")


class TestFrontendAudioEngineNode(unittest.TestCase):
    """Tests AudioQueue, BargeInController, and pre-roll helpers in Node.js."""

    def test_barge_in_controller_and_audio_queue_in_node(self):
        """Runs Node.js simulation of AudioQueue pause/resume and BargeInController gating."""
        script = r"""
const assert = require('assert');
const { FallbackSpectralVAD } = require('./assets/audio-vad-fallback.js');
const { AudioQueue, BargeInController, encodeFloat32ToWavBase64, mergePrerollAndLiveTranscript } = require('./assets/audio.js');

// Stub minimal browser globals for AudioQueue playback simulation
global.URL = {
  _n: 0,
  createObjectURL: () => 'blob:mock-' + (++global.URL._n),
  revokeObjectURL: () => {}
};
global.Blob = function(parts, opts) { this.parts = parts; this.opts = opts; };
global.atob = (b64) => Buffer.from(b64, 'base64').toString('binary');

class FakeAudio {
  constructor(src) {
    this.src = src;
    this.paused = false;
    this.ended = false;
    this.onended = null;
    this.onerror = null;
    FakeAudio.instances.push(this);
  }
  play() { this.paused = false; return Promise.resolve(); }
  pause() { this.paused = true; }
}
FakeAudio.instances = [];
global.Audio = FakeAudio;

(async () => {
  // 1. AudioQueue pause & resume preserves exact same sentence index
  const q = new AudioQueue();
  q.enqueue([
    { sentence_index: 0, text: 'One.', audio_base64: Buffer.from('a').toString('base64'), is_last: false },
    { sentence_index: 1, text: 'Two.', audio_base64: Buffer.from('b').toString('base64'), is_last: true }
  ]);
  const playPromise = q.play();
  await new Promise(r => setTimeout(r, 10));
  assert.strictEqual(q.getCurrentSentenceIndex(), 0);
  q.pause();
  assert.strictEqual(q.isPaused(), true);
  assert.strictEqual(q.getCurrentSentenceIndex(), 0);
  assert.strictEqual(FakeAudio.instances[0].paused, true);

  const resumePromise = q.resume();
  await new Promise(r => setTimeout(r, 10));
  assert.strictEqual(q.getCurrentSentenceIndex(), 0);
  assert.strictEqual(FakeAudio.instances[0].paused, false);
  FakeAudio.instances[0].ended = true;
  FakeAudio.instances[0].onended();
  await new Promise(r => setTimeout(r, 10));
  assert.strictEqual(q.getCurrentSentenceIndex(), 1);
  FakeAudio.instances[1].ended = true;
  FakeAudio.instances[1].onended();
  await resumePromise;
  await playPromise;

  // setCurrentSentenceIndex & clear
  q.setCurrentSentenceIndex(1);
  assert.strictEqual(q.getCurrentSentenceIndex(), 1);
  q.clear();
  assert.strictEqual(q.getCurrentSentenceIndex(), 0);

  // 2. BargeInController gating: grace period, 80ms burst, 250ms soft pause, 500ms hard confirm, 3 false pauses auto-disable
  let nowMs = 0;
  let softPauses = 0, hardCancels = 0, resumes = 0, autoDisabledCount = 0;
  const ctrl = new BargeInController({
    audioQueue: q,
    now: () => nowMs,
    onSoftPause: () => softPauses++,
    onHardCancel: () => hardCancels++,
    onResume: () => resumes++,
    onAutoDisable: () => autoDisabledCount++
  });
  ctrl.monitoring = true;
  ctrl.ttsStartTime = 0;
  ctrl.lastSentenceStartTime = 0;
  ctrl.dynamicThreshold = 0.025;

  // Threshold calculation check
  assert(ctrl.computeThresholdFromNoiseFloor(0.01) >= 0.04);
  assert(Math.abs(ctrl.computeThresholdFromNoiseFloor(0.001) - 0.013) < 1e-6);

  // Grace period (<400ms) ignored
  nowMs = 150; ctrl.processVadFrame(0.9, 0.1, nowMs);
  nowMs = 390; ctrl.processVadFrame(0.9, 0.1, nowMs);
  assert.strictEqual(softPauses, 0);

  // 80ms burst after grace ignored
  nowMs = 500; ctrl.processVadFrame(0.9, 0.1, nowMs);
  nowMs = 580; ctrl.processVadFrame(0.9, 0.1, nowMs);
  nowMs = 610; ctrl.processVadFrame(0.1, 0.005, nowMs);
  assert.strictEqual(softPauses, 0);

  // Low RMS (<= dynamicThreshold) ignored even if VAD > 0.6
  nowMs = 700; ctrl.processVadFrame(0.9, 0.01, nowMs);
  nowMs = 1000; ctrl.processVadFrame(0.9, 0.01, nowMs);
  assert.strictEqual(softPauses, 0);

  // 250ms sustained -> soft pause -> 500ms continuous VAD -> hard cancel
  nowMs = 2000; ctrl.processVadFrame(0.9, 0.08, nowMs);
  nowMs = 2260; ctrl.processVadFrame(0.9, 0.08, nowMs);
  assert.strictEqual(softPauses, 1);
  assert.strictEqual(ctrl.isPausedCheck, true);
  nowMs = 2765; ctrl.processVadFrame(0.9, 0.08, nowMs);
  assert.strictEqual(hardCancels, 1);
  assert.strictEqual(ctrl.monitoring, false);

  // Transcript confirm check: 1 word ignored, low confidence ignored, 2 words -> hardCancel
  ctrl.monitoring = true;
  ctrl.ttsStartTime = 3000;
  ctrl.lastSentenceStartTime = 3000;
  nowMs = 4000; ctrl.processVadFrame(0.9, 0.08, nowMs);
  nowMs = 4260; ctrl.processVadFrame(0.9, 0.08, nowMs);
  assert.strictEqual(ctrl.isPausedCheck, true);
  ctrl.onConfirmTranscript('haan', 0.9);
  assert.strictEqual(hardCancels, 1); // single word must NOT hard cancel
  ctrl.onConfirmTranscript('stop talking now', 0.2);
  assert.strictEqual(hardCancels, 1); // confidence < 0.4 must be ignored
  ctrl.onConfirmTranscript('stop talking', 0.85);
  assert.strictEqual(hardCancels, 2);

  // Auto-disable after BARGE_IN_V2.maxFalsePausesPerMinute false pauses in 60s
  const maxFalse = ctrl.config.maxFalsePausesPerMinute;
  ctrl.monitoring = true;
  ctrl.ttsStartTime = 5000;
  for (let i = 0; i < maxFalse; i++) {
    const base = 6000 + i * 2000;
    nowMs = base; ctrl.processVadFrame(0.9, 0.08, nowMs);
    nowMs = base + 260; ctrl.processVadFrame(0.9, 0.08, nowMs);
    nowMs = base + 300; ctrl.processVadFrame(0.1, 0.005, nowMs);
    nowMs = base + 810; ctrl.processVadFrame(0.1, 0.005, nowMs);
  }
  assert.strictEqual(resumes, maxFalse);
  assert.strictEqual(ctrl.autoDisabled, true);
  assert.strictEqual(autoDisabledCount, 1);

  // 1b. AudioQueue streaming mode: plays chunk 0, waits for delayed chunk 1, completes only after endStream()
  let streamCompleted = false;
  const sq = new AudioQueue({
    onQueueComplete: () => { streamCompleted = true; }
  });
  sq.beginStream();
  sq.pushChunk({ sentence_index: 0, text: 'Stream 1.', audio_base64: Buffer.from('s1').toString('base64'), is_last: false });
  const sqPlayPromise = sq.play();
  await new Promise(r => setTimeout(r, 10));
  const firstStreamAudio = FakeAudio.instances[FakeAudio.instances.length - 1];
  firstStreamAudio.ended = true;
  firstStreamAudio.onended();
  await new Promise(r => setTimeout(r, 15));
  // Chunk 1 has not arrived yet and endStream() not called -> queue must stay open
  assert.strictEqual(streamCompleted, false);

  sq.pushChunk({ sentence_index: 1, text: 'Stream 2.', audio_base64: Buffer.from('s2').toString('base64'), is_last: true });
  sq.endStream();
  await new Promise(r => setTimeout(r, 10));
  const secondStreamAudio = FakeAudio.instances[FakeAudio.instances.length - 1];
  secondStreamAudio.ended = true;
  secondStreamAudio.onended();
  await sqPlayPromise;
  assert.strictEqual(streamCompleted, true);

  // 3. Pre-roll WAV encoding & overlap-deduplicating transcript merge
  const wavB64 = encodeFloat32ToWavBase64(new Float32Array(1600), 16000);
  const wavBuf = Buffer.from(wavB64, 'base64');
  assert.strictEqual(wavBuf.slice(0, 4).toString('ascii'), 'RIFF');
  assert.strictEqual(wavBuf.slice(8, 12).toString('ascii'), 'WAVE');
  assert.strictEqual(mergePrerollAndLiveTranscript('Tell me about', 'about property tax'), 'Tell me about property tax');
  assert.strictEqual(mergePrerollAndLiveTranscript('Tell me', 'property tax'), 'Tell me property tax');
  assert.strictEqual(mergePrerollAndLiveTranscript('Tell me', 'Tell me about property tax'), 'Tell me about property tax');

  console.log('NODE_UNIT_OK');
})();
"""
        proc = subprocess.run(
            ["node", "-e", script],
            cwd=PROJECT_ROOT,
            capture_output=True,
            text=True,
            timeout=15,
        )
        self.assertEqual(proc.returncode, 0, f"Node test failed:\nSTDOUT: {proc.stdout}\nSTDERR: {proc.stderr}")
        self.assertIn("NODE_UNIT_OK", proc.stdout)


if __name__ == "__main__":
    unittest.main()
