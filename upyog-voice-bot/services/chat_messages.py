"""
Centralized UI text, prompts, and options displayed to citizens in chat handlers.
Keeps services/chat_handlers.py focused purely on routing and dialogue orchestration.
"""

# Option 3 in Multi-Draft menu ("Start a New Service Request")
NEW_SERVICE_PROMPT = {
    "en": "Sure! Which service would you like to start? You can file a grievance or book an advertisement space.",
    "hi": "अवश्य! आप कौन सी सेवा शुरू करना चाहते हैं? आप शिकायत दर्ज कर सकते हैं या विज्ञापन बुक कर सकते हैं।"
}

NEW_SERVICE_OPTIONS = {
    "en": ["File a Grievance", "Book an Advertisement"],
    "hi": ["शिकायत दर्ज करें", "विज्ञापन बुक करें"]
}

NO_SAVED_DRAFTS_CONTINUE_MSG = {
    "en": "I couldn't find any saved drafts. Would you like to start a new application?",
    "hi": "Aapka koi saved draft nahi mila. Kya aap naya application start karna chahte hain?"
}

NO_SAVED_DRAFTS_RESUME_MSG = "I couldn't find any saved drafts for your account."

GOODBYE_MSG = {
    "en": "Goodbye! Have a great day!",
    "hi": "अलविदा! आपका दिन शुभ हो!"
}

ALL_DRAFTS_DELETED_MSG = {
    "en": "Your saved drafts have been deleted successfully.",
    "hi": "Aapke sabhi saved drafts safaltapoorvak delete kar diye gaye hain."
}

AUTH_REQUIRED_WORKFLOW_MSG = {
    "en": "To file a complaint or create an advertisement booking, please log in first.",
    "hi": "शिकायत दर्ज करने या विज्ञापन बुकिंग के लिए, कृपया पहले लॉगिन करें। बाईं ओर के साइडबार में नीचे जाएं और **Login** विकल्प पर क्लिक करें, मोबाइल नंबर भरें और OTP दर्ज करें।"
}

DRAFT_SAVED_MSG = "Your draft application has been saved successfully. You can resume it anytime by saying 'Continue my application'!"

DRAFT_DISCARDED_NEW_MSG = {
    "en": "Your previous draft has been discarded. Starting a new application.\n\n",
    "hi": "आपका पिछला ड्राफ्ट हटा दिया गया है। नया आवेदन शुरू कर रहे हैं।\n\n",
}
INVALID_MENU_OPTION_MSG = {
    "en": "⚠️ Invalid option. Please choose a number between 1 and {max_opt}, or select a button below.\n\n",
    "hi": "⚠️ अमान्य विकल्प। कृपया 1 से {max_opt} के बीच चुनें, या नीचे दिए गए बटन का चयन करें।\n\n",
}

MULTI_QTY_SERVICE_MSG = {
    "en": "You can only submit one request at a time. Please complete or cancel a current draft first, then you can file the next one.\n\n",
    "hi": "आप एक समय में केवल एक ही अनुरोध दर्ज कर सकते हैं। कृपया पहले वर्तमान ड्राफ्ट को पूरा करें या रद्द करें, फिर अगला अनुरोध दर्ज करें।\n\n",
}

DRAFT_REVIEW_CHOICE_MSG = {
    "en": (
        "{summary}\nYou have an existing draft for {service_display}. "
        "Would you like to continue it, start a new application, or cancel the draft?"
    ),
    "hi": (
        "{summary}\nआपके पास {service_display} के लिए पहले से एक ड्राफ्ट मौजूद है। "
        "क्या आप इसे जारी रखना चाहते हैं, नया आवेदन शुरू करना चाहते हैं, "
        "या ड्राफ्ट रद्द करना चाहते हैं?"
    ),
}

# Numbered labels let the existing choice handler resolve both English and Hindi buttons.
DRAFT_REVIEW_CHOICE_OPTIONS = {
    "en": [
        "1. Continue Application",
        "2. Start New Application",
        "3. Cancel Draft",
    ],
    "hi": [
        "1. आवेदन जारी रखें",
        "2. नया आवेदन शुरू करें",
        "3. ड्राफ्ट रद्द करें",
    ],
}

DRAFT_REVIEW_DECLINED_MSG = {
    "en": "Okay. Your saved draft is unchanged. How else can I help?",
    "hi": "ठीक है। आपका सहेजा हुआ ड्राफ्ट सुरक्षित है। मैं आपकी और कैसे सहायता कर सकता हूँ?",
}