import os
import re
import time
import json
import logging
import threading
from sentence_transformers import SentenceTransformer
from dotenv import load_dotenv
from prompts.system_prompt import (
    HARD_BLOCK_TOPICS,
    build_rag_system_prompt,
    build_rag_stream_system_prompt,
    build_query_rewriter_prompt,
)

from services.llm_client import get_llm_client
from services.ingestion_service import Knowledge, MODEL

from services.voice_service import (
    translate_text,
    text_to_speech,
    is_stop_requested,
)

load_dotenv()

logger = logging.getLogger(__name__)

GROQ_MODEL = os.environ.get("GROQ_MODEL", "openai/gpt-oss-20b")

# Global resources for vector search and embeddings
model = None
load_lock = threading.Lock()
resources_ready_event = threading.Event()

# A smaller squared distance means a closer match.
FAISS_THRESHOLD= 1.08
EMBEDDING_MODEL = MODEL
knowledge = Knowledge()


def search_knowledge(query, limit, *, original_query=None):
    # Use one cache version for the whole search.
    snapshot = knowledge.current
    logger.info("[RAG] Query: %s", " ".join((original_query or query).split())[:500])
    if snapshot is None or not snapshot.count:
        logger.info("[RAG] Retrieval skipped | %s", knowledge.retrieval_status())
        return []
    # encode() turns the question into a vector, a list of numbers FAISS can compare.
    vector = model.encode([query], show_progress_bar=False)
    matches = snapshot.search(vector, FAISS_THRESHOLD, limit)
    logger.info("[RAG] Retrieved from %s | FAISS matches=%d",
                os.path.relpath(snapshot.folder / "knowledge.faiss"), len(matches))
    return matches


def format_match(row):
    prefix = f"[{row['module']}] " if row["module"] else ""
    return prefix + (f"Q: {row['question']}\nA: {row['answer']}" if row["question"] else row["answer"])


def load_resources():
    """Loads the embedding model and opens the disk snapshot."""
    global model

    with load_lock:
        if resources_ready_event.is_set() and model is not None:
            return

        try:
            # 1. Initialize SentenceTransformer model
            if model is None:
                logger.info(f"Loading SentenceTransformer model ({EMBEDDING_MODEL})...")
                model = SentenceTransformer(EMBEDDING_MODEL)
                logger.info("SentenceTransformer model loaded successfully.")

            knowledge.startup(model)
            # Chat can still answer without saved documents.
            resources_ready_event.set()
            logger.info("[RAG] Embedding model ready. %s", knowledge.retrieval_status())

        except Exception as e:
            logger.error(f"Error loading RAG resources: {e}")
            raise


def is_hard_blocked(query: str) -> bool:
    q = query.lower()
    for topic in HARD_BLOCK_TOPICS:
        t = topic.lower()
        if t and t[0].isalnum() and t[-1].isalnum():
            matched = bool(re.search(rf"\b{re.escape(t)}\b", q))
        else:
            matched = t in q
        if matched:
            logger.info(f"[DOMAIN CHECK] Query '{query}' matched hard-blocked topic.")
            return True
    return False

def is_in_domain(query: str) -> tuple:
    if is_hard_blocked(query):
        return False, "out_of_domain"
    return True, "ok"


# ============== RAG & RESPONSE GENERATION ==============

def contains_urdu_script(text: str) -> bool:
    return bool(re.compile(r'[؀-ۿ]').search(text))


def contextualize_query_for_search(query: str, history: list) -> str:
    """
    Resolves pronouns and references (e.g. 'it', 'fees', 'iska process kya hai') 
    using conversation history into a standalone search query for vector search.
    """
    if not history or not query or len(query.strip()) < 2:
        return query

    q_lower = query.lower().strip()
    pronoun_indicators = [
        "it", "this", "that", "its", "these", "those", "they", "them",
        "iska", "iski", "iske", "isme", "usme", "uska", "uski", "unka",
        "ye", "yeh", "woh", "aise", "fees", "fee", "cost", "charge",
        "charges", "document", "documents", "process", "time", "duration",
        "renewal", "apply", "eligibility", "step", "steps", "kaise",
        "kitna", "kitne", "kya chahiye", "kya lagega", "aur", "and", "tell me more"
    ]
    words = q_lower.split()
    is_context_dependent = (
        len(words) <= 7 or
        any(re.search(rf'\b{re.escape(w)}\b', q_lower) for w in pronoun_indicators)
    )
    if not is_context_dependent:
        return query

    try:
        client = get_llm_client()
        if not client.is_configured():
            return query

        recent_history = history[-8:] if len(history) >= 8 else history
        hist_lines = []
        for turn in recent_history:
            if isinstance(turn, dict):
                role = "User" if turn.get("role") == "user" else "Assistant"
                content = str(turn.get("content", ""))[:200]
                hist_lines.append(f"{role}: {content}")
            elif isinstance(turn, (list, tuple)) and len(turn) == 2:
                hist_lines.append(f"User: {str(turn[0])[:200]}")
                hist_lines.append(f"Assistant: {str(turn[1])[:200]}")

        if not hist_lines:
            return query

        history_text = "\n".join(hist_lines)
        prompt = build_query_rewriter_prompt(query=query, history_text=history_text)

        resp = client.chat.completions.create(
            model=GROQ_MODEL,
            messages=[{"role": "user", "content": prompt}],
            max_tokens=300,
            temperature=0.0
        )
        rewritten = resp.choices[0].message.content.strip().strip('"\'').strip()
        # Take the first line if the model generated any extra line breaks
        if "\n" in rewritten:
            rewritten = rewritten.split("\n")[0].strip().strip('"\'')
        if rewritten and len(rewritten) >= 3 and len(rewritten) < 150:
            logger.info(f"[RAG Rewrite] Contextualized query: '{query}' -> '{rewritten}'")
            return rewritten
    except Exception as e:
        logger.debug(f"[RAG Rewrite] Query contextualization exception (safely falling back): {e}")

    return query


def get_rag_response(query: str, history: list, lang: str, search_lang: str = None, session_id: str = "default") -> str:
    """
    LLM-first architecture: LLM understands human language, vector search provides optional context.
    The LLM can answer from general knowledge when no relevant context is found.
    """

    if search_lang is None:
        search_lang = lang

    # Fetch persistent profile values from helper
    try:
        from services.user_service import extract_phone_from_session, get_user_profile_info
        phone_anchor = extract_phone_from_session(session_id)
        user_info = get_user_profile_info(phone_anchor) if phone_anchor != "default" else get_user_profile_info(session_id)
    except Exception:
        phone_anchor = "default"
        user_info = None

    history_key = phone_anchor if (phone_anchor and phone_anchor != "default") else session_id

    long_term_bookings_str = ""
    long_term_chat_str = ""
    qdrant_summary_str = ""
    if history_key and history_key != "default":
        try:
            from storage.redis_manager import get_chat_history
            redis_chat = get_chat_history(history_key)
            if redis_chat:
                long_term_chat_str = "\n\nUSER'S PAST CHAT HISTORY (LONG-TERM REDIS MEMORY):\n"
                for msg in redis_chat[-20:]:
                    role_label = "User" if msg.get("role") == "user" else "Assistant"
                    long_term_chat_str += f"{role_label}: {msg.get('content')}\n"
                    
            from storage.qdrant_manager import MemoryManager
            if model:
                query_emb = model.encode([query])[0].tolist()
                past_summaries = MemoryManager.search_long_term_memory(history_key, query_emb, limit=3)
                if past_summaries:
                    qdrant_summary_str = "\n\nUSER'S PAST CHAT HISTORY (SUMMARIES FROM QDRANT):\n"
                    for s in past_summaries:
                        qdrant_summary_str += f"- [{s.get('date_str')}] {s.get('content')}\n"
        except Exception as e:
            logger.error(f"Error loading chat history or summaries for RAG context: {e}")
    
    profile_details_str = "CITIZEN STATUS: Guest / Not Logged In."
    profile_name = None
    if user_info and phone_anchor != "default":
        profile_name = user_info.get("name") or user_info.get("userName") or "Citizen"
        profile_details_str = f"""ACTIVE CITIZEN PROFILE:
- Name: {profile_name}
- Mobile Number: {user_info.get("mobileNumber") or user_info.get("userName") or "N/A"}
- Email ID: {user_info.get("emailId") or "N/A"}
- Roles: {', '.join([r.get('name') for r in user_info.get('roles', [])]) if user_info.get('roles') else 'Citizen'}
- Tenant ID: {user_info.get("tenantId") or "pg"}"""

    if long_term_bookings_str:
        profile_details_str += long_term_bookings_str
    if qdrant_summary_str:
        profile_details_str += qdrant_summary_str
    if long_term_chat_str:
        profile_details_str += long_term_chat_str

    # Step 1: Try vector search for supporting context
    context = ""
    if is_stop_requested(session_id):
        logger.info(f"[RAG] Stop requested for session={session_id} before FAISS/contextualization")
        return ""

    try:
        # Contextualize follow-up queries using history
        contextual_query = contextualize_query_for_search(query, history)
        query_for_search = contextual_query
        if search_lang != 'en':
            translated = translate_text(contextual_query, search_lang, "en")
            if translated and len(translated.strip()) > 2:
                query_for_search = translated
                logger.info(f"[RAG] Translated query for vector search: '{query_for_search}'")

        # Synonym expansion: append canonical service terms to boost vector recall for colloquial queries
        # Reason: Bridges citizen colloquial terms (e.g., 'ghar patti', 'ishtehaar') to English FAQ embeddings
        try:
            from services.normalizer import resolve_service_by_synonyms
            syn_info = resolve_service_by_synonyms(query)
            if syn_info and syn_info.get("canonical_name"):
                c_name = syn_info["canonical_name"]
                if c_name.lower() not in query_for_search.lower():
                    query_for_search = f"{query_for_search} {c_name}"
                    logger.info(f"[RAG] Synonym-expanded query: '{query_for_search}' [Reason: Boost recall for '{syn_info.get('matched_expression')}']")
        except Exception as e:
            logger.debug(f"[RAG] Synonym expansion skipped: {e}")

        relevant_chunks = [format_match(row) for row in search_knowledge(query_for_search, 3, original_query=query)]
        if relevant_chunks:
            context = "\n\n".join(relevant_chunks[:3])
        else:
            logger.info("[RAG] No vector search context found - LLM will answer from general knowledge")

    except Exception as e:
        logger.error(f"[RAG] Vector search error (non-fatal): {e}")
        context = ""

    # Step 2: Build language instruction
    if lang == 'hi':
        lang_rule = "CRITICAL LANGUAGE INSTRUCTION: The user is asking in Hindi. You MUST respond in pure Hindi language using Devanagari script ONLY (हिंदी लिपि). Do NOT use Roman script, English sentences, or Romanized Hinglish under any circumstances. Exception: keep UPYOG, NUDM, NOC, GIS, ULB, MoU as-is."
    else:
        lang_rule = "CRITICAL LANGUAGE INSTRUCTION: The user is asking in English. You MUST respond in pure standard English script and language ONLY. Do NOT use Romanized Hinglish, Hindi words, or Devanagari script under any circumstances."

    # Step 3: Build context section
    context_section = f"""KNOWLEDGE BASE CONTEXT (use as primary reference):
{context}

{profile_details_str}""" if context else f"""NO SPECIFIC KNOWLEDGE BASE CONTEXT FOUND.
Answer using your general knowledge about UPYOG, NUDM, and Urban Local Body (ULB) government services in India.
Keep the answer accurate, professional, and helpful.

{profile_details_str}"""

    # Step 4: Build history
    history_messages = []
    for turn in (history or []):
        if isinstance(turn, dict) and "role" in turn and "content" in turn:
            history_messages.append({"role": turn["role"], "content": turn["content"]})
        elif isinstance(turn, (list, tuple)) and len(turn) == 2:
            history_messages.append({"role": "user", "content": turn[0]})
            history_messages.append({"role": "assistant", "content": turn[1]})

    # Step 5: System prompt from prompts/system_prompt.py
    system = build_rag_system_prompt(lang=lang, lang_rule=lang_rule, context_section=context_section)

    # Step 6: Call Groq
    messages = [{"role": "system", "content": system}]
    messages.extend(history_messages)
    messages.append({"role": "user", "content": query})

    if is_stop_requested(session_id):
        logger.info(f"[RAG] Stop requested for session={session_id} before LLM call")
        return ""

    logger.info(f"[RAG] Calling LLM with {len(messages)} messages (history turns: {len(history_messages)})")
    start_time = time.time()

    try:
        client = get_llm_client()
        if not client.is_configured():
            return "I'm sorry, AI services are currently unconfigured."

        response = client.chat.completions.create(
            model=GROQ_MODEL,
            messages=messages,
            max_tokens=650,
            temperature=0.1
        )
        ans = response.choices[0].message.content.strip()
        if context:
            logger.info("[RAG] Context passed to LLM successfully")
        elapsed = time.time() - start_time
        logger.info(f"[RAG] Received answer in {elapsed:.2f}s (len: {len(ans)} chars)")

        if is_stop_requested(session_id):
            logger.info(f"[RAG] Stop requested for session={session_id} after LLM call")
            return ""

        if lang == 'en' and any('ऀ' <= c <= 'ॿ' for c in ans):
            logger.info("[GROQ RAG] Output contained Devanagari for English query — translating to English")
            translated = translate_text(ans, "hi", "en")
            if translated and len(translated.strip()) > 0:
                ans = translated
        elif lang == 'hi' and not any('ऀ' <= c <= 'ॿ' for c in ans):
            logger.info("[GROQ RAG] Output contained Non-Devanagari for Hindi query — translating to Hindi")
            translated = translate_text(ans, "en", "hi")
            if translated and len(translated.strip()) > 0:
                ans = translated
        return ans

    except Exception as e:
        err_str = str(e).lower()
        logger.error(f"[GROQ RAG] Groq error: {e}", exc_info=True)
        if any(w in err_str for w in ["rate_limit", "429", "token", "tpm", "quota", "too many requests"]):
            return (
                "एआई सहायक की टोकन सीमा कुछ समय के लिए पूरी हो गई है। कृपया थोड़ी देर प्रतीक्षा करें और संक्षिप्त प्रश्न पूछें।"
                if lang == 'hi' else
                "The AI assistant has temporarily reached its message token limit. Please wait a moment and try again with a shorter question."
            )
        elif any(w in err_str for w in ["context_length", "maximum context"]):
            return (
                "यह बातचीत अधिकतम सीमा से अधिक लंबी हो गई है। कृपया एक नया प्रश्न पूछें।"
                if lang == 'hi' else
                "This conversation has exceeded the maximum length. Please ask a concise question or start a fresh query."
            )
        return (
            "क्षमा करें, सर्वर से संपर्क नहीं हो पा रहा है। कृपया थोड़ी देर बाद पुनः प्रयास करें।"
            if lang == 'hi' else
            "I'm sorry, I am currently unable to process your request. Please try again in a few moments."
        )


def retrieve_document(query: str, user_lang: str, history: list, session_id: str = "default") -> str:
    """Retrieves relevant documents using an LLM-first approach with FAISS as optional context."""
    if is_stop_requested(session_id):
        logger.info(f"[RAG] Stop requested for session={session_id} in retrieve_document")
        return ""
    return get_rag_response(query, history, user_lang, search_lang=user_lang, session_id=session_id)


def retrieve_document_stream(query: str, user_lang: str, history: list, phone_anchor: str = "default", session_id: str = None):
    """Streaming version of document retrieval that yields text chunks for SSE rendering."""
    sid = session_id or phone_anchor or "default"
    logger.info(f"[STREAMING] Starting SSE stream for session='{sid}', query='{query}', lang='{user_lang}'")

    try:
        contextual_query = contextualize_query_for_search(query, history)
        query_for_search = translate_text(contextual_query, user_lang, "en") if user_lang in ["hi", "mr", "bn", "gu", "ta", "te", "kn", "ml"] else contextual_query
        if not query_for_search or len(query_for_search.strip()) < 3:
            query_for_search = contextual_query

        matches = search_knowledge(query_for_search, 5, original_query=query)

        client = get_llm_client()
        if not client.is_configured():
            logger.warning("[STREAMING] LLM client not configured — sending fallback response")
            response_text = matches[0]['answer'] if matches else "I'm sorry, I'm having trouble thinking right now."
            yield f"data: {json.dumps({'type': 'text', 'text': response_text})}\n\n"
            return

        if user_lang == "hi":
            lang_instruction = (
                "CRITICAL: YOUR OUTPUT MUST BE IN HINDI DEVANAGARI SCRIPT ONLY.\n"
                "DO NOT USE ENGLISH ALPHABETS TO WRITE HINDI WORDS (No Hinglish).\n"
                "Example: Use 'नमस्ते' NOT 'Namaste'. Use 'उपयोग' NOT 'Upyog'.\n"
            )
        else:
            lang_instruction = "You MUST respond in clear, simple English only."

        context_str = "\n\n".join(format_match(row) for row in matches)

        qdrant_summary_str = ""
        if phone_anchor != "default":
            try:
                from storage.qdrant_manager import MemoryManager
                if model:
                    query_emb = model.encode([query_for_search])[0].tolist()
                    past_summaries = MemoryManager.search_long_term_memory(phone_anchor, query_emb, limit=3)
                    if past_summaries:
                        qdrant_summary_str = "\nPAST CHAT SUMMARIES FROM QDRANT:\n" + "\n".join([f"- [{s.get('date_str')}] {s.get('content')}" for s in past_summaries])
            except Exception as e:
                logger.error(f"Error fetching Qdrant summaries in stream: {e}")

        system_instr = build_rag_stream_system_prompt(
            user_lang=user_lang,
            lang_instruction=lang_instruction,
            context_str=context_str,
            qdrant_summary_str=qdrant_summary_str
        )

        messages = [
            {"role": "system", "content": system_instr},
            *history[-15:],
            {"role": "user", "content": query}
        ]

        try:
            response = client.chat.completions.create(
                model=GROQ_MODEL,
                messages=messages,
                temperature=0.1,
                max_tokens=500,
                stream=True
            )

            full_response = ""
            for chunk in response:
                if is_stop_requested(sid):
                    logger.info(f"[STREAMING] Stream interrupted by per-session stop signal for session={sid}")
                    break

                if chunk.choices and chunk.choices[0].delta.content:
                    content = chunk.choices[0].delta.content
                    if context_str and not full_response:
                        logger.info("[RAG] Context passed to LLM successfully")
                    full_response += content
                    yield f"data: {json.dumps({'type': 'text', 'text': content})}\n\n"

            # Generate TTS after full response
            if not is_stop_requested(sid) and full_response:
                audio_output = text_to_speech(full_response, user_lang)
                if audio_output:
                    yield f"data: {json.dumps({'type': 'audio', 'audio': audio_output})}\n\n"

        except Exception as e:
            err_str = str(e).lower()
            logger.error(f"Streaming error: {e}", exc_info=True)
            if any(w in err_str for w in ["rate_limit", "429", "token", "tpm", "quota"]):
                friendly_err = (
                    "एआई सेवा की टोकन सीमा पूरी हो गई है। कृपया थोड़ी देर प्रतीक्षा करके संक्षिप्त प्रश्न पूछें।"
                    if user_lang == "hi" else
                    "The AI token limit has been reached. Please wait a moment and try again with a shorter message."
                )
            else:
                friendly_err = (
                    "सर्वर समस्या के कारण प्रतिक्रिया पूरी नहीं हो सकी। कृपया पुनः प्रयास करें।"
                    if user_lang == "hi" else
                    "Unable to complete the response due to a temporary server issue. Please try again."
                )
            yield f"data: {json.dumps({'type': 'text', 'text': friendly_err})}\n\n"

    except Exception as e:
        logger.error(f"Error in retrieve_document_stream: {e}", exc_info=True)
        fallback = (
            "क्षमा करें, इस समय संपर्क स्थापित नहीं हो सका। कृपया पुनः प्रयास करें।"
            if user_lang == "hi" else
            "Sorry, unable to establish connection at this time. Please try again."
        )
        yield f"data: {json.dumps({'type': 'text', 'text': fallback})}\n\n"
