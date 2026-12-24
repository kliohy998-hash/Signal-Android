/*
 * Halis Mensagens contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package org.thoughtcrime.securesms.halisai

import android.content.Context
import android.content.SharedPreferences
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Settings and network access for the separate Halis AI chat.
 *
 * Everything here is configured by an adult on the device itself: provider name,
 * base URL, model and API key live only in this app's private preferences.
 * No key is embedded in the app and no reply is ever simulated. Signal
 * conversations are never read or sent by this code.
 */
data class HalisAiConfig(
  val providerName: String = "",
  val baseUrl: String = "",
  val model: String = "",
  val apiKey: String = ""
)

data class HalisAiMessage(
  val role: String,
  val content: String
)

class HalisAiException(message: String) : Exception(message)

object HalisAiRepository {

  private const val PREFS_NAME = "halis_ai"
  private const val KEY_PROVIDER = "provider_name"
  private const val KEY_BASE_URL = "base_url"
  private const val KEY_MODEL = "model"
  private const val KEY_API_KEY = "api_key"

  private const val SYSTEM_PROMPT =
    "Você é a IA do Halis Mensagens, uma conversa separada em português brasileiro. Ajude de forma clara, curta e amigável. Você não tem acesso às conversas do Signal do usuário."

  private fun preferences(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun loadConfig(context: Context): HalisAiConfig {
    val prefs = preferences(context)
    return HalisAiConfig(
      providerName = prefs.getString(KEY_PROVIDER, "") ?: "",
      baseUrl = prefs.getString(KEY_BASE_URL, "") ?: "",
      model = prefs.getString(KEY_MODEL, "") ?: "",
      apiKey = prefs.getString(KEY_API_KEY, "") ?: ""
    )
  }

  fun saveConfig(context: Context, config: HalisAiConfig) {
    preferences(context).edit()
      .putString(KEY_PROVIDER, config.providerName.trim())
      .putString(KEY_BASE_URL, config.baseUrl.trim())
      .putString(KEY_MODEL, config.model.trim())
      .putString(KEY_API_KEY, config.apiKey.trim())
      .apply()
  }

  fun isConfigured(config: HalisAiConfig): Boolean =
    config.baseUrl.isNotBlank() && config.model.isNotBlank()

  private fun chatCompletionsUrl(baseUrl: String): String {
    val trimmed = baseUrl.trim().trimEnd('/')
    return if (trimmed.endsWith("/chat/completions")) trimmed else "$trimmed/chat/completions"
  }

  /**
   * Sends [history] (user/assistant turns only, without the system prompt) to the
   * configured OpenAI-compatible endpoint and returns the assistant reply text.
   * Blocking: callers must invoke this off the main thread.
   */
  fun sendChat(config: HalisAiConfig, history: List<HalisAiMessage>): String {
    val messages = JSONArray()
    messages.put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
    for (message in history) {
      messages.put(JSONObject().put("role", message.role).put("content", message.content))
    }

    val body = JSONObject()
      .put("model", config.model.trim())
      .put("messages", messages)
      .put("stream", false)
      .toString()

    val requestBuilder = Request.Builder()
      .url(chatCompletionsUrl(config.baseUrl))
      .header("Content-Type", "application/json")
    if (config.apiKey.isNotBlank()) {
      requestBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
    }
    val request = requestBuilder
      .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
      .build()

    val client = OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .build()

    return try {
      client.newCall(request).execute().use { response ->
        val responseBody = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          throw HalisAiException("HTTP ${response.code}: ${responseBody.take(300)}")
        }
        parseReply(responseBody)
      }
    } catch (e: HalisAiException) {
      throw e
    } catch (e: IOException) {
      throw HalisAiException(e.message ?: "network error")
    }
  }

  private fun parseReply(responseBody: String): String {
    val root = try {
      JSONObject(responseBody)
    } catch (e: Exception) {
      throw HalisAiException("invalid JSON response")
    }
    val choices = root.optJSONArray("choices")
    if (choices == null || choices.length() == 0) {
      throw HalisAiException("no choices in response")
    }
    val first = choices.optJSONObject(0) ?: throw HalisAiException("invalid choice in response")
    val message = first.optJSONObject("message")
    val content = message?.optString("content")?.takeIf { it.isNotBlank() }
      ?: first.optString("text").takeIf { it.isNotBlank() }
      ?: throw HalisAiException("empty reply in response")
    return content.trim()
  }
}
