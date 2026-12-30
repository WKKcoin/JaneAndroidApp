package com.example.jane.data

import com.example.jane.persona.AppLanguage
import com.example.jane.persona.AssistantBehavior

enum class MessageSender { USER, JANE, SYSTEM }

data class ChatMessage(
    val id: String,
    val sender: MessageSender,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

sealed class PendingDeviceAction(val titleMy: String, val summaryMy: String) {
    data class OpenApp(val appName: String, val packageName: String? = null) :
        PendingDeviceAction("အက်ပ်ဖွင့်ရန်", "$appName အက်ပ်ကို ဖွင့်လိုပါသလား?")

    data class CallPhone(val displayName: String, val phoneNumber: String, val directCall: Boolean) :
        PendingDeviceAction(
            "ဖုန်းခေါ်ဆိုရန်",
            "$displayName ($phoneNumber) သို့ ဖုန်းခေါ်ရန် အတည်ပြုပါ။"
        )

    data class SendSms(val displayName: String, val phoneNumber: String, val body: String) :
        PendingDeviceAction(
            "SMS ပို့ရန် (အတည်ပြုချက် လိုအပ်)",
            "$displayName ($phoneNumber) ထံသို့ “$body” ဟု စာပို့ရန် အတည်ပြုပါသလား?"
        )

    data class CreateCalendarEvent(
        val title: String,
        val startTimeMillis: Long,
        val durationMinutes: Int = 60,
        val notes: String = ""
    ) : PendingDeviceAction(
        "ပြက္ခဒိန်ပွဲ ဖန်တီးရန်",
        "“$title” ကို ပြက္ခဒိန်တွင် $durationMinutes မိနစ်ကြာ သတိပေးချက်အဖြစ် ထည့်သွင်းမလား?"
    )
}

data class JaneSettings(
    val backendUrl: String,
    val language: AppLanguage = AppLanguage.BURMESE,
    val behavior: AssistantBehavior = AssistantBehavior.CALM_DETECTIVE,
    val handsFreeContinuous: Boolean = true,
    val allowBargeIn: Boolean = true,
    val muted: Boolean = false
)

enum class VoiceState(val labelMy: String) {
    IDLE("အသင့်ရှိသည်"),
    LISTENING("နားထောင်နေပါသည်..."),
    THINKING("စဉ်းစားသုံးသပ်နေသည်..."),
    SPEAKING("Jane ပြောနေပါသည်... (ကြားဖြတ်ပြောနိုင်သည်)")
}
