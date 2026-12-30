import unittest
from services.nlu_lexicon import parse_menu_selection,is_question_like,is_generic_service_initiation, contains_any_word, is_draft_menu_refresh
from draft_switcher import MultiDraftSwitcher


class TestMenuSelectionAndNumericAmbiguity(unittest.TestCase):
    def setUp(self):
        self.drafts = [
            {"plugin_name": "grievance", "draft_data": {"category": "Water"}},
            {"plugin_name": "adv_booking", "draft_data": {"location": "Green Park"}},
        ]

    def test_quantity_phrases_do_not_select_option(self):
        for phrase in [
            "I want to see my 2 drafts",
            "Show me my 2 drafts",
            "I have 2 saved applications",
        ]:
            with self.subTest(phrase=phrase):
                self.assertIsNone(parse_menu_selection(phrase, max_options=4))
                self.assertIsNone(MultiDraftSwitcher.resolve_citizen_selection(phrase, self.drafts))

    def test_explicit_option_and_ordinal_selection(self):
        self.assertEqual(parse_menu_selection("Select option 2", max_options=4), 2)
        self.assertEqual(
            MultiDraftSwitcher.resolve_citizen_selection("Select option 2", self.drafts)["plugin_name"],
            "adv_booking",
        )
        self.assertEqual(
            MultiDraftSwitcher.resolve_citizen_selection("I want to continue my second draft", self.drafts)["plugin_name"],
            "adv_booking",
        )

    def test_service_name_selection(self):
        self.assertEqual(
            MultiDraftSwitcher.resolve_citizen_selection("I want advertisement booking", self.drafts)["plugin_name"],
            "adv_booking",
        )
    def test_questions_do_not_select_menu_options(self):
        for phrase in [
            "Can you explain option 2?",
            "What is option 1?",
            "How does option 2 work?",
        ]:
            with self.subTest(phrase=phrase):
                self.assertIsNone(parse_menu_selection(phrase, max_options=4))

    def test_is_question_like_helper(self):
        self.assertTrue(is_question_like("What is option 1?"))
        self.assertTrue(is_question_like("how to book an ad"))
        self.assertFalse(is_question_like("option 2"))
        self.assertTrue(is_question_like("2?"))
        self.assertIsNone(parse_menu_selection("2?", max_options=4))

    def test_service_names_checked_before_fillers(self):
        self.assertTrue(is_generic_service_initiation("advertisement booking"))
        self.assertTrue(is_generic_service_initiation("start advertisement booking"))

    def test_hindi_service_name_selection(self):
        self.assertEqual(
            MultiDraftSwitcher.resolve_citizen_selection("विज्ञापन बुकिंग", self.drafts)["plugin_name"],
            "adv_booking",
        )
        self.assertIsNone(
            MultiDraftSwitcher.resolve_citizen_selection("2. शिकायत दर्ज करें", self.drafts)
        )
        self.assertIsNone(
            MultiDraftSwitcher.resolve_citizen_selection("1. विज्ञापन बुकिंग", self.drafts)
        )

    def test_questions_do_not_resolve_drafts(self):
        for phrase in [
            "Can you explain option 1?",
            "What is option 2?",
            "How does advertisement booking work?",
            "Can I continue my grievance?",
        ]:
            with self.subTest(phrase=phrase):
                self.assertIsNone(
                    MultiDraftSwitcher.resolve_citizen_selection(
                        phrase, self.drafts
                    )
                )

    def test_question_without_question_mark(self):
        # Desirable behaviour: natural-language questions should not
        # become menu selections just because punctuation is omitted.
        self.assertTrue(is_question_like("Can you explain option 1"))
        self.assertTrue(is_question_like("Could you explain option 2"))

    def test_hindi_contradictory_selection(self):
        self.assertIsNone(
            MultiDraftSwitcher.resolve_citizen_selection(
                "2. शिकायत दर्ज करें", self.drafts
            )
        )
        self.assertIsNone(
            MultiDraftSwitcher.resolve_citizen_selection(
                "1. विज्ञापन बुकिंग", self.drafts
            )
        )

    def test_hindi_service_names_resolve_correctly(self):
        result = MultiDraftSwitcher.resolve_citizen_selection(
            "विज्ञापन बुकिंग", self.drafts
        )
        self.assertIsNotNone(result)
        self.assertEqual(result["plugin_name"], "adv_booking")

        result = MultiDraftSwitcher.resolve_citizen_selection(
            "शिकायत दर्ज करें", self.drafts
        )
        self.assertIsNotNone(result)
        self.assertEqual(result["plugin_name"], "grievance")

    def test_word_boundary_prevents_partial_matches(self):
        self.assertFalse(contains_any_word("already submitted", {"ad"}))
        self.assertFalse(contains_any_word("complaintant", {"complaint"}))
        self.assertTrue(contains_any_word("book an ad", {"ad"}))

    def test_devanagari_word_boundary(self):
        self.assertTrue(
            contains_any_word("2. शिकायत दर्ज करें", {"शिकायत दर्ज करें"})
        )

    def test_empty_and_unrecognised_inputs(self):
        for phrase in ["", "   ", "hello", "maybe one of them"]:
            with self.subTest(phrase=phrase):
                self.assertIsNone(
                    MultiDraftSwitcher.resolve_citizen_selection(
                        phrase, self.drafts
                    )
                )

    def test_out_of_range_menu_selection(self):
        self.assertIsNone(
            MultiDraftSwitcher.resolve_citizen_selection("5", self.drafts)
        )

    def test_third_draft_number_is_selectable_when_three_drafts_exist(self):
        drafts = self.drafts + [
            {
                "plugin_name": "trade_license",
                "draft_data": {"license_number": "TL-123"},
            }
        ]

        for phrase in ("3", "option 3"):
            with self.subTest(phrase=phrase):
                selected = MultiDraftSwitcher.resolve_citizen_selection(
                    phrase,
                    drafts,
                )
                self.assertIsNotNone(selected)
                self.assertEqual(selected["plugin_name"], "trade_license")

    def test_drafts_command_is_not_a_selection(self):
        for phrase in [
            "draft",
            "drafts",
            "my drafts",
            "show drafts",
            "saved drafts",
        ]:
            with self.subTest(phrase=phrase):
                self.assertIsNone(
                    MultiDraftSwitcher.resolve_citizen_selection(
                        phrase, self.drafts
                    )
                )

    def test_quantity_phrases_do_not_mutate_drafts(self):
        original = [
            {"plugin_name": d["plugin_name"],
             "draft_data": d["draft_data"].copy()}
            for d in self.drafts
        ]

        for phrase in [
            "I have 2 drafts",
            "Show me 2 applications",
            "I want to book 2 advertisements",
        ]:
            MultiDraftSwitcher.resolve_citizen_selection(
                phrase, self.drafts
            )

        self.assertEqual(self.drafts, original)

    def test_explanation_questions_are_not_menu_selections_but_actions_remain_actionable(self):
        from services.chat_handlers import is_informational_question

        self.assertTrue(is_question_like("Can you explain option 1"))
        self.assertTrue(is_question_like("Could you explain option 2"))
        self.assertIsNone(parse_menu_selection("Can you explain option 1", max_options=4))
        self.assertEqual(parse_menu_selection("option 1", max_options=4), 1)

        self.assertFalse(is_question_like("Can you book an advertisement?"))
        self.assertFalse(
            is_informational_question(
                "Can you book an advertisement?",
                {"intent": "adv_candidate", "is_question": True},
            )
        )


    def test_draft_refresh_variants_match_without_matching_menu_choices(self):
        for phrase in (
            "draft",
            "drafts",
            "my drafts",
            "show drafts",
            "show my drafts",
            "my saved drafts",
            "show my saved drafts",
            "refresh drafts",
            "drafts please",
        ):
            with self.subTest(phrase=phrase):
                self.assertTrue(is_draft_menu_refresh(phrase))

        self.assertFalse(is_draft_menu_refresh("option 1"))

    def test_question_preserves_menu_and_followup_selection_opens_draft_review(self):
        from unittest.mock import patch
        from services.chat_handlers import handle_pending_multi_draft

        pending = {
            "status": "awaiting_multi_draft_choice",
            "drafts": [
                {"plugin_name": "grievance", "draft_data": {"category": "Water"}},
                {"plugin_name": "adv_booking", "draft_data": {"location": "Green Park"}},
            ],
        }

        with (
            patch("services.chat_handlers.get_multi_draft_pending", return_value=pending),
            patch("services.chat_handlers.clear_multi_draft_pending") as clear_pending,
            patch("services.chat_handlers.set_pending_interruption") as set_choice,
            patch("services.intent_service.process_user_message") as process,
            patch("services.voice_service.text_to_speech", return_value=""),
        ):
            handled, _ = handle_pending_multi_draft(
                "Can you explain option 1", "en", "test-phone", "test-session", {}
            )
            self.assertFalse(handled)
            clear_pending.assert_not_called()
            set_choice.assert_not_called()

            handled, result = handle_pending_multi_draft(
                "1", "en", "test-phone", "test-session", {}
            )
            self.assertTrue(handled)
            self.assertIn("Grievance Draft", result["response"])
            self.assertEqual(
                result["options"],
                [
                    "1. Continue Application",
                    "2. Start New Application",
                    "3. Cancel Draft",
                ],
            )
            clear_pending.assert_called_once_with("test-phone")
            set_choice.assert_called_once_with(
                "test-phone",
                {
                    "plugin": "grievance",
                    "status": "awaiting_initiation_draft_choice",
                    "draft_data": {"category": "Water"},
                },
            )
            # Selecting a draft opens its review card; it must not resume immediately.
            process.assert_not_called()

    def test_refreshing_pending_draft_menu_does_not_warn(self):
        from unittest.mock import patch
        from services.chat_handlers import handle_pending_multi_draft

        pending = {
            "status": "awaiting_multi_draft_choice",
            "drafts": [
                {"plugin_name": "grievance", "draft_data": {"category": "Water"}},
                {"plugin_name": "adv_booking", "draft_data": {"location": "Green Park"}},
            ],
        }

        with (
            patch("services.chat_handlers.get_multi_draft_pending", return_value=pending),
            patch(
                "draft_switcher.MultiDraftSwitcher.inspect_and_render_switcher",
                return_value={"menu": "Draft menu", "options": ["1. Grievance", "2. Advertisement"]},
            ),
            patch("services.voice_service.text_to_speech", return_value=""),
        ):
            for phrase in ("drafts", "show my drafts", "show my saved drafts", "I want to see my drafts", "Could you list saved drafts?", "Can you display my saved drafts please"):
                with self.subTest(phrase=phrase):
                    handled, result = handle_pending_multi_draft(
                        phrase, "en", "test-phone", "test-session", {}
                    )
                    self.assertTrue(handled)
                    self.assertEqual(result["response"], "Draft menu")
                    self.assertNotIn("Invalid option", result["response"])

    def test_advertisement_plural_alias_triggers_existing_draft_review_path(self):
        from services.nlu_lexicon import _load_generic_initiation_vocab

        _load_generic_initiation_vocab.cache_clear()
        self.addCleanup(_load_generic_initiation_vocab.cache_clear)

        self.assertTrue(is_generic_service_initiation("book an adv"))

    def test_exact_draft_choices_accept_common_phrasing_only(self):
        from services.nlu_lexicon import (
            is_exact_draft_continue_choice,
            is_exact_draft_start_new_choice,
            is_exact_draft_cancel_choice,
        )

        self.assertTrue(
            is_exact_draft_continue_choice("I want to continue my application")
        )
        self.assertTrue(
            is_exact_draft_start_new_choice("Please start a new application")
        )
        self.assertTrue(
            is_exact_draft_cancel_choice("Could you delete my draft?")
        )

        self.assertFalse(is_exact_draft_start_new_choice("I have 2 complaints"))
        self.assertFalse(is_exact_draft_cancel_choice("3 days ago"))

    def test_normalized_adv_alias_is_a_service_draft_refresh(self):
        from services.normalizer import normalize_voice_and_text

        normalized, _, _ = normalize_voice_and_text("show my adv draft")

        self.assertTrue(
            is_draft_menu_refresh(
                normalized,
                service_terms=MultiDraftSwitcher.service_terms("adv_booking"),
            )
        )



class TestPendingNewServicePicker(unittest.TestCase):
    def _dispatch_with_pending_picker(self, user_input, intent_data, faq_result=(False, None)):
        from unittest.mock import patch
        from services.chat_handlers import dispatch_chat_request

        pending = {"status": "starting_new_from_menu"}

        with (
            patch(
                "services.normalizer.normalize_voice_and_text",
                side_effect=lambda text: (text, False, []),
            ),
            patch(
                "services.chat_handlers.handle_pending_multi_draft",
                return_value=(False, None),
            ),
            patch(
                "services.chat_handlers.handle_pending_initiation_draft_choice",
                return_value=(False, None),
            ),
            patch(
                "services.chat_handlers.get_pending_interruption",
                return_value=pending,
            ),
            patch("services.chat_handlers.clear_pending_interruption") as clear_pending,
            patch(
                "services.chat_handlers.detect_special_intents",
                return_value=None,
            ),
            patch(
                "services.intent_service.classify_intent",
                return_value=intent_data,
            ),
            patch(
                "services.chat_handlers.resolve_active_and_target_plugin",
                return_value=(None, None, None),
            ),
            patch(
                "services.chat_handlers.handle_workflow_interruption_or_faq",
                return_value=faq_result,
            ) as faq_handler,
            patch(
                "services.chat_handlers.handle_draft_management",
                return_value=(True, {"response": "Saved drafts menu"}),
            ) as draft_handler,
            patch("services.chat_handlers.text_to_speech", return_value=""),
        ):
            response = dispatch_chat_request(
                user_input=user_input,
                user_language="en",
                detected_script="latin",
                history=[],
                session_id="test-session",
                phone_anchor="test-phone",
                is_authenticated=True,
                cached_info=None,
                workflows={"grievance": object(), "adv_booking": object()},
                services_registry=[],
                system_config={},
            )

        return response, clear_pending, draft_handler, faq_handler

    def test_invalid_reply_reprompts_and_keeps_picker_pending(self):
        from services.chat_messages import NEW_SERVICE_OPTIONS, NEW_SERVICE_PROMPT

        response, clear_pending, draft_handler, faq_handler = (
            self._dispatch_with_pending_picker(
                "I like pizza",
                {"intent": "unknown", "is_question": False},
            )
        )

        self.assertIn("Invalid option", response["response"])
        self.assertIn(NEW_SERVICE_PROMPT["en"], response["response"])
        self.assertEqual(response["options"], NEW_SERVICE_OPTIONS["en"])
        clear_pending.assert_not_called()
        draft_handler.assert_not_called()
        faq_handler.assert_not_called()

    def test_question_answers_faq_and_clears_picker(self):
        response, clear_pending, draft_handler, faq_handler = (
            self._dispatch_with_pending_picker(
                "What is property tax?",
                {"intent": "faq", "is_question": True},
                faq_result=(True, {"response": "Property tax FAQ"}),
            )
        )

        self.assertEqual(response["response"], "Property tax FAQ")
        clear_pending.assert_called_once_with("test-phone")
        draft_handler.assert_not_called()
        faq_handler.assert_called_once()

    def test_drafts_command_returns_to_saved_drafts_menu(self):
        response, clear_pending, draft_handler, faq_handler = (
            self._dispatch_with_pending_picker(
                "drafts",
                {"intent": "draft_resume", "is_question": False},
            )
        )

        self.assertEqual(response["response"], "Saved drafts menu")
        clear_pending.assert_called_once_with("test-phone")
        draft_handler.assert_called_once()
        self.assertEqual(draft_handler.call_args.args[:2], ("draft_resume", "drafts"))
        faq_handler.assert_not_called()

    def test_service_specific_draft_request_exits_pending_new_service_picker(self):
        cases = (
            ("show my grievance draft", "grievance_candidate"),
            ("show my complaint draft", "grievance_candidate"),
            ("show my ad draft", "adv_candidate"),
            ("show my adv draft", "adv_candidate"),
            ("show my advertisement draft", "adv_candidate"),
        )

        for phrase, intent in cases:
            with self.subTest(phrase=phrase):
                response, clear_pending, draft_handler, faq_handler = (
                    self._dispatch_with_pending_picker(
                        phrase,
                        {"intent": intent, "is_question": False},
                    )
                )

                self.assertEqual(response["response"], "Saved drafts menu")
                self.assertNotIn("Invalid option", response["response"])
                clear_pending.assert_called_once_with("test-phone")
                draft_handler.assert_called_once()
                self.assertEqual(
                    draft_handler.call_args.args[:2],
                    ("draft_resume", phrase),
                )
                faq_handler.assert_not_called()
    def test_hindi_new_service_picker_number_uses_hindi_option(self):
        from unittest.mock import patch
        from services.chat_handlers import dispatch_chat_request
        from services.chat_messages import NEW_SERVICE_OPTIONS

        pending = {"status": "starting_new_from_menu"}
        workflows = {
            "grievance": object(),
            "adv_booking": object(),
        }

        with (
            patch(
                "services.normalizer.normalize_voice_and_text",
                side_effect=lambda text: (text, False, []),
            ),
            patch(
                "services.chat_handlers.handle_pending_multi_draft",
                return_value=(False, None),
            ),
            patch(
                "services.chat_handlers.get_pending_interruption",
                return_value=pending,
            ),
            patch("services.chat_handlers.clear_pending_interruption"),
            patch(
                "services.chat_handlers.detect_special_intents",
                return_value=None,
            ),
            patch(
                "services.intent_service.classify_intent",
                return_value={
                    "intent": "grievance_candidate",
                    "service": "grievance",
                    "is_question": False,
                },
            ) as classify,
            patch(
                "services.chat_handlers.resolve_active_and_target_plugin",
                return_value=(None, None, "grievance"),
            ),
            patch(
                "services.chat_handlers.get_workflow_draft_key",
                return_value=None,
            ),
            patch(
                "storage.qdrant_manager.MemoryManager.delete_draft_state"
            ),
            patch(
                "services.chat_handlers.execute_workflow_plugin",
                return_value={"response": "Grievance workflow reached"},
            ) as execute_workflow,
            patch(
                "services.chat_handlers.handle_workflow_interruption_or_faq",
                return_value=(False, None),
            ),
            patch(
                "services.chat_handlers.handle_draft_management",
                return_value=(False, None),
            ),
            patch("services.chat_handlers.text_to_speech", return_value=""),
            patch("services.voice_service.text_to_speech", return_value=""),
        ):
            response = dispatch_chat_request(
                user_input="1",
                user_language="hi",
                detected_script="devanagari",
                history=[],
                session_id="test-session",
                phone_anchor="test-phone",
                is_authenticated=True,
                cached_info=None,
                workflows=workflows,
                services_registry=[],
                system_config={
                    "system_messages": {
                        "workflow_intents": ["grievance_candidate"],
                    }
                },
            )

        self.assertEqual(
            classify.call_args.args[0],
            NEW_SERVICE_OPTIONS["hi"][0],
        )
        self.assertEqual(response["response"], "Grievance workflow reached")
        execute_workflow.assert_called_once()
        self.assertEqual(execute_workflow.call_args.args[0], "grievance")

    def test_service_terms_keep_explicit_plural_aliases_only(self):
        grievance_terms = MultiDraftSwitcher.service_terms("grievance")
        advertisement_terms = MultiDraftSwitcher.service_terms("adv_booking")

        self.assertIn("grievance", grievance_terms)
        self.assertIn("grievances", grievance_terms)
        self.assertIn("complaints", grievance_terms)

        self.assertIn("ads", advertisement_terms)
        self.assertNotIn("advertisements", advertisement_terms)
        self.assertNotIn("hoardings", advertisement_terms)


    def test_out_of_domain_keeps_standard_reply_and_clears_picker(self):
        response, clear_pending, draft_handler, faq_handler = (
            self._dispatch_with_pending_picker(
                "I need a pizza",
                {"intent": "out_of_domain", "is_question": False},
            )
        )

        self.assertEqual(response["mode"], "blocked")
        self.assertIn("UPYOG", response["response"])
        clear_pending.assert_called_once_with("test-phone")
        draft_handler.assert_not_called()
        faq_handler.assert_not_called()

class TestPendingDraftReviewRouting(unittest.TestCase):
    def _dispatch(
        self,
        user_input,
        intent_data,
        target_result=(None, None, None),
        system_config=None,
    ):
        from unittest.mock import patch
        from services.chat_handlers import dispatch_chat_request

        pending = {
            "plugin": "grievance",
            "status": "awaiting_initiation_draft_choice",
            "draft_data": {"category": "Roads"},
        }

        with (
            patch(
                "services.normalizer.normalize_voice_and_text",
                side_effect=lambda text: (text, False, []),
            ),
            patch(
                "services.chat_handlers.handle_pending_multi_draft",
                return_value=(False, None),
            ),
            patch(
                "services.chat_handlers.get_pending_interruption",
                return_value=pending,
            ),
            patch("services.chat_handlers.clear_pending_interruption") as clear_pending,
            patch(
                "services.chat_handlers.detect_special_intents",
                return_value=None,
            ),
            patch(
                "services.intent_service.classify_intent",
                return_value=intent_data,
            ),
            patch(
                "services.chat_handlers.resolve_active_and_target_plugin",
                return_value=target_result,
            ),
            patch(
                "services.chat_handlers.handle_pending_initiation_draft_choice"
            ) as review_handler,
            patch(
                "services.chat_handlers.handle_workflow_interruption_or_faq",
                return_value=(False, None),
            ),
            patch(
                "services.chat_handlers.handle_draft_management",
                return_value=(False, None),
            ),
            patch(
                "services.chat_handlers.is_informational_question",
                return_value=False,
            ),
            patch(
                "services.chat_handlers.execute_workflow_plugin",
                return_value={"response": "Grievance workflow reached"},
            ) as execute_workflow,
            patch(
                "services.intent_service.build_greeting_response",
                return_value="Hello",
            ),
            patch("services.voice_service.text_to_speech", return_value=""),
            patch(
                "services.chat_handlers.handle_pending_initiation_draft_choice",
                return_value=(
                    True,
                    {
                        "response": (
                            "I couldn't find any saved drafts for your account."
                        )
                    },
                ),
            ) as review_handler,
            patch("services.chat_handlers.text_to_speech", return_value=""),
        ):
            response = dispatch_chat_request(
                user_input=user_input,
                user_language="en",
                detected_script="latin",
                history=[],
                session_id="test-session",
                phone_anchor="test-phone",
                is_authenticated=True,
                cached_info=None,
                workflows={"grievance": object(), "adv_booking": object()},
                services_registry=[],
                system_config=system_config or {},
            )

        return response, clear_pending, review_handler, execute_workflow

    def test_greeting_exits_pending_draft_review(self):
        response, clear_pending, review_handler, _ = self._dispatch(
            "hi",
            {"intent": "greeting", "is_question": False},
        )

        self.assertEqual(response["response"], "Hello")
        clear_pending.assert_called_once_with("test-phone")
        review_handler.assert_not_called()

    def test_bye_exits_pending_draft_review(self):
        response, clear_pending, review_handler, _ = self._dispatch(
            "bye",
            {"intent": "end_conversation", "is_question": False},
        )

        self.assertNotIn("Invalid option", response["response"])
        clear_pending.assert_called_once_with("test-phone")
        review_handler.assert_not_called()

    def test_login_exits_pending_draft_review(self):
        from unittest.mock import patch

        with patch(
            "services.chat_handlers.handle_login_intent",
            return_value=(True, {"response": "Login guidance"}),
        ) as login_handler:
            response, clear_pending, review_handler, _ = self._dispatch(
                "login",
                {"intent": "login_query", "is_question": True},
            )

        self.assertEqual(response["response"], "Login guidance")
        clear_pending.assert_called_once_with("test-phone")
        review_handler.assert_not_called()
        login_handler.assert_called_once()

    def test_no_declines_pending_draft_review_without_deleting_draft(self):
        from services.chat_messages import DRAFT_REVIEW_DECLINED_MSG

        response, clear_pending, review_handler, _ = self._dispatch(
            "no",
            {"intent": "faq", "is_question": False},
        )

        self.assertEqual(
            response["response"],
            DRAFT_REVIEW_DECLINED_MSG["en"],
        )
        clear_pending.assert_called_once_with("test-phone")
        review_handler.assert_not_called()

    def test_new_grievance_description_exits_pending_draft_review(self):
        response, clear_pending, review_handler, execute_workflow = self._dispatch(
            "there is garbage near my house",
            {"intent": "grievance_candidate", "is_question": False},
            target_result=(None, None, "grievance"),
            system_config={
                "system_messages": {
                    "workflow_intents": ["grievance_candidate"],
                }
            },
        )

        self.assertEqual(response["response"], "Grievance workflow reached")
        clear_pending.assert_called_once_with("test-phone")
        review_handler.assert_not_called()
        execute_workflow.assert_called_once()

    def test_question_mark_draft_refresh_routes_to_draft_retrieval(self):
        from unittest.mock import patch
        from services.chat_handlers import handle_pending_initiation_draft_choice

        pending = {
            "plugin": "grievance",
            "status": "awaiting_initiation_draft_choice",
            "draft_data": {"category": "Roads"},
        }

        with (
            patch(
                "services.chat_handlers.get_pending_interruption",
                return_value=pending,
            ),
            patch(
                "services.chat_handlers.clear_pending_interruption"
            ) as clear_pending,
            patch(
                "services.chat_handlers.is_question_like",
                return_value=True,
            ),
            patch(
                "services.chat_handlers.handle_draft_management",
                return_value=(True, {"response": "Saved drafts menu"}),
            ) as draft_management,
        ):
            handled, response = handle_pending_initiation_draft_choice(
                "show my drafts?",
                "en",
                "test-phone",
                "test-session",
                {"grievance": object(), "adv_booking": object()},
            )

        self.assertTrue(handled)
        self.assertEqual(response["response"], "Saved drafts menu")
        clear_pending.assert_called_once_with("test-phone")
        draft_management.assert_called_once()
        self.assertEqual(
            draft_management.call_args.args[:2],
            ("draft_resume", "show my drafts?"),
        )
    def test_service_draft_request_precedes_candidate_intent_exit(self):
        from services.normalizer import normalize_voice_and_text

        normalized, _, _ = normalize_voice_and_text("show my adv draft")
        response, _, review_handler, execute_workflow = self._dispatch(
            normalized,
            {
                "intent": "adv_candidate",
                "service": "adv_booking",
                "is_question": False,
            },
            target_result=(None, None, "adv_booking"),
        )

        self.assertEqual(
            response["response"],
            "I couldn't find any saved drafts for your account.",
        )
        self.assertNotIn("Invalid option", response["response"])
        review_handler.assert_called_once()
        execute_workflow.assert_not_called()
