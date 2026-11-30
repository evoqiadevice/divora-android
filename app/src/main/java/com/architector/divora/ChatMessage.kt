package com.architector.divora

import org.json.JSONObject

/** A chat turn. [parts] holds extra Gemini parts (uploaded files, text files) for this turn. */
data class ChatMessage(val role: String, var text: String, val parts: List<JSONObject> = emptyList())
