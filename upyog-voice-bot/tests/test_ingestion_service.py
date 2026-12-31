"""Exercise startup ingestion with a real temporary FAISS cache and no network calls."""
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

import numpy as np
import requests

from services.faiss_cache import DIMENSION, FILENAME
from services.ingestion_service import Knowledge


class TestIngestionService(unittest.TestCase):
    def setUp(self):
        folder = self.enterContext(tempfile.TemporaryDirectory())
        self.file = Path(folder) / FILENAME
        self.enterContext(patch.dict(os.environ, RAG_CACHE_DIR=folder,
                                     MDMS_KNOWLEDGE_MASTERS="FAQ,Guides"))
        self.enterContext(patch("services.ingestion_service.search_url",
                                return_value="https://example.invalid/_search"))
        self.env = self.enterContext(patch("clients.upyog_client.get_current_environment_config",
                                           return_value={"state_tenant": "pg"}))
        self.client = self.enterContext(patch("clients.upyog_client.api_client"))
        self.client.get_system_request_info.return_value = {"apiId": "test"}
        self.rows = [
            dict(active=True, question="First?", answer="One"),
            dict(active=True, question="Second?", answer="Two"),
        ]
        self.masters = {"FAQ": self.rows, "Guides": []}
        self.client.post.return_value = {"MdmsRes": {"VoiceBot": self.masters}}
        # Give each record a predictable vector without downloading an embedding model.
        self.model = Mock()
        self.model.encode.side_effect = lambda texts: np.array([
            [int(text.split()[0]) if text.split()[0].isdigit() else 0] + [0] * (DIMENSION - 1)
            for text in texts
        ], dtype=np.float32)

    def start(self):
        knowledge = Knowledge()
        knowledge.startup(self.model)
        self.assertEqual(knowledge.sync_state, "synced")
        return knowledge

    def test_startup_fetches_all_masters_once(self):
        knowledge = self.start()
        knowledge.startup(self.model)
        self.client.post.assert_called_once()
        url, payload = self.client.post.call_args.args
        self.assertEqual(url, "https://example.invalid/_search?tenantId=pg")
        self.assertEqual(payload["RequestInfo"], {"apiId": "test"})
        self.assertEqual(payload["MdmsCriteria"], {
            "tenantId": "pg",
            "moduleDetails": [{"moduleName": "VoiceBot",
                               "masterDetails": [{"name": "FAQ"}, {"name": "Guides"}]}],
        })
        self.assertTrue(self.file.is_file())
        self.assertEqual(knowledge.current.count, 2)

    def test_reordered_records_reuse_cache_on_restart(self):
        first = self.start()
        self.rows.reverse()
        second = self.start()
        self.assertEqual(first.current.version, second.current.version)
        self.model.encode.assert_called_once()

    def test_edited_answer_is_searchable_after_restart(self):
        first = self.start()
        self.rows[0]["answer"] = "Updated"
        second = self.start()
        self.assertNotEqual(first.current.version, second.current.version)
        matches = [second.current._document(i) for i in range(second.current.count)]
        self.assertIn("Updated", [row["answer"] for row in matches])

    def test_new_and_deleted_records_update_count(self):
        self.start()
        self.masters["Guides"].append(dict(active=True, answer="Guide"))
        self.assertEqual(self.start().current.count, 3)
        self.rows.clear()
        self.assertEqual(self.start().current.count, 1)

    def test_empty_question_record_can_use_data_field(self):
        self.masters["FAQ"] = [
            {"active": True, "question": "", "data": "Trade License information"}
        ]
        knowledge = self.start()
        self.assertEqual(knowledge.current.count, 1)
        self.assertEqual(knowledge.current._document(0)["answer"], "Trade License information")

    def test_all_inactive_records_clear_old_index(self):
        self.start()
        for row in self.rows:
            row["active"] = False
        self.model.encode.reset_mock()
        self.assertEqual(self.start().current.count, 0)
        self.model.encode.assert_not_called()

    def test_timeout_reuses_saved_cache(self):
        first = self.start()
        self.client.post.side_effect = requests.Timeout()
        restarted = Knowledge()
        with self.assertLogs("services.ingestion_service", level="WARNING"):
            restarted.startup(self.model)
        self.assertEqual(restarted.sync_state, "failed")
        self.assertEqual(restarted.current.version, first.current.version)
        self.model.encode.assert_called_once()

    def test_missing_module_without_cache_skips_retrieval(self):
        self.client.post.return_value = {"MdmsRes": {}}
        knowledge = Knowledge()
        with self.assertLogs("services.ingestion_service", level="WARNING"):
            knowledge.startup(self.model)
        self.assertEqual(knowledge.sync_state, "failed")
        self.assertIsNone(knowledge.current)
        self.assertFalse(self.file.exists())

    def test_partial_or_invalid_response_preserves_cache(self):
        self.start()
        saved = self.file.read_bytes()
        for masters in ({"FAQ": self.rows}, {"FAQ": [dict(self.rows[0], answer="")], "Guides": []}):
            with self.subTest(masters=masters):
                self.client.post.return_value = {"MdmsRes": {"VoiceBot": masters}}
                with self.assertRaises(ValueError):
                    Knowledge().sync_once(lambda: self.model)
                self.assertEqual(self.file.read_bytes(), saved)

    def test_other_tenant_cannot_reuse_cache_during_outage(self):
        self.start()
        self.env.return_value = {"state_tenant": "other"}
        self.client.post.side_effect = requests.ConnectionError()
        knowledge = Knowledge()
        with self.assertLogs("services.ingestion_service", level="WARNING"):
            knowledge.startup(self.model)
        self.assertIsNone(knowledge.current)
