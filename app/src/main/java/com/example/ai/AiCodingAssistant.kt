package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.example.engine.McpToolRegistry
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiCodingAssistant"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
  "unavailable",
  "overloaded",
  "high demand",
  "resource exhausted",
  "resource_exhausted",
  "quota",
  "rate limit",
  "too many requests",
  "deadline exceeded",
)

data class AiChatMessage(
  val id: Long,
  val isUser: Boolean,
  val text: String,
  val isError: Boolean = false,
  val mcpCalls: List<String> = emptyList(),
  val extractedCode: String? = null,
)

sealed interface AiStreamChunk {
  data class Delta(val accumulatedText: String) : AiStreamChunk
  data class Completed(val fullText: String) : AiStreamChunk
}

class AiCodingAssistant {

  private val systemPrompt: Content by lazy {
    content {
      text(
        """
        You are Antigravity, an expert mobile IDE coding assistant built into LintCraft.
        You help developers write, debug, refactor, and preview HTML, CSS/SCSS, JavaScript, TypeScript, React JSX, Vue SFC, JSON, Python, and C++.
        Be concise, accurate, and practical for mobile screens.
        When providing updated code for the active file, wrap the complete updated file or snippet in a fenced markdown code block (```lang ... ```).
        If the user asks you to inspect, create, lint, format, organize imports, or run files via MCP tools, you may emit one or more MCP call directives on their own line:
        [[MCP_CALL: tool_name {"arg": "value"}]]
        Available MCP tools:
        ${McpToolRegistry.schemaPromptSummary()}
        """.trimIndent()
      )
    }
  }

  private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
    Firebase.ai.generativeModel(
      modelName = modelName,
      generationConfig = generationConfig {
        thinkingConfig = thinkingConfig {
          thinkingLevel = level
        }
      },
      systemInstruction = systemPrompt,
    )

  private val primaryModel by lazy {
    createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
  }

  private val fallbackModel by lazy {
    createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) throw e
      Log.w(TAG, "Primary model hit transient error; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
  }

  fun streamGeminiChat(
    history: List<AiChatMessage>,
    userPromptWithContext: String,
  ): Flow<AiStreamChunk> = flow {
    val chatHistory = history
      .filter { !it.isError && it.text.isNotBlank() }
      .takeLast(10)
      .map { msg ->
        content(if (msg.isUser) "user" else "model") { text(msg.text) }
      }

    val fullText = runWithFallback { model ->
      val chat = model.startChat(history = chatHistory)
      val accumulated = StringBuilder()
      chat.sendMessageStream(userPromptWithContext).collect { chunk ->
        val delta = chunk.text
        if (!delta.isNullOrEmpty()) {
          accumulated.append(delta)
          emit(AiStreamChunk.Delta(accumulated.toString()))
        }
      }
      accumulated.toString()
    }
    emit(AiStreamChunk.Completed(fullText))
  }

  suspend fun callOpenAiCompatible(
    endpoint: String,
    model: String,
    apiKey: String,
    history: List<AiChatMessage>,
    userPromptWithContext: String,
  ): String = withContext(Dispatchers.IO) {
    if (apiKey.isBlank()) {
      throw IllegalStateException("OpenAI API key is empty. Add your key in Extensions -> OpenAI Compatible Provider, or switch back to Gemini.")
    }
    val url = URL(endpoint.trim())
    val conn = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = 20_000
      readTimeout = 35_000
      doOutput = true
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
    }

    val messages = JSONArray()
    messages.put(
      JSONObject()
        .put("role", "system")
        .put("content", "You are an expert mobile IDE coding assistant. Provide concise code help with fenced code blocks.")
    )
    history.filter { !it.isError && it.text.isNotBlank() }.takeLast(8).forEach { msg ->
      messages.put(
        JSONObject()
          .put("role", if (msg.isUser) "user" else "assistant")
          .put("content", msg.text)
      )
    }
    messages.put(JSONObject().put("role", "user").put("content", userPromptWithContext))

    val payload = JSONObject()
      .put("model", model.trim().ifBlank { "gpt-4o-mini" })
      .put("messages", messages)
      .put("temperature", 0.3)

    OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }
    val status = conn.responseCode
    val stream = if (status in 200..299) conn.inputStream else conn.errorStream
    val body = BufferedReader(InputStreamReader(stream)).use { it.readText() }
    if (status !in 200..299) {
      throw IllegalStateException("OpenAI endpoint error HTTP $status: $body")
    }
    val json = JSONObject(body)
    val reply = json.getJSONArray("choices")
      .getJSONObject(0)
      .getJSONObject("message")
      .getString("content")
    reply
  }
}
