import base64
import os
import sys
import unittest
from unittest.mock import MagicMock, patch

PROJECT_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if PROJECT_ROOT not in sys.path:
    sys.path.insert(0, PROJECT_ROOT)

from app import app
from services.voice_service import transcribe_bhashini_asr


class TestBhashiniSingleMultilingualAsr(unittest.TestCase):

    def _mock_bhashini_resp(self, text: str):
        resp = MagicMock()
        resp.status_code = 200
        resp.json.return_value = {
            "pipelineResponse": [{"output": [{"source": text}]}]
        }
        return resp

    def test_single_model_english_output(self):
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
        fake_wav = b"RIFF" + b"\x00" * 200
        with patch("services.voice_service.requests.post", return_value=self._mock_bhashini_resp("मेरा पानी का बिल बताओ")) as mock_post, \
             patch("services.llm_client.get_llm_client", return_value=MagicMock(is_configured=MagicMock(return_value=False))):
            res = transcribe_bhashini_asr(fake_wav)
            self.assertEqual(mock_post.call_count, 1)
            self.assertFalse(any("\u0900" <= c <= "\u097f" for c in res["text"]))
            self.assertIn("mera", res["text"].lower())
            self.assertEqual(res["lang"], "hi")

    def test_single_model_devanagari_english_restored_via_llm_normalizer(self):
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
        fake_wav = b"RIFF" + b"\x00" * 200
        with patch("services.voice_service.requests.post", return_value=self._mock_bhashini_resp("mera property tax status batao")) as mock_post:
            res = transcribe_bhashini_asr(fake_wav)
            self.assertEqual(mock_post.call_count, 1)
            self.assertEqual(res["text"], "mera property tax status batao")
            self.assertEqual(res["lang"], "hi")

    def test_asr_endpoint_returns_transcript_and_lang(self):
        client = app.test_client()
        wav_b64 = base64.b64encode(b"RIFF" + b"\x00" * 200).decode("utf-8")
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
        import routes.static_routes as sr
        sr._cached_bundled_html = None
        sr._cached_bundled_sig = None
        with patch.object(sr, "_get_bhashini_asr_enabled", return_value=True):
            html = sr.get_bundled_index()
            self.assertIn("window.BHASHINI_ASR_ENABLED = true;", html)
            self.assertIn("BhashiniAsrRecorder", html)
            self.assertNotIn('id="lang-toggle"', html)


if __name__ == "__main__":
    unittest.main()
