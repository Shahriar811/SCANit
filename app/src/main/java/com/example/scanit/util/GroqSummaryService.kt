package com.example.scanit.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

enum class SummaryStyle(val label: String, val instruction: String) {
    CONCISE(
        label = "Concise",
        instruction = "Provide a clear, concise summary in 3 to 5 sentences covering the main thesis, essential facts, and conclusion."
    ),
    KEY_POINTS(
        label = "Key Points",
        instruction = "Summarize the article into 4 to 7 clear bullet points using '• ' at the start of each line, highlighting the key ideas, facts, and takeaways."
    ),
    DETAILED(
        label = "Detailed",
        instruction = "Provide a structured summary with plain-text section titles (Overview, Key Details, Conclusion) and concise bullet points using '• ' where helpful."
    )
}

/**
 * Client for summarizing, cleaning OCR text, and formatting documents via Groq's Chat Completions API.
 */
object GroqSummaryService {
    private const val GROQ_API_URL = "https://api.groq.com/openai/v1/chat/completions"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val MAX_COMPLETION_TOKENS = 4096
    internal const val MAX_ARTICLE_CHARS = 48_000

    private val THINK_BLOCK_REGEX = Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)

    suspend fun summarizeArticle(
        articleText: String,
        apiKey: String,
        model: String,
        style: SummaryStyle = SummaryStyle.CONCISE
    ): Result<String> {
        val trimmedText = articleText.trim()
        if (trimmedText.isEmpty()) {
            return Result.failure(IllegalArgumentException("No article text found to summarize."))
        }
        val payload = buildRequestPayload(trimmedText, style, model)
        return executeChatCompletion(payload, apiKey)
    }

    /**
     * Uses Groq LLM to fix OCR line breaks, obvious character recognition typos, and paragraph flow
     * without altering facts or inventing content.
     */
    suspend fun cleanAndFormatOcrText(
        rawOcrText: String,
        apiKey: String,
        model: String
    ): Result<String> {
        val trimmedText = rawOcrText.trim()
        if (trimmedText.isEmpty()) {
            return Result.failure(IllegalArgumentException("No scanned text found to clean."))
        }
        val systemPrompt = buildString {
            append("You are an OCR post-processing assistant inside a document scanner app. ")
            append("Clean up raw OCR-extracted text by fixing broken mid-sentence line wraps, spacing, punctuation, ")
            append("and obvious OCR character errors while keeping every factual detail, number, and meaning intact. ")
            append("Preserve natural paragraph structure. Output ONLY the cleaned text with no extra commentary.")
        }
        val payload = buildChatPayload(
            systemPrompt = systemPrompt,
            userPrompt = prepareArticleText(trimmedText),
            model = model,
            temperature = 0.15
        )
        return executeChatCompletion(payload, apiKey)
    }

    /**
     * Polishes scanned text into well-structured prose with clean headings for PDF/Word export.
     */
    suspend fun polishTextForDocument(
        rawText: String,
        apiKey: String,
        model: String
    ): Result<String> {
        val trimmedText = rawText.trim()
        if (trimmedText.isEmpty()) {
            return Result.failure(IllegalArgumentException("No text found to format."))
        }
        val systemPrompt = buildString {
            append("You are a document formatting assistant. Organize and polish the user's scanned text into ")
            append("a clean, readable document suitable for PDF or Word export. Fix OCR artifacts, unify paragraph breaks, ")
            append("and keep all original information faithful without inventing facts. Output ONLY the formatted document text.")
        }
        val payload = buildChatPayload(
            systemPrompt = systemPrompt,
            userPrompt = prepareArticleText(trimmedText),
            model = model,
            temperature = 0.2
        )
        return executeChatCompletion(payload, apiKey)
    }

    private suspend fun executeChatCompletion(
        payload: JSONObject,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Groq API key is missing. Add one in Settings.")
            )
        }

        var connection: HttpURLConnection? = null
        try {
            val url = URL(GROQ_API_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $trimmedKey")
            }

            connection.outputStream.use { output ->
                output.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val statusCode = connection.responseCode
            val responseBody = if (statusCode in 200..299) {
                connection.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            } else {
                connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: connection.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: ""
            }

            if (statusCode in 200..299) {
                parseResponseContent(responseBody)
            } else {
                Result.failure(IOException(parseErrorMessage(statusCode, responseBody)))
            }
        } catch (e: UnknownHostException) {
            Result.failure(IOException("Unable to reach Groq API. Check your internet connection.", e))
        } catch (e: SocketTimeoutException) {
            Result.failure(IOException("Request timed out while waiting for AI response. Please retry.", e))
        } catch (e: IOException) {
            Result.failure(IOException("Network error: ${e.message ?: "Unable to connect"}", e))
        } catch (e: Exception) {
            Result.failure(Exception("AI request failed: ${e.message ?: "Unknown error"}", e))
        } finally {
            connection?.disconnect()
        }
    }

    internal fun buildRequestPayload(
        articleText: String,
        style: SummaryStyle,
        model: String
    ): JSONObject {
        val preparedText = prepareArticleText(articleText)
        val systemPrompt = buildString {
            append("You are a precise article summarization assistant in a document scanner app. ")
            append("The user provides OCR-extracted text from scanned pages of an article. ")
            append("Ignore minor OCR artifacts, stray page numbers, headers/footers, or broken line wraps. ")
            append("Summarize only information present in the provided text without inventing facts. ")
            append("Respond in the same language as the article when clear. ")
            append(style.instruction)
        }
        return buildChatPayload(
            systemPrompt = systemPrompt,
            userPrompt = "Summarize this scanned article (${style.label}):\n\n$preparedText",
            model = model,
            temperature = 0.3
        )
    }

    internal fun buildChatPayload(
        systemPrompt: String,
        userPrompt: String,
        model: String,
        temperature: Double = 0.3
    ): JSONObject {
        val normalizedModel = model.trim().ifEmpty { "openai/gpt-oss-120b" }
        val messages = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            put(JSONObject().apply {
                put("role", "user")
                put("content", userPrompt)
            })
        }

        return JSONObject().apply {
            put("model", normalizedModel)
            put("messages", messages)
            put("temperature", temperature)
            put("max_completion_tokens", MAX_COMPLETION_TOKENS)
            // Reasoning models such as openai/gpt-oss-120b share the completion token budget
            // between chain-of-thought and answer, so keep reasoning low and separated.
            if (normalizedModel.startsWith("openai/gpt-oss", ignoreCase = true)) {
                put("reasoning_effort", "low")
                put("reasoning_format", "parsed")
            }
        }
    }

    internal fun prepareArticleText(articleText: String): String {
        val normalized = articleText.trim()
        if (normalized.length <= MAX_ARTICLE_CHARS) {
            return normalized
        }
        val cutIndex = normalized.lastIndexOf('\n', MAX_ARTICLE_CHARS)
            .takeIf { it > MAX_ARTICLE_CHARS / 2 }
            ?: normalized.lastIndexOf(' ', MAX_ARTICLE_CHARS)
                .takeIf { it > MAX_ARTICLE_CHARS / 2 }
            ?: MAX_ARTICLE_CHARS
        return normalized.substring(0, cutIndex).trimEnd() + "\n\n[Article truncated for length]"
    }

    internal fun parseResponseContent(responseBody: String): Result<String> {
        if (responseBody.isBlank()) {
            return Result.failure(IOException("Received an empty response from Groq API."))
        }
        return try {
            val root = JSONObject(responseBody)
            if (root.has("error")) {
                val errorMsg = root.optJSONObject("error")?.optString("message").orEmpty()
                return Result.failure(IOException(errorMsg.ifBlank { "Groq API returned an error." }))
            }
            val choices = root.optJSONArray("choices")
                ?: return Result.failure(IOException("Unexpected API response: missing choices."))
            if (choices.length() == 0) {
                return Result.failure(IOException("No response choices returned by AI."))
            }
            val firstChoice = choices.optJSONObject(0)
                ?: return Result.failure(IOException("Invalid choice format in API response."))
            val finishReason = firstChoice.optString("finish_reason", "")
            val rawContent = firstChoice.optJSONObject("message")?.optString("content").orEmpty()
            val cleaned = rawContent.replace(THINK_BLOCK_REGEX, "").trim()

            if (cleaned.isEmpty()) {
                val msg = if (finishReason == "length") {
                    "AI output exceeded the token limit before completing. Try a shorter excerpt or Concise style."
                } else {
                    "AI returned an empty response. Please try again."
                }
                Result.failure(IOException(msg))
            } else {
                Result.success(cleaned)
            }
        } catch (e: Exception) {
            Result.failure(IOException("Unable to parse Groq API response.", e))
        }
    }

    internal fun parseErrorMessage(statusCode: Int, errorBody: String?): String {
        val serverMessage = try {
            if (!errorBody.isNullOrBlank()) {
                JSONObject(errorBody).optJSONObject("error")?.optString("message").orEmpty()
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }

        return when (statusCode) {
            401 -> "Invalid or expired Groq API key (401). Update your key in Settings."
            429 -> if (serverMessage.isNotBlank()) "Rate limit reached: $serverMessage" else "Rate limit reached. Please wait and try again."
            else -> if (serverMessage.isNotBlank()) {
                "Groq API error ($statusCode): $serverMessage"
            } else {
                "Groq API request failed with HTTP $statusCode."
            }
        }
    }
}
