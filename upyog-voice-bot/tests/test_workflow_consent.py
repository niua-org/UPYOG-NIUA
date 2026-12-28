import unittest
from unittest.mock import patch

from langchain_core.messages import AIMessage, HumanMessage
from workflow.workflow_helper import build_consent_node, make_consent_node


class TestWorkflowConsent(unittest.TestCase):
    def test_continue_resume_and_go_ahead_do_not_grant_pending_consent(self):
        consent_node = make_consent_node(
            "grievance",
            "draft_grievance",
            ["category"],
        )

        for reply in ("continue", "resume", "go ahead"):
            with self.subTest(reply=reply):
                draft = {
                    "category": "Roads",
                    "_consent_pending": True,
                    "_consent_granted": False,
                }
                result = consent_node(
                    {
                        "messages": [HumanMessage(content=reply)],
                        "phone_number": "test-phone",
                        "user_language": "en",
                        "draft_grievance": draft,
                    }
                )

                self.assertFalse(result["draft_grievance"]["_consent_granted"])
                self.assertTrue(result["draft_grievance"]["_consent_pending"])
                self.assertIsInstance(result["messages"][-1], AIMessage)

    def test_explicit_affirmative_grants_pending_consent(self):
        draft = {
            "category": "Roads",
            "_consent_pending": True,
            "_consent_granted": False,
        }
        consent_node = make_consent_node(
            "grievance",
            "draft_grievance",
            ["category"],
        )

        result = consent_node(
            {
                "messages": [HumanMessage(content="Yes, proceed")],
                "phone_number": "test-phone",
                "user_language": "en",
                "draft_grievance": draft,
            }
        )

        self.assertTrue(result["draft_grievance"]["_consent_granted"])
        self.assertFalse(result["draft_grievance"]["_consent_pending"])

    def test_build_consent_node_does_not_treat_resume_words_as_consent(self):
        for reply in ("continue", "resume", "[resume_draft]"):
            with self.subTest(reply=reply):
                draft = {
                    "category": None,
                    "_consent_pending": False,
                    "_consent_granted": False,
                }
                state = {
                    "messages": [HumanMessage(content=reply)],
                    "phone_number": "test-phone",
                    "user_language": "en",
                }

                with patch(
                    "storage.qdrant_manager.MemoryManager.save_long_term_interaction"
                ):
                    result = build_consent_node(
                        "grievance",
                        draft,
                        "draft_grievance",
                        ["category"],
                        state,
                    )

                self.assertIsNotNone(result)
                self.assertFalse(result["draft_grievance"]["_consent_granted"])
                self.assertTrue(result["draft_grievance"]["_consent_pending"])

    def test_consent_node_reprompts_with_configured_language_text(self):
        config = {
            "system_messages": {
                "workflow_templates": {
                    "consent_reprompt": {
                        "en": "Choose Yes or No.",
                        "hi": "हाँ या नहीं चुनें।",
                    },
                    "consent_options": {
                        "en": ["Yes, proceed", "No, cancel"],
                        "hi": ["हाँ, आगे बढ़ें", "नहीं, रद्द करें"],
                    },
                }
            }
        }

        for language, prompt in (
            ("en", "Choose Yes or No."),
            ("hi", "हाँ या नहीं चुनें।"),
        ):
            with self.subTest(language=language):
                consent_node = make_consent_node(
                    "grievance",
                    "draft_grievance",
                    ["category"],
                )

                with patch(
                    "workflow.workflow_helper._get_system_config",
                    return_value=config,
                ):
                    result = consent_node(
                        {
                            "messages": [
                                HumanMessage(content="What happens next?")
                            ],
                            "phone_number": "test-phone",
                            "user_language": language,
                            "draft_grievance": {
                                "category": "Roads",
                                "_consent_pending": True,
                                "_consent_granted": False,
                            },
                        }
                    )

                self.assertIn(prompt, result["messages"][-1].content)
                self.assertEqual(result["input_type"], "dropdown")
                self.assertEqual(
                    result["options"],
                    config["system_messages"]["workflow_templates"]
                    ["consent_options"][language],
                )
                self.assertTrue(
                    result["draft_grievance"]["_consent_pending"]
                )
    def test_grievance_cancel_during_initial_consent_is_deferred(self):
        from workflow.grievance import intent_and_ui_node

        state = {
            "messages": [HumanMessage(content="No, cancel")],
            "phone_number": "test-phone",
            "draft_grievance": {
                "category": "Roads",
                "_consent_pending": True,
                "_consent_granted": False,
            },
        }

        with patch(
            "workflow.grievance.MemoryManager.delete_draft_state"
        ) as delete_draft:
            intent_and_ui_node(state)

        delete_draft.assert_not_called()

    def test_advertisement_cancel_during_initial_consent_is_deferred(self):
        from workflow.adv_booking import intent_and_ui_node

        state = {
            "messages": [HumanMessage(content="No, cancel")],
            "phone_number": "test-phone",
            "user_language": "en",
            "draft_booking": {
                "_consent_pending": True,
                "_consent_granted": False,
            },
        }

        with patch(
            "workflow.adv_booking.MemoryManager.delete_draft_state"
        ) as delete_draft:
            intent_and_ui_node(state)

        delete_draft.assert_not_called()