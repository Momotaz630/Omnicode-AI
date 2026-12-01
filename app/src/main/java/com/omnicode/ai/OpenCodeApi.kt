package com.omnicode.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

data class OpenCodeChatMessage(
    val role: String,
    val text: String
)

class OpenCodeApi(
    private val baseUrl: String = "http://127.0.0.1:4096",
    private val password: String
) {

    private fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        timeout: Int = 60_000
    ): String {
        val connection = URL(
            baseUrl.trimEnd('/') + path
        ).openConnection() as HttpURLConnection

        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = timeout
            connection.setRequestProperty(
                "Authorization",
                "Basic " + Base64.getEncoder().encodeToString(
                    "opencode:$password".toByteArray()
                )
            )
            connection.setRequestProperty(
                "Accept",
                "application/json"
            )

            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )
                connection.outputStream.use {
                    it.write(body.toString().toByteArray())
                }
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val response = stream?.bufferedReader()?.use {
                it.readText()
            } ?: ""

            if (code !in 200..299) {
                throw IllegalStateException(
                    "OpenCode HTTP $code: ${response.take(2000)}"
                )
            }

            return response
        } finally {
            connection.disconnect()
        }
    }

    suspend fun createSession(
        title: String = "OmniCode AI Session"
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("title", title)
        val result = JSONObject(
            request("POST", "/session", body)
        )
        result.getString("id")
    }

    suspend fun sendMessage(
        sessionId: String,
        message: String
    ): String = withContext(Dispatchers.IO) {
        require(message.isNotBlank()) {
            "Message cannot be empty."
        }

        val parts = JSONArray().put(
            JSONObject()
                .put("type", "text")
                .put("text", message)
        )

        val body = JSONObject().put("parts", parts)

        val response = JSONObject(
            request(
                "POST",
                "/session/$sessionId/message",
                body,
                timeout = 600_000
            )
        )

        extractText(response.optJSONArray("parts"))
    }

    suspend fun getMessages(
        sessionId: String
    ): List<OpenCodeChatMessage> = withContext(Dispatchers.IO) {
        val response = JSONArray(
            request("GET", "/session/$sessionId/message")
        )

        buildList {
            for (i in 0 until response.length()) {
                val item = response.getJSONObject(i)
                val info = item.optJSONObject("info")
                    ?: continue

                val role = info.optString("role", "unknown")
                val text = extractText(
                    item.optJSONArray("parts")
                )

                if (text.isNotBlank()) {
                    add(OpenCodeChatMessage(role, text))
                }
            }
        }
    }

    private fun extractText(parts: JSONArray?): String {
        if (parts == null) return ""

        val result = StringBuilder()

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue

            if (part.optString("type") == "text") {
                val value = part.optString("text")
                if (value.isNotBlank()) {
                    if (result.isNotEmpty()) result.append("\n")
                    result.append(value)
                }
            }
        }

        return result.toString()
    }
}
