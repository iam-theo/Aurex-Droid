package com.example.aurex.ai

import android.util.Log
import com.example.BuildConfig
import com.example.aurex.data.ActionStep
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class Part(val text: String? = null)

@JsonClass(generateAdapter = true)
data class Content(val parts: List<Part>)

@JsonClass(generateAdapter = true)
data class GenerationConfig(
    val responseMimeType: String? = null,
    val temperature: Float? = null
)

@JsonClass(generateAdapter = true)
data class GenerateContentRequest(
    val contents: List<Content>,
    val systemInstruction: Content? = null,
    val generationConfig: GenerationConfig? = null
)

@JsonClass(generateAdapter = true)
data class Candidate(val content: Content)

@JsonClass(generateAdapter = true)
data class GenerateContentResponse(val candidates: List<Candidate>?)

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

@JsonClass(generateAdapter = true)
data class GeminiActionJson(
    val type: String,
    val param: String,
    val delayMs: Long = 0
)

@JsonClass(generateAdapter = true)
data class GeminiMemorySaveJson(
    val key: String,
    val value: String
)

@JsonClass(generateAdapter = true)
data class AurexResponsePlan(
    val thought: String,
    val reply: String,
    val actions: List<GeminiActionJson>?,
    val memorySave: GeminiMemorySaveJson?
)

object GeminiClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val apiService: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }

    private val planAdapter = moshi.adapter(AurexResponsePlan::class.java)

    /**
     * Sends user instruction, screen context, and recent logs to Gemini to plan conversational reply and actions.
     */
    suspend fun planActions(
        userPrompt: String,
        screenContext: String,
        recentLogs: List<String>,
        memories: String,
        notifications: String
    ): AurexResponsePlan = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext AurexResponsePlan(
                thought = "No API Key configured",
                reply = "Please configure your Gemini API Key in the AI Studio Secrets panel first so I can process your command.",
                actions = emptyList(),
                memorySave = null
            )
        }

        val systemInstructionText = """
            You are Aurex, an AI-native Android assistant with extreme control over system features.
            You must reply in a structured JSON schema.
            
            Available system actions you can trigger in the "actions" array:
            - {"type": "WIFI", "param": "on" | "off"} : Toggles Wi-Fi.
            - {"type": "FLASHLIGHT", "param": "on" | "off"} : Toggles device camera flashlight.
            - {"type": "BRIGHTNESS", "param": "0" to "255"} : Adjusts screen brightness level.
            - {"type": "OPEN_APP", "param": "package_name"} : Launch any application (e.g. "com.android.chrome", "com.google.android.youtube", etc.).
            - {"type": "TTS", "param": "speech_text"} : Speak a voice message to the user.
            - {"type": "LOCK_SCREEN", "param": ""} : Locks the device screen immediately using DeviceAdmin receiver.
            - {"type": "SCROLL_UP", "param": ""} : Performs scroll-up action using Accessibility Service.
            - {"type": "SCROLL_DOWN", "param": ""} : Performs scroll-down action using Accessibility Service.
            - {"type": "CLICK_TEXT", "param": "text"} : Clicks a button/link containing text on the active app's screen using Accessibility Service.
            - {"type": "TEXT_INPUT", "param": "text"} : Injects text into the active focused text input using Accessibility Service.
            - {"type": "WAIT", "param": "milliseconds"} : Pauses execution for a duration (e.g. 1000).
            
            You can also save memory key-value pairs in "memorySave" if the user tells you something about themselves, e.g., their name, preference, or goal (e.g., {"key": "user_name", "value": "Theo"}).

            Return a valid JSON object matching this schema:
            {
              "thought": "Brief explanation of how you are handling this request",
              "reply": "Standard conversational voice/text reply (friendly, concise assistant style)",
              "actions": [ ... list of actions to execute sequentially if required ... ],
              "memorySave": { "key": "memory_key", "value": "memory_val" } (optional)
            }
        """.trimIndent()

        val conversationHistory = recentLogs.joinToString("\n") { it }
        val promptText = """
            [SYSTEM CONTEXT]
            Screen Text: $screenContext
            Active Memories: $memories
            Active Notifications: $notifications
            
            [CONVERSATION HISTORY]
            $conversationHistory
            
            [NEW USER COMMAND]
            $userPrompt
        """.trimIndent()

        val request = GenerateContentRequest(
            contents = listOf(Content(parts = listOf(Part(text = promptText)))),
            systemInstruction = Content(parts = listOf(Part(text = systemInstructionText))),
            generationConfig = GenerationConfig(
                responseMimeType = "application/json",
                temperature = 0.2f
            )
        )

        var attempt = 0
        val maxAttempts = 3
        var delayMs = 1500L
        var lastException: Exception? = null

        while (attempt < maxAttempts) {
            try {
                val response = apiService.generateContent(apiKey, request)
                val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                Log.d("GeminiClient", "Raw JSON Response: $jsonText")
                if (jsonText != null) {
                    return@withContext planAdapter.fromJson(jsonText) ?: fallbackPlan("Failed to parse planned JSON")
                } else {
                    return@withContext fallbackPlan("Empty response from Gemini")
                }
            } catch (e: retrofit2.HttpException) {
                lastException = e
                if (e.code() == 429) {
                    attempt++
                    if (attempt < maxAttempts) {
                        Log.w("GeminiClient", "HTTP 429 Rate Limit hit. Retrying attempt $attempt/$maxAttempts in ${delayMs}ms...")
                        kotlinx.coroutines.delay(delayMs)
                        delayMs *= 2
                        continue
                    }
                }
                break
            } catch (e: Exception) {
                lastException = e
                break
            }
        }

        val errorMsg = when (lastException) {
            is retrofit2.HttpException -> {
                val code = lastException.code()
                if (code == 429) {
                    "Gemini API rate limit exceeded (HTTP 429). Please wait a moment before trying again, or configure a personal API Key in the Secrets panel."
                } else {
                    "Error contacting Gemini service: HTTP $code"
                }
            }
            else -> "Error contacting Gemini service: ${lastException?.localizedMessage ?: "Unknown error"}"
        }
        fallbackPlan(errorMsg)
    }

    private fun fallbackPlan(reply: String): AurexResponsePlan {
        return AurexResponsePlan(
            thought = "Fallback triggered",
            reply = reply,
            actions = emptyList(),
            memorySave = null
        )
    }
}
