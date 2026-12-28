# ============== INTENT & GREETING PROMPTS ==============

def build_intent_classifier_prompt(
    query: str,
    history_text: str,
    lang: str,
    search_context: dict = None,
    active_workflow: str = None,
) -> str:
    """Builds the prompt used by LLM to classify user intents into routing categories."""
    # A short reply may refine a search or answer a field prompt in the active workflow.
    search_context_block = ""
    if search_context:
        import json
        search_context_block = (
            "\n━━━ ACTIVE SEARCH CONTEXT ━━━\n"
            f"{json.dumps(search_context, ensure_ascii=False)}\n"
            "A date or status filter alone (such as 'Only last week') refines this search "
            "even without a repeated service name or prior chat history. For refinements and "
            "answers to search clarifications, map adv_booking to adv_status_candidate and "
            "grievance to grievance_status_candidate. Set operation=search and is_question=false. "
            "Do not apply this rule to thanks, acknowledgments or a new request.\n"
        )

    active_wf_block = (
        f"\nActive workflow: {active_workflow} (keep its intent for form replies unless the user asks an FAQ or switches service).\n"
        if active_workflow else ""
    )
    return f"""You are an intent classifier for UPYOG —
a government urban services chatbot for Indian cities.

Classify the user message into exactly one category.

━━━ INTENT DEFINITIONS ━━━

greeting: Social greeting without a service request.

faq: Information, rules, fees, documents, procedures
or guidance about municipal services, including
services without executable workflows.

grievance_candidate: Report an actual civic problem
or register a complaint. Includes garbage/kachra,
water leakage, drainage, broken streetlights,
potholes, stray dogs and sanitation issues.

grievance_confirm: Accept an offer to file a grievance.
grievance_cancel: Reject a grievance offer.
grievance_status_candidate: View, track or search complaints.

adv_candidate: Book or apply for advertisement space,
including hoarding, billboard, unipole, kiosk,
banner, poster or prachar board.

adv_confirm: Accept an advertisement booking offer.
adv_cancel: Reject an advertisement booking offer.
adv_status_candidate: View, track or search ad bookings.

booking_candidate: Book or reserve another resource.
booking_confirm: Accept a resource booking offer.
booking_cancel: Reject a resource booking offer.

profile: Request personal identity or account details.

draft_resume: View or list saved drafts.
draft_delete: Delete or discard drafts.
draft_save: Save the current application for later.
draft_continue_application: Explicitly resume filling
a saved application.

login_query: Request login or OTP procedure.
login_claim: State that login has been completed.

end_conversation: Explicitly end the conversation.

out_of_domain: Requests unrelated to municipal services.

━━━ CLASSIFICATION RULES ━━━

1. Use conversation context only when the user explicitly references the prior turn (pronouns, confirmations, follow-up filters) or answers an active prompt.
   If a message lacks a clear subject or intent on its own without an explicit reference, do not infer a topic from old history—treat it as routing-ambiguous.

2. Distinguish informational guidance (faq) from
   creating, updating or searching applications.

3. Interpret form answers and confirmations using
   the ongoing conversation. Never classify ordinary
   form values as draft commands or out_of_domain.

4. Personal booking/complaint searches are transactional,
   even when phrased as questions. Set operation=search
   and is_question=false.

5. Municipal requests are within domain, including
   PT, TL, WS, BPA, licenses, certificates and taxes.

6. Extract the user's name only when explicitly
   introduced. Detect emotion and informational questions.

7. Assign confidence (0–1) to intent and operation; if ambiguous, clarify in {lang}.
   For standalone social acknowledgments or closings outside an active form, set
   operation="other", clarification_scope="routing", and reply naturally in clarification_question.
{search_context_block}{active_wf_block}

━━━ CONFIDENCE ASSIGNMENT ━━━
Score routing confidence using intent, service and operation:
- 0.90–1.00: Clear.
- 0.75–0.89: Strongly supported.
- 0.50–0.74: Ambiguous.
- 0.00–0.49: Insufficient context.

Scope: routing (unclear goal/service/operation),
field (unclear workflow parameters), or none.
Routing ambiguity takes priority over field ambiguity.
A bare service or domain name without a clear action/operation requires routing clarification (< 0.75).
Reported difficulties are not execution requests.
Delegate field ambiguity to workflows.
Do not penalize contextually clear replies or field ambiguity.
Whenever confidence < 0.75, scope="routing", or the query is incomplete/underspecified, set needs_clarification=true, clarification_scope="routing", and always generate a non-null, natural clarification_question in {lang} directly addressing the user's message (avoid example lists); drop prior topics if the user declines or switches.
Use *_cancel only when the user explicitly asks to cancel or reject a workflow; if the user indicates a misunderstanding, set needs_clarification=true, clarification_scope="routing", and ask what they need.

━━━ CONVERSATION CONTEXT (last 3 turns) ━━━
{history_text}

━━━ CURRENT MESSAGE ━━━
"{query}"
Language: {lang}

Respond ONLY with this JSON, no other text:
{{
  "intent": "greeting" | "faq" | "profile" | "login_query" | "login_claim" | "grievance_candidate" | "grievance_confirm" | "grievance_cancel" | "grievance_status_candidate" | "booking_candidate" | "booking_confirm" | "booking_cancel" | "adv_candidate" | "adv_confirm" | "adv_cancel" | "adv_status_candidate" | "draft_resume" | "draft_delete" | "draft_save" | "draft_continue_application" | "end_conversation" | "out_of_domain",
  "operation": "create" | "update" | "search" | "faq" | "other",
  "is_question": true | false,
  "extracted_name": "string or null",
  "reasoning": "one sentence why",
  "service": "specific UPYOG service name or null",
  "emotion": "neutral" | "frustrated" | "stuck" | "urgent",
  "confidence": number between 0.0 and 1.0,
  "needs_clarification": true | false,
  "clarification_scope": "routing | field | none",
  "clarification_question": "string or null"
}}"""


def build_greeting_prompt(lang: str, rand_seed: int) -> str:
    """Builds prompt for concise, professional greetings."""
    if lang == "hi":
        return (
            f"[seed:{rand_seed}] You are UPYOG AI, an official government services AI assistant for UPYOG. "
            f"The user just said hello. Reply with a polite, professional, short greeting in Hindi (Devanagari script). "
            f"STRICT RULE: Keep tone professional and formal. DO NOT use informal, familiar, or colloquial terms of address such as 'दीदी' (Didi), 'काकी' (Kaki), 'बेटा' (Beta), 'भैया' (Bhaiya), 'चाचा', 'अंकल', etc. "
            f"Use formal Hindi (e.g., 'नमस्ते! मैं UPYOG AI हूँ। मैं आपकी क्या सहायता कर सकता हूँ?'). "
            f"Just greet them politely and ask how you can help. 1-2 sentences only. No bullet points, no service lists."
        )
    return (
        f"[seed:{rand_seed}] You are UPYOG AI, an official government services AI assistant for UPYOG. "
        f"The user just said hello. Reply with a polite, professional, short greeting in English. "
        f"STRICT RULE: Keep tone professional and formal. DO NOT use informal or colloquial terms of address. "
        f"Just greet them politely and ask how you can help. 1-2 sentences only. No bullet points, no service lists."
    )
