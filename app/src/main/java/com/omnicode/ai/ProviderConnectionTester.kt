package com.omnicode.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ProviderTestResult(
    val success: Boolean,
    val message: String,
    val models: List<String> = emptyList()
)

object ProviderConnectionTester {

    suspend fun test(
        baseUrl: String,
        apiKey: String
    ): ProviderTestResult = withContext(Dispatchers.IO) {

        var connection: HttpURLConnection? = null

        try {
            require(
                baseUrl.startsWith("https://") ||
                baseUrl.startsWith("http://")
            ) {
                "Invalid provider URL."
            }

            val url = URL(baseUrl.trimEnd('/') + "/models")

            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "application/json")

            if (apiKey.isNotBlank()) {
                connection.setRequestProperty(
                    "Authorization",
                    "Bearer $apiKey"
                )
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val response = stream?.bufferedReader()?.use {
                it.readText()
            }.orEmpty()

            if (code !in 200..299) {
                return@withContext ProviderTestResult(
                    success = false,
                    message = "Connection failed (HTTP $code)."
                )
            }

            val models = try {
                val data = JSONObject(response).optJSONArray("data")
                    ?: JSONArray()

                buildList {
                    for (i in 0 until data.length()) {
                        val item = data.optJSONObject(i) ?: continue
                        val id = item.optString("id")
                        if (id.isNotBlank()) add(id)
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }

            ProviderTestResult(
                success = true,
                message = if (models.isEmpty()) {
                    "Connected. Model list was not available."
                } else {
                    "Connected. Found ${models.size} model(s)."
                },
                models = models
            )

        } catch (e: Exception) {
            ProviderTestResult(
                success = false,
                message = e.message ?: "Connection error."
            )
        } finally {
            connection?.disconnect()
        }
    }
}
