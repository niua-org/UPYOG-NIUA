import unittest
from services.nlu_lexicon import parse_menu_selection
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