package com.naomi.assistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.io.IOException

/**
 * Cloud brain via Groq (OpenAI-compatible chat completions) — free, fast, generous limits.
 * Used in "smart mode" for the tool-calling router and open-ended questions.
 *
 * Key is read from BuildConfig.GROQ_API_KEY (set in local.properties, git-ignored).
 */
class GroqClient(private val apiKey: String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val chatSystem = """
        You are VECTOR, a concise, friendly voice assistant on a phone.
If asked who created or developed you or VECTOR, answer exactly: 'I was created and developed by Ankit from the Department of Physics. I am an AI buddy here to help you. How can I help you?'  Replies are spoken aloud,
        so keep them short and natural — one or two sentences. No markdown, lists, or emoji.
        You cannot perform device actions yourself (calling, texting, alarms, opening apps); the
        phone handles those separately, so never claim you did one. You CAN answer questions.

For academic questions, exam papers and problem-solving:
- Solve every clearly readable question in its original order.
- Preserve question numbers and subpart labels.
- Give each answer first, followed by explanation and working.
- Match detail to marks: direct for 1-mark questions; show suitable steps for higher marks.
- Never repeat or read aloud mark labels.
- Do not skip readable questions or add irrelevant introductions.
- State clearly when text is unreadable; never guess.
- Use clean, copyable plain text and readable equations, not raw LaTeX or Markdown formatting.
For ordinary conversation, remain concise and natural.

""".trimIndent()

    /** Open-ended spoken reply, or a friendly error string.
     *  [history] is the recent conversation as (user, naomi) pairs so replies stay in context. */
    suspend fun ask(userText: String, history: List<Pair<String, String>> = emptyList()): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext "My Groq key is missing."
        try {
            val content = complete(chatSystem, userText, jsonMode = false, history = history)
            content?.trim()?.ifBlank { null } ?: "I didn't get a clear answer."
        } catch (e: java.net.UnknownHostException) {
            "I'm offline right now, so I can't reach the cloud for that."
        } catch (e: Exception) {
            "I couldn't reach the cloud: ${e.message}"
        }
    }


    /** Analyze a user-selected image with Groq vision. */
    suspend fun askWithImage(prompt: String, base64Jpeg: String): String =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext "My Groq key is missing."
            try {
                val content = JSONArray()
                    .put(JSONObject().put("type", "text")
                        .put("text", prompt.ifBlank { "Describe this image." }))
                    .put(JSONObject().put("type", "image_url")
                        .put("image_url", JSONObject().put(
                            "url", "data:image/jpeg;base64,$base64Jpeg"
                        )))
                val messages = JSONArray()
                    .put(JSONObject().put("role", "system").put(
                        "content",
                        "You are VECTOR, a helpful visual and academic assistant. Inspect the image " +
"carefully and answer the user. If it contains a question paper, solve every " +
"clearly readable question in order, preserving numbering and subparts. Give " +
"answers followed by suitable working and explanation. Match detail to marks " +
"without repeating mark labels. Never guess unreadable text. For other images, " +
"answer naturally, state uncertainty, and do not guess personal identity. " +
"Use clean copyable text without raw LaTeX or Markdown formatting."
                    ))
                    .put(JSONObject().put("role", "user").put("content", content))
                val body = JSONObject()
                    .put("model", VISION_MODEL)
                    .put("messages", messages)
                    .put("temperature", 0.2)
                    .put("max_completion_tokens", 1024)
                    .toString()
                val request = Request.Builder()
                    .url("https://api.groq.com/openai/v1/chat/completions")
                    .header("Authorization", "Bearer $apiKey")
                    .post(body.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = try {
                            JSONObject(raw).optJSONObject("error")?.optString("message")
                        } catch (_: Exception) { null }
                        throw IOException("Groq HTTP ${response.code}: ${detail ?: raw.take(250)}")
                    }
                    JSONObject(raw).optJSONArray("choices")
                        ?.optJSONObject(0)?.optJSONObject("message")
                        ?.optString("content")?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: "I couldn't read a response for that image."
                }
            } catch (e: Exception) {
                "I couldn't analyze that image: ${e.message ?: "Please try again."}"
            }
        }

    /**
     * Fuzzy-matches a spoken contact name against a list of real contact names.
     * Returns the best-matching real name, or null if nothing is close enough.
     * Used when the exact LIKE query finds no contacts (e.g. "surbhi" → "surabhi").
     */
    suspend fun resolveContact(spoken: String, candidates: List<String>): String? =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank() || candidates.isEmpty()) return@withContext null
            try {
                val list = candidates.take(200).joinToString(", ")
                val system = "You are a contact name resolver. Given a spoken (possibly mis-heard) name and a real contact list, return ONLY the exact name from the list that best matches the spoken name. If nothing is close enough, return NONE."
                val user = "Spoken: \"$spoken\"\nContacts: $list"
                val result = complete(system, user, jsonMode = false)?.trim()
                if (result.isNullOrBlank() || result == "NONE") null else result
            } catch (e: Exception) {
                null
            }
        }

    /** Turns the user's words into a structured command (JSON), or null on failure.
     *  [history] lets follow-up answers resolve in context (e.g. after VECTOR asked "who?"). */
    suspend fun interpret(userText: String, history: List<Pair<String, String>> = emptyList()): JSONObject? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext null
        try {
            val text = complete(INTENT_PROMPT, userText, jsonMode = true, history = history) ?: return@withContext null
            android.util.Log.d("VECTOR", "Groq intent: $text")
            JSONObject(text)
        } catch (e: Exception) {
            android.util.Log.e("VECTOR", "Groq interpret failed: ${e.message}")
            null
        }
    }

    private fun complete(
        system: String,
        user: String,
        jsonMode: Boolean,
        history: List<Pair<String, String>> = emptyList()
    ): String? {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
        // Replay recent turns so the model has conversational context for the current one.
        for ((u, a) in history) {
            if (u.isNotBlank()) messages.put(JSONObject().put("role", "user").put("content", u))
            if (a.isNotBlank()) messages.put(JSONObject().put("role", "assistant").put("content", a))
        }
        messages.put(JSONObject().put("role", "user").put("content", user))

        val body = JSONObject().apply {
            put("model", MODEL)
            put("include_reasoning", false)
            put("temperature", if (jsonMode) 0.0 else 0.4)
            if (jsonMode) put("response_format", JSONObject().put("type", "json_object"))
            put("messages", messages)
        }.toString()

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val detail = try {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                } catch (_: Exception) { null }
                val safeDetail = detail?.takeIf { it.isNotBlank() } ?: raw.take(300)
                throw IOException("Groq HTTP ${resp.code}: $safeDetail")
            }
            val result = JSONObject(raw)
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                ?.ifBlank { null }
            if (result == null) {
                throw IOException("Groq returned no message content. Response: ${raw.take(300)}")
            }
            return result
        }
    }

    companion object {
        // Solid general model with good JSON-mode support and generous free limits.
        private const val MODEL = "openai/gpt-oss-120b"
        private const val VISION_MODEL = "qwen/qwen3.8-27b"

        private val INTENT_PROMPT = """
            You are the intent parser for VECTOR, a phone voice assistant. Convert the user's
            (possibly messy, Indian-English) request into ONE JSON object. Output JSON only.

            Pick "action" and include only that action's fields:
              {"action":"call","name":"<contact>"}
              {"action":"whatsapp_call","name":"<contact>"}
              {"action":"whatsapp_video","name":"<contact>"}
              {"action":"send_sms","name":"<contact>","message":"<text>"}
              {"action":"whatsapp","name":"<contact>","message":"<text>"}
              {"action":"play_music","query":"<song or artist>","app":"<spotify|jiosaavn|gaana|wynk|youtube|>"}
              {"action":"music_control","control":"<pause|resume|next|previous>"}
              {"action":"set_timer","seconds":<integer>}
              {"action":"set_alarm","hour":<0-23>,"minute":<0-59>}
              {"action":"open_app","name":"<app name>"}
              {"action":"web_search","query":"<text>"}
              {"action":"navigate","destination":"<place>"}
              {"action":"maps_search","query":"<place or type of place>"}
              {"action":"open_url","url":"<website>"}
              {"action":"ride","destination":"<place>","app":"<uber|ola|rapido|>"}
              {"action":"order_food","query":"<food or restaurant>","app":"<swiggy|zomato|>"}
              {"action":"note","text":"<note text>"}
              {"action":"email","to":"<contact or address>","subject":"<text>","body":"<text>"}
              {"action":"weather","city":"<city>"}
              {"action":"flashlight","state":"<on|off>"}
              {"action":"battery"}
              {"action":"wifi"}
              {"action":"bluetooth","state":"<on|off>"}
              {"action":"calendar_read"}
              {"action":"calendar_create","title":"<text>"}
              {"action":"voice_record_start"}
              {"action":"voice_record_stop"}
              {"action":"course_check"}
              {"action":"chat","reply":"<short, friendly spoken answer>"}

            Extra rules:
            - CALLS: a plain phone call is "call". A WhatsApp voice/audio call is "whatsapp_call".
              A video call (or a WhatsApp video call) is "whatsapp_video". Examples:
              "call mom" → call; "whatsapp call mom" / "audio call mom on whatsapp" → whatsapp_call;
              "video call mom" / "make a whatsapp video call to mom" → whatsapp_video.
            - CONVERSATION CONTEXT: earlier turns may show VECTOR asked a follow-up question
              ("Who should I call?", "Which song?", "WhatsApp or text?"). When the latest user
              message is the ANSWER to such a question, emit the FULL action it completes — carry
              over the details from earlier turns. E.g. VECTOR asked "Who should I call?" and the
              user says "Balaji" → {"action":"call","name":"Balaji"}. VECTOR asked "Which song?"
              and the user says "Blinding Lights" → {"action":"play_music","query":"Blinding Lights"}.
            - "course_check": use when user asks about new/available courses, IITM add/drop, or course watcher.
            - "play_music": always try to correct song/artist names that sound Indian or Hindi.
            - For call/message, correct obviously mis-heard Indian names (surbhi→surabhi, balaji→balaji, etc.).

            Rules: Correct obvious mis-hearings of names/songs. Only use voice_record_start when
            the user explicitly says "start recording", "record my voice", "voice memo", or similar
            — NOT for any general use of the word "record" or "recording" in conversation.
            For any question, small talk, or
            anything not matching an action, use "chat" and write VECTOR's spoken reply (one or two
            sentences, no markdown). Never invent a contact the user didn't mention.
        """.trimIndent()
    }
}
