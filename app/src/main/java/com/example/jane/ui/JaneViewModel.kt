package com.example.jane.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.jane.BuildConfig
import com.example.jane.actions.DeviceActionsManager
import com.example.jane.data.ChatMessage
import com.example.jane.data.JaneApiClient
import com.example.jane.data.JaneSettings
import com.example.jane.data.MessageSender
import com.example.jane.data.PendingDeviceAction
import com.example.jane.data.VoiceState
import com.example.jane.persona.AppLanguage
import com.example.jane.persona.AssistantBehavior
import com.example.jane.voice.VoiceEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class JaneUiState(
    val messages: List<ChatMessage> = listOf(
        ChatMessage(
            id = "welcome",
            sender = MessageSender.JANE,
            text = "မင်္ဂလာပါဗျာ။ ကျွန်တော် Jane ပါ။ သဘာဝလွန်တန်ခိုးတွေ မရှိပါဘူး—ဒါပေမဲ့ အချက်အလက်တွေနဲ့ သဲလွန်စလေးတွေကို သေချာသုံးသပ်ပေးနိုင်ပါတယ်။ ဒီနေ့ ဘာကူညီပေးရမလဲ?"
        )
    ),
    val voiceState: VoiceState = VoiceState.IDLE,
    val partialTranscript: String = "",
    val settings: JaneSettings = JaneSettings(backendUrl = BuildConfig.JANE_BACKEND_URL),
    val pendingAction: PendingDeviceAction? = null,
    val statusNotice: String = ""
)

class JaneViewModel(application: Application) : AndroidViewModel(application) {
    private val apiClient = JaneApiClient()
    val deviceActions = DeviceActionsManager(application)

    private val _uiState = MutableStateFlow(JaneUiState())
    val uiState: StateFlow<JaneUiState> = _uiState.asStateFlow()

    val voiceEngine = VoiceEngine(
        context = application,
        onPartialText = { partial ->
            _uiState.update { it.copy(partialTranscript = partial) }
        },
        onFinalText = { finalText ->
            _uiState.update { it.copy(partialTranscript = "") }
            sendMessage(finalText)
        },
        onSpeakingStarted = {
            _uiState.update { it.copy(voiceState = VoiceState.SPEAKING) }
        },
        onSpeakingFinished = {
            _uiState.update {
                if (it.voiceState == VoiceState.SPEAKING) it.copy(voiceState = VoiceState.IDLE) else it
            }
        },
        onListeningChanged = { listening ->
            _uiState.update {
                if (listening) it.copy(voiceState = VoiceState.LISTENING)
                else if (it.voiceState == VoiceState.LISTENING) it.copy(voiceState = VoiceState.IDLE)
                else it
            }
        },
        onStatusNotice = { notice ->
            _uiState.update { it.copy(statusNotice = notice) }
        }
    )

    fun startOrBargeInVoice() {
        val current = _uiState.value
        when (current.voiceState) {
            VoiceState.SPEAKING -> voiceEngine.interruptAndListen()
            VoiceState.LISTENING -> voiceEngine.stopListening()
            else -> voiceEngine.startListening()
        }
    }

    fun sendMessage(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return

        val userMsg = ChatMessage(UUID.randomUUID().toString(), MessageSender.USER, clean)
        _uiState.update {
            it.copy(
                messages = it.messages + userMsg,
                voiceState = VoiceState.THINKING,
                statusNotice = ""
            )
        }

        viewModelScope.launch {
            val snapshot = _uiState.value
            val reply = apiClient.sendMessage(snapshot.settings, snapshot.messages, clean)
            val janeMsg = ChatMessage(UUID.randomUUID().toString(), MessageSender.JANE, reply.text)
            _uiState.update {
                it.copy(
                    messages = it.messages + janeMsg,
                    pendingAction = reply.suggestedAction ?: it.pendingAction,
                    voiceState = VoiceState.IDLE
                )
            }
            voiceEngine.speak(reply.text)
        }
    }

    fun confirmPendingAction() {
        val action = _uiState.value.pendingAction ?: return
        _uiState.update { it.copy(pendingAction = null) }
        val result = when (action) {
            is PendingDeviceAction.OpenApp -> deviceActions.openInstalledApp(action.appName, action.packageName)
            is PendingDeviceAction.CallPhone -> deviceActions.initiateCall(action.phoneNumber, action.directCall)
            is PendingDeviceAction.SendSms -> deviceActions.sendConfirmedSms(action.phoneNumber, action.body)
            is PendingDeviceAction.CreateCalendarEvent ->
                deviceActions.createCalendarEvent(action.title, action.startTimeMillis, action.durationMinutes, action.notes)
        }
        val sysMsg = ChatMessage(UUID.randomUUID().toString(), MessageSender.SYSTEM, result.messageMy)
        _uiState.update { it.copy(messages = it.messages + sysMsg, statusNotice = result.messageMy) }
    }

    fun dismissPendingAction() {
        val sysMsg = ChatMessage(
            UUID.randomUUID().toString(),
            MessageSender.SYSTEM,
            "လုပ်ဆောင်ချက်ကို ပယ်ဖျက်လိုက်ပါပြီ။"
        )
        _uiState.update { it.copy(pendingAction = null, messages = it.messages + sysMsg) }
    }

    fun updateBackendUrl(url: String) {
        _uiState.update { it.copy(settings = it.settings.copy(backendUrl = url.trim())) }
    }

    fun updateLanguage(language: AppLanguage) {
        _uiState.update { it.copy(settings = it.settings.copy(language = language)) }
        syncVoiceConfig()
    }

    fun updateBehavior(behavior: AssistantBehavior) {
        _uiState.update { it.copy(settings = it.settings.copy(behavior = behavior)) }
    }

    fun toggleHandsFree(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(handsFreeContinuous = enabled)) }
        syncVoiceConfig()
    }

    fun toggleBargeIn(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(allowBargeIn = enabled)) }
    }

    fun toggleMute() {
        _uiState.update { it.copy(settings = it.settings.copy(muted = !it.settings.muted)) }
        syncVoiceConfig()
    }

    fun requestSampleAction(action: PendingDeviceAction) {
        _uiState.update { it.copy(pendingAction = action) }
    }

    private fun syncVoiceConfig() {
        val s = _uiState.value.settings
        voiceEngine.updateConfig(s.language.localeTag, s.handsFreeContinuous, s.muted)
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }
}
