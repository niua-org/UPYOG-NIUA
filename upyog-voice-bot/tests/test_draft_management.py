import unittest
from unittest.mock import patch, MagicMock

from draft_switcher import MultiDraftSwitcher
from types import SimpleNamespace


class TestServiceSpecificDraftRetrieval(unittest.TestCase):
    def test_grievance_resume_does_not_fall_back_to_advertisement_draft(self):
        from services.chat_handlers import handle_draft_management
        advertisement_draft = {
            "plugin_name": "adv_booking",
            "draft_data": {"location": "Green Park"},
        }

        with (
            patch(
                "services.chat_handlers.get_workflow_draft_key",
                return_value=None,
            ),
            patch(
                "storage.qdrant_manager.MemoryManager.get_draft_state",
                return_value=None,
            ) as get_specific,
            patch(
                "storage.qdrant_manager.MemoryManager.get_all_draft_states",
                return_value=[advertisement_draft],
            ) as get_all,
            patch("services.chat_handlers.text_to_speech", return_value=""),
        ):
            handled, result = handle_draft_management(
                "draft_resume",
                "show my grievance draft",
                "en",
                "test-phone",
                "test-session",
                None,
                {"grievance": object(), "adv_booking": object()},
                {},
            )

        self.assertTrue(handled)
        self.assertIn("couldn't find any saved drafts", result["response"].lower())
        get_specific.assert_called_once_with("test-phone", "grievance")
        get_all.assert_not_called()

    def test_switcher_keeps_generic_multi_draft_behavior(self):
        drafts = [
            {"plugin_name": "grievance", "draft_data": {"category": "Water"}},
            {"plugin_name": "adv_booking", "draft_data": {"location": "Green Park"}},
        ]

        with patch(
            "storage.qdrant_manager.MemoryManager.get_all_draft_states",
            return_value=drafts,
        ) as get_all:
            result = MultiDraftSwitcher.inspect_and_render_switcher("test-phone")

        self.assertEqual(result["count"], 2)
        self.assertEqual(result["drafts"], drafts)
        get_all.assert_called_once_with("test-phone")

    def test_switcher_can_render_only_the_requested_service(self):
        grievance_draft = {
            "plugin_name": "grievance",
            "draft_data": {"category": "Water"},
        }

        with (
            patch(
                "storage.qdrant_manager.MemoryManager.get_draft_state",
                return_value=grievance_draft,
            ) as get_specific,
            patch(
                "storage.qdrant_manager.MemoryManager.get_all_draft_states",
            ) as get_all,
        ):
            result = MultiDraftSwitcher.inspect_and_render_switcher(
                "test-phone", plugin_name="grievance"
            )

        self.assertEqual(result["count"], 1)
        self.assertEqual(result["drafts"], [grievance_draft])
        get_specific.assert_called_once_with("test-phone", "grievance")
        get_all.assert_not_called()
    def test_explicit_grievance_resume_filters_out_other_service_drafts(self):
        from services.chat_handlers import handle_draft_management

        grievance = {
            "plugin_name": "grievance",
            "draft_data": {"category": "Water"},
        }

        with (
            patch("services.chat_handlers.get_workflow_draft_key", return_value=None),
            patch(
                "storage.qdrant_manager.MemoryManager.get_draft_state",
                return_value=grievance,
            ) as get_specific,
            patch(
                "storage.qdrant_manager.MemoryManager.get_all_draft_states",
                return_value=[
                    grievance,
                    {"plugin_name": "adv_booking",
                    "draft_data": {"location": "Green Park"}},
                ],
            ) as get_all,
            patch("services.chat_handlers.set_pending_interruption") as set_pending,
            patch("services.chat_handlers.text_to_speech", return_value=""),
        ):
            handled, _ = handle_draft_management(
                "draft_resume",
                "show my grievance draft",
                "en",
                "test-phone",
                "test-session",
                None,
                {"grievance": object(), "adv_booking": object()},
                {},
            )

        self.assertTrue(handled)
        get_specific.assert_called_once_with("test-phone", "grievance")
        get_all.assert_not_called()
        self.assertEqual(set_pending.call_args.args[1]["plugin"], "grievance")

    def test_selecting_generic_draft_opens_service_scoped_choice(self):
        from unittest.mock import MagicMock
        from services.chat_handlers import handle_pending_multi_draft

        grievance = {
            "plugin_name": "grievance",
            "draft_data": {"category": "Water"},
        }
        pending = {
            "status": "awaiting_multi_draft_choice",
            "drafts": [
                grievance,
                {"plugin_name": "adv_booking",
                "draft_data": {"location": "Green Park"}},
            ],
        }

        with (
            patch("services.chat_handlers.get_multi_draft_pending", return_value=pending),
            patch("services.chat_handlers.clear_multi_draft_pending"),
            patch("services.chat_handlers.set_pending_interruption") as set_choice,
            patch("services.chat_handlers.get_workflow_draft_key",
                return_value="draft_grievance"),
            patch("services.intent_service.process_user_message") as process,
            patch("services.voice_service.text_to_speech", return_value=""),
        ):
            graph = MagicMock()
            handled, _ = handle_pending_multi_draft(
                "1", "en", "test-phone", "test-session", {"grievance": graph}
            )

        self.assertTrue(handled)
        process.assert_not_called()
        self.assertEqual(set_choice.call_args.args[1]["plugin"], "grievance")
        self.assertEqual(
            set_choice.call_args.args[1]["status"],
            "awaiting_initiation_draft_choice",
        )

    def test_continue_resumes_the_selected_advertisement_draft(self):
        from unittest.mock import MagicMock
        from services.chat_handlers import (
            handle_draft_management,
            handle_pending_initiation_draft_choice,
        )

        draft_data = {"location": "Green Park"}
        pending = {}
        single_draft = {"plugin_name": "adv_booking", "draft_data": draft_data.copy()}
        graph = MagicMock()

        with (
            patch(
                "draft_switcher.MultiDraftSwitcher.inspect_and_render_switcher",
                return_value={
                    "has_drafts": True,
                    "count": 1,
                    "menu": "Advertisement draft",
                    "single_draft": single_draft,
                    "drafts": [single_draft],
                },
            ),
            patch(
                "services.chat_handlers.set_pending_interruption",
                side_effect=lambda _phone, value: pending.update(value),
            ),
            patch(
                "services.chat_handlers.get_pending_interruption",
                side_effect=lambda _phone: pending,
            ),
            patch("services.chat_handlers.clear_pending_interruption") as clear_pending,
            patch(
                "services.chat_handlers.get_workflow_draft_key",
                side_effect=[None, "draft_adv_booking"],
            ),
            patch("services.intent_service.process_user_message", return_value={"response": "Resumed"}) as process,
            patch("services.chat_handlers.text_to_speech", return_value=""),
            patch("services.voice_service.text_to_speech", return_value=""),
        ):
            handled, review = handle_draft_management(
                "draft_resume", "drafts", "en", "test-phone", "test-session",
                "adv_booking", {"adv_booking": graph}, {},
            )
            self.assertTrue(handled)
            self.assertEqual(
                pending,
                {
                    "plugin": "adv_booking",
                    "status": "awaiting_initiation_draft_choice",
                    "draft_data": draft_data,
                },
            )
            self.assertEqual(review["options"][0], "1. Continue Application")

            handled, result = handle_pending_initiation_draft_choice(
                "Continue Application", "en", "test-phone", "test-session",
                {"adv_booking": graph},
            )

        self.assertTrue(handled)
        self.assertEqual(result["response"], "Resumed")
        graph.update_state.assert_called_once_with(
            {"configurable": {"thread_id": "test-phone"}},
            {"draft_adv_booking": draft_data},
        )
        process.assert_called_once_with(
            "continue", "test-phone", "test-session",
            target_workflow="adv_booking", user_language="en",
        )
        clear_pending.assert_called_once_with("test-phone")

    def test_start_new_operates_only_on_the_selected_service(self):
        from unittest.mock import MagicMock
        from services.chat_handlers import handle_pending_initiation_draft_choice

        pending = {
            "plugin": "adv_booking",
            "status": "awaiting_initiation_draft_choice",
            "draft_data": {"location": "Green Park"},
        }
        graph = MagicMock()

        with (
            patch("services.chat_handlers.get_pending_interruption", return_value=pending),
            patch("services.chat_handlers.clear_pending_interruption") as clear_pending,
            patch("storage.qdrant_manager.MemoryManager.delete_draft_state") as delete_draft,
            patch("services.chat_handlers.get_workflow_draft_key", return_value="draft_adv_booking"),
            patch("services.chat_handlers.get_workflow_reset_draft", return_value={"location": None}),
            patch("services.chat_handlers.execute_workflow_plugin", return_value={"response": "New workflow"}) as start_workflow,
        ):
            handled, result = handle_pending_initiation_draft_choice(
                "Start New Application", "en", "test-phone", "test-session",
                {"adv_booking": graph, "grievance": MagicMock()},
                skip_tts=True,
            )

        self.assertTrue(handled)
        self.assertIn("New workflow", result["response"])
        delete_draft.assert_called_once_with("test-phone", "adv_booking")
        graph.update_state.assert_called_once_with(
            {"configurable": {"thread_id": "test-phone"}},
            {"draft_adv_booking": {"location": None}, "missing_fields": [], "messages": []},
        )
        start_workflow.assert_called_once_with(
            "adv_booking", "start", "en", "test-phone", "test-session", True,
            skip_tts=True,
        )
        clear_pending.assert_called_once_with("test-phone")

    def test_cancel_deletes_only_the_selected_service_draft(self):
        from unittest.mock import MagicMock
        from services.chat_handlers import handle_pending_initiation_draft_choice

        pending = {
            "plugin": "grievance",
            "status": "awaiting_initiation_draft_choice",
            "draft_data": {"category": "Water"},
        }
        grievance_graph = MagicMock()
        advertisement_graph = MagicMock()

        with (
            patch("services.chat_handlers.get_pending_interruption", return_value=pending),
            patch("services.chat_handlers.clear_pending_interruption") as clear_pending,
            patch("storage.qdrant_manager.MemoryManager.delete_draft_state") as delete_draft,
            patch("services.chat_handlers.get_workflow_draft_key", return_value="draft_grievance"),
            patch("services.chat_handlers.get_workflow_reset_draft", return_value={"category": None}),
            patch("services.voice_service.text_to_speech", return_value=""),
        ):
            handled, _ = handle_pending_initiation_draft_choice(
                "Cancel Draft", "en", "test-phone", "test-session",
                {"grievance": grievance_graph, "adv_booking": advertisement_graph},
            )

        self.assertTrue(handled)
        delete_draft.assert_called_once_with("test-phone", "grievance")
        grievance_graph.update_state.assert_called_once_with(
            {"configurable": {"thread_id": "test-phone"}},
            {"draft_grievance": {"category": None}, "missing_fields": [], "messages": []},
        )
        advertisement_graph.update_state.assert_not_called()
        clear_pending.assert_called_once_with("test-phone")

    def test_other_service_draft_request_leaves_pending_review(self):
        from services.chat_handlers import handle_pending_initiation_draft_choice

        pending = {
            "plugin": "adv_booking",
            "status": "awaiting_initiation_draft_choice",
            "draft_data": {"location": "Hauz Khas"},
        }
        workflows = {"adv_booking": object(), "grievance": object()}

        with (
            patch("services.chat_handlers.get_pending_interruption", return_value=pending),
            patch("services.chat_handlers.clear_pending_interruption") as clear_pending,
            patch(
                "services.chat_handlers._requested_draft_plugin",
                return_value="grievance",
            ),
            patch(
                "services.chat_handlers.handle_draft_management",
                return_value=(True, {"response": "Grievance draft review"}),
            ) as draft_management,
        ):
            handled, result = handle_pending_initiation_draft_choice(
                "grievance draft",
                "en",
                "test-phone",
                "test-session",
                workflows,
            )

        self.assertTrue(handled)
        self.assertEqual(result["response"], "Grievance draft review")
        clear_pending.assert_called_once_with("test-phone")
        self.assertEqual(draft_management.call_args.args[0], "draft_resume")
        self.assertEqual(draft_management.call_args.args[1], "grievance draft")

    def test_service_specific_delete_preserves_other_service_draft(self):
        from services.chat_handlers import handle_draft_management

        grievance_draft = {
            "plugin_name": "grievance",
            "draft_data": {"category": "Water"},
        }
        advertisement_draft = {
            "plugin_name": "adv_booking",
            "draft_data": {"location": "Green Park"},
        }
        grievance_graph = MagicMock()
        advertisement_graph = MagicMock()
        workflows = {
            "grievance": grievance_graph,
            "adv_booking": advertisement_graph,
        }

        with (
            patch(
                "storage.qdrant_manager.MemoryManager.get_all_draft_states",
                side_effect=[
                    [grievance_draft, advertisement_draft],
                    [advertisement_draft],
                ],
            ),
            patch(
                "storage.qdrant_manager.MemoryManager.delete_draft_state"
            ) as delete_draft,
            patch(
                "services.chat_handlers.get_workflow_draft_key",
                side_effect=lambda wf: {
                    "grievance": "draft_grievance",
                    "adv_booking": "draft_adv_booking",
                }[wf],
            ),
            patch(
                "services.chat_handlers.get_workflow_reset_draft",
                return_value={"category": None},
            ),
            patch("services.chat_handlers.get_pending_interruption", return_value=None),
            patch("services.chat_handlers.clear_pending_interruption"),
            patch("services.chat_handlers.clear_multi_draft_pending"),
            patch("storage.redis_manager.clear_short_term_memory"),
            patch("services.chat_handlers.text_to_speech", return_value=""),
        ):
            handled, result = handle_draft_management(
                "draft_delete",
                "delete my grievance drafts",
                "en",
                "test-phone",
                "test-session",
                None,
                workflows,
                {},
            )

        self.assertTrue(handled)
        self.assertIn("Grievance", result["response"])
        delete_draft.assert_called_once_with("test-phone", "grievance")
        grievance_graph.update_state.assert_called_once()
        advertisement_graph.update_state.assert_not_called()
    def test_out_of_range_delete_number_keeps_pending_menu_and_drafts(self):
        from services.chat_handlers import handle_draft_management

        drafts = [
            {
                "plugin_name": "grievance",
                "draft_data": {"category": "Water"},
            },
            {
                "plugin_name": "adv_booking",
                "draft_data": {"location": "Green Park"},
            },
        ]

        with (
            patch(
                "storage.qdrant_manager.MemoryManager.get_all_draft_states",
                return_value=drafts,
            ),
            patch(
                "storage.qdrant_manager.MemoryManager.delete_draft_state"
            ) as delete_draft,
            patch(
                "draft_switcher.MultiDraftSwitcher.inspect_and_render_switcher",
                return_value={
                    "menu": "Draft menu",
                    "options": ["1. Grievance", "2. Advertisement"],
                },
            ),
            patch(
                "services.chat_handlers.get_pending_interruption",
                return_value={"status": "awaiting_multi_draft_choice"},
            ),
            patch(
                "services.chat_handlers.clear_pending_interruption"
            ) as clear_pending,
            patch(
                "services.chat_handlers.clear_multi_draft_pending"
            ) as clear_multi,
            patch("storage.redis_manager.clear_short_term_memory") as clear_memory,
            patch("services.chat_handlers.text_to_speech", return_value=""),
        ):
            handled, result = handle_draft_management(
                "draft_delete",
                "delete 7",
                "en",
                "test-phone",
                "test-session",
                None,
                {"grievance": MagicMock(), "adv_booking": MagicMock()},
                {},
            )

        self.assertTrue(handled)
        self.assertIn("Invalid option", result["response"])
        self.assertIn("Draft menu", result["response"])
        delete_draft.assert_not_called()
        clear_pending.assert_not_called()
        clear_multi.assert_not_called()
        clear_memory.assert_not_called()
    def test_generic_delete_my_drafts_still_deletes_all(self):
        from services.chat_handlers import handle_draft_management

        drafts = [
            {
                "plugin_name": "grievance",
                "draft_data": {"category": "Water"},
            },
            {
                "plugin_name": "adv_booking",
                "draft_data": {"location": "Green Park"},
            },
        ]
        workflows = {
            "grievance": MagicMock(),
            "adv_booking": MagicMock(),
        }

        with (
            patch(
                "storage.qdrant_manager.MemoryManager.get_all_draft_states",
                return_value=drafts,
            ),
            patch(
                "storage.qdrant_manager.MemoryManager.delete_draft_state"
            ) as delete_draft,
            patch(
                "services.chat_handlers.get_workflow_draft_key",
                side_effect=lambda wf: {
                    "grievance": "draft_grievance",
                    "adv_booking": "draft_adv_booking",
                }[wf],
            ),
            patch(
                "services.chat_handlers.get_workflow_reset_draft",
                return_value={},
            ),
            patch("services.chat_handlers.get_pending_interruption", return_value=None),
            patch("services.chat_handlers.clear_pending_interruption"),
            patch("services.chat_handlers.clear_multi_draft_pending"),
            patch("storage.redis_manager.clear_short_term_memory"),
            patch("services.chat_handlers.text_to_speech", return_value=""),
        ):
            handled, result = handle_draft_management(
                "draft_delete",
                "delete my drafts",
                "en",
                "test-phone",
                "test-session",
                None,
                workflows,
                {},
            )

        self.assertTrue(handled)
        self.assertEqual(
            result["response"],
            "Your saved drafts have been deleted successfully.",
        )
        delete_draft.assert_called_once_with("test-phone")
        for graph in workflows.values():
            graph.update_state.assert_called_once()


class TestAbandonedConsentCleanup(unittest.TestCase):
    def test_resets_empty_consent_pending_workflow(self):
        from services.chat_handlers import _clear_abandoned_consent_states

        graph = MagicMock()
        graph.get_state.return_value = SimpleNamespace(
            values={"draft_grievance": {"_consent_pending": True}}
        )
        config = {"configurable": {"thread_id": "test-phone"}}

        with (
            patch(
                "services.chat_handlers.get_workflow_draft_key",
                return_value="draft_grievance",
            ),
            patch(
                "services.chat_handlers.get_workflow_reset_draft",
                return_value={"category": None},
            ),
        ):
            _clear_abandoned_consent_states(
                "test-phone", "test-session", {"grievance": graph}
            )

        graph.update_state.assert_called_once_with(
            config,
            {
                "draft_grievance": {"category": None},
                "missing_fields": [],
                "messages": [],
            },
        )

    def test_preserves_consent_pending_workflow_with_user_data(self):
        from services.chat_handlers import _clear_abandoned_consent_states

        graph = MagicMock()
        graph.get_state.return_value = SimpleNamespace(
            values={
                "draft_grievance": {
                    "_consent_pending": True,
                    "category": "Road damage",
                }
            }
        )

        with patch(
            "services.chat_handlers.get_workflow_draft_key",
            return_value="draft_grievance",
        ):
            _clear_abandoned_consent_states(
                "test-phone", "test-session", {"grievance": graph}
            )

        graph.update_state.assert_not_called()