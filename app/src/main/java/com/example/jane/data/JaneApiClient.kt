package com.example.jane.data

import com.example.jane.persona.JanePersona
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class JaneReply(
    val text: String,
    val suggestedAction: PendingDeviceAction? = null,
    val usedOfflineFallback: Boolean = false
)

/**
 * Calls your server-side managed LLM proxy endpoint.
 * ZERO API keys are ever embedded in the Android APK.
 */
class JaneApiClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun sendMessage(
        settings: JaneSettings,
        history: List<ChatMessage>,
        userInput: String
    ): JaneReply = withContext(Dispatchers.IO) {
        val localAction = detectQuickActionIntent(userInput)

        // If backend URL is not configured yet, return safe Burmese offline response
        if (settings.backendUrl.isBlank() || settings.backendUrl.contains("your-managed-jane-server.example.com")) {
            return@withContext JaneReply(
                text = buildOfflineDetectiveReply(userInput, localAction),
                suggestedAction = localAction,
                usedOfflineFallback = true
            )
        }

        try {
            val payload = JSONObject().apply {
                put("systemPrompt", JanePersona.SYSTEM_PROMPT_MY + "\n" + JanePersona.buildPersonaHint(settings.behavior))
                put("language", settings.language.localeTag)
                put("message", userInput)
                put("history", JSONArray().apply {
                    history.takeLast(12).forEach { msg ->
                        put(JSONObject().apply {
                            put("role", if (msg.sender == MessageSender.USER) "user" else "assistant")
                            put("content", msg.text)
                        })
                    }
                })
            }

            val request = Request.Builder()
                .url(settings.backendUrl)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Server HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val replyText = json.optString("reply").ifBlank {
                    "စဉ်းစားပြီးပါပြီ—နည်းနည်းလောက် ထပ်ရှင်းပြပေးနိုင်မလား?"
                }
                val action = parseServerAction(json.optJSONObject("action")) ?: localAction
                JaneReply(text = replyText, suggestedAction = action, usedOfflineFallback = false)
            }
        } catch (e: Exception) {
            JaneReply(
                text = "ဆာဗာသို့ မချိတ်ဆက်နိုင်သေးပါ (${e.localizedMessage ?: "Network"})။ " +
                    buildOfflineDetectiveReply(userInput, localAction),
                suggestedAction = localAction,
                usedOfflineFallback = true
            )
        }
    }

    private fun parseServerAction(obj: JSONObject?): PendingDeviceAction? {
        if (obj == null) return null
        return when (obj.optString("type")) {
            "open_app" -> PendingDeviceAction.OpenApp(
                appName = obj.optString("appName", "App"),
                packageName = obj.optString("packageName").ifBlank { null }
            )
            "call_phone" -> PendingDeviceAction.CallPhone(
                displayName = obj.optString("displayName", "Contact"),
                phoneNumber = obj.optString("phoneNumber"),
                directCall = false
            )
            "send_sms" -> PendingDeviceAction.SendSms(
                displayName = obj.optString("displayName", "Contact"),
                phoneNumber = obj.optString("phoneNumber"),
                body = obj.optString("body")
            )
            "calendar_event" -> PendingDeviceAction.CreateCalendarEvent(
                title = obj.optString("title", "Jane Reminder"),
                startTimeMillis = obj.optLong("startTimeMillis", System.currentTimeMillis() + 3600_000L),
                durationMinutes = obj.optInt("durationMinutes", 60),
                notes = obj.optString("notes")
            )
            else -> null
        }
    }

    internal fun detectQuickActionIntent(input: String): PendingDeviceAction? {
        val lower = input.lowercase()
        return when {
            lower.contains("open youtube") || input.contains("youtube ဖွင့်") ->
                PendingDeviceAction.OpenApp("YouTube", "com.google.android.youtube")
            lower.contains("open chrome") || input.contains("chrome ဖွင့်") ->
                PendingDeviceAction.OpenApp("Chrome", "com.android.chrome")
            lower.contains("calendar") || input.contains("ပြက္ခဒိန်") || input.contains("သတိပေး") ->
                PendingDeviceAction.CreateCalendarEvent(
                    title = input.take(40),
                    startTimeMillis = System.currentTimeMillis() + 3600_000L,
                    durationMinutes = 30
                )
            else -> null
        }
    }

    private fun buildOfflineDetectiveReply(input: String, action: PendingDeviceAction?): String {
        if (action != null) {
            return "သေချာပါပြီ။ အဲ့ဒီလုပ်ဆောင်ချက်ကို မလုပ်ဆောင်ခင် အောက်က အတည်ပြုဘောက်စ်မှာ အရင်စစ်ဆေးပေးပါ။"
        }
        return when {
            input.contains("လိမ်") || input.contains("သံသယ") ->
                "စိတ်ဝင်စားစရာပဲ။ တစ်ယောက်ယောက် ပြောတာ မှန်မမှန် စစ်ချင်ရင် အရင်ဆုံး ပုံမှန်စကားပြောပုံ (baseline) ကို သတိထားပြီး အချက်အလက်တွေ ကွဲလွဲမှုရှိမရှိ အေးအေးဆေးဆေး နှိုင်းယှဉ်ကြည့်ပါ။ (မှတ်ချက်: တန်ခိုးတွေ မရှိပါဘူး—အချက်အလက်အခြေခံ သုံးသပ်မှုသာ ဖြစ်ပါတယ်။)"
            else ->
                "“$input” လို့ ပြောတာကို ကြားလိုက်ပါပြီ။ အခု offline demo မုဒ်မှာ ရှိနေလို့ သင်၏ server endpoint ကို Settings မှာ ထည့်ပြီးတာနဲ့ အပြည့်အဝ ချိတ်ဆက်ဖြေကြားပေးနိုင်ပါမယ်။"
        }
    }
}
