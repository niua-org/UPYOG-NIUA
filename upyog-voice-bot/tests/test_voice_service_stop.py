"""
Unit tests for per-session stop management and /stop endpoint in voice_service & chat_routes.
"""

import unittest
from unittest.mock import patch

from app import app
from services.voice_service import (
    register_stop_event,
    request_stop,
    clear_stop,
    is_stop_requested,
    synthesize_sentence_chunk,
)


class TestVoiceServiceStop(unittest.TestCase):
    """Tests per-session stop event lifecycle and /stop route."""

    def tearDown(self):
        """Clears all test session stop events after each test."""
        for sid in ["s1", "s2", "sess_chunk", "sess_route", "sess_after"]:
            clear_stop(sid)

    def test_register_request_clear_stop(self):
        """Verifies register, request_stop, and clear_stop transitions."""
        register_stop_event("s1")
        self.assertFalse(is_stop_requested("s1"))

        request_stop("s1")
        self.assertTrue(is_stop_requested("s1"))

        clear_stop("s1")
        self.assertFalse(is_stop_requested("s1"))

    def test_per_session_isolation(self):
        """Verifies stopping one session does not affect another session."""
        register_stop_event("s1")
        register_stop_event("s2")

        request_stop("s1")
        self.assertTrue(is_stop_requested("s1"))
        self.assertFalse(is_stop_requested("s2"))

        clear_stop("s1")
        self.assertFalse(is_stop_requested("s1"))
        self.assertFalse(is_stop_requested("s2"))

    def test_register_resets_previous_stop_signal(self):
        """Verifies register_stop_event clears any prior stop flag."""
        request_stop("s1")
        self.assertTrue(is_stop_requested("s1"))
        register_stop_event("s1")
        self.assertFalse(is_stop_requested("s1"))

    @patch("services.voice_service.text_to_speech", return_value="ZmFrZV9hdWRpbw==")
    def test_synthesize_sentence_chunk_skips_when_stopped(self, mock_tts):
        """Verifies synthesis is skipped if stop is already requested."""
        register_stop_event("sess_chunk")
        request_stop("sess_chunk")

        res = synthesize_sentence_chunk("Hello world.", "en", session_id="sess_chunk")
        self.assertIsNone(res)
        mock_tts.assert_not_called()

    @patch("services.voice_service.text_to_speech")
    def test_synthesize_sentence_chunk_discards_if_stopped_mid_synthesis(self, mock_tts):
        """Verifies synthesized audio is discarded if stop arrives mid-TTS."""
        register_stop_event("sess_after")

        def _fake_tts(text, lang, gender="female"):
            request_stop("sess_after")
            return "ZmFrZV9hdWRpbw=="

        mock_tts.side_effect = _fake_tts
        res = synthesize_sentence_chunk("Hello world.", "en", session_id="sess_after")
        self.assertIsNone(res)

    def test_stop_route_requires_session_id(self):
        """Verifies /stop returns 400 without session_id and 200 with session_id."""
        client = app.test_client()
        resp_missing = client.post("/stop", json={})
        self.assertEqual(resp_missing.status_code, 400)

        register_stop_event("sess_route")
        resp_ok = client.post("/stop", json={"session_id": "sess_route"})
        self.assertEqual(resp_ok.status_code, 200)
        self.assertEqual(resp_ok.get_json(), {"ok": True, "session_id": "sess_route"})
        self.assertTrue(is_stop_requested("sess_route"))

    def test_clear_stop_respects_expected_event_token(self):
        """Verifies delayed clear_stop(sid, expected_event=old) does not clear a newer turn's stop signal."""
        old_ev = register_stop_event("s1")
        new_ev = register_stop_event("s1")
        self.assertIsNot(old_ev, new_ev)
        request_stop("s1")
        clear_stop("s1", expected_event=old_ev)
        self.assertTrue(is_stop_requested("s1"))
        clear_stop("s1", expected_event=new_ev)
        self.assertFalse(is_stop_requested("s1"))


if __name__ == "__main__":
    unittest.main()
