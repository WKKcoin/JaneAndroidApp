package com.example.jane

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jane.data.*
import com.example.jane.persona.AppLanguage
import com.example.jane.persona.AssistantBehavior
import com.example.jane.ui.JaneTheme
import com.example.jane.ui.JaneViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JaneTheme {
                JaneAppRoot()
            }
        }
    }
}

private enum class JaneTab(val labelMy: String) {
    VOICE("စကားပြော"),
    SETTINGS("ဆက်တင်နှင့်ခွင့်ပြုချက်")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JaneAppRoot(vm: JaneViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(JaneTab.VOICE) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.startOrBargeInVoice()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Jane", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            state.voiceState.labelMy,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { vm.toggleMute() }) {
                        Icon(
                            imageVector = if (state.settings.muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = "အသံ အဖွင့်/အပိတ်"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = currentTab == JaneTab.VOICE,
                    onClick = { currentTab = JaneTab.VOICE },
                    icon = { Icon(Icons.Default.Mic, contentDescription = null) },
                    label = { Text(JaneTab.VOICE.labelMy, fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = currentTab == JaneTab.SETTINGS,
                    onClick = { currentTab = JaneTab.SETTINGS },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(JaneTab.SETTINGS.labelMy, fontSize = 11.sp) }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (currentTab) {
                JaneTab.VOICE -> VoiceChatScreen(
                    state = state,
                    onMicClick = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic || state.voiceState == VoiceState.SPEAKING) {
                            vm.startOrBargeInVoice()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onSendText = { vm.sendMessage(it) },
                    onQuickAction = { vm.requestSampleAction(it) }
                )
                JaneTab.SETTINGS -> SettingsPermissionsScreen(
                    state = state,
                    onUpdateBackend = vm::updateBackendUrl,
                    onSelectLanguage = vm::updateLanguage,
                    onSelectBehavior = vm::updateBehavior,
                    onToggleHandsFree = vm::toggleHandsFree,
                    onToggleBargeIn = vm::toggleBargeIn,
                    onToggleMute = vm::toggleMute,
                    onOpenAppSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = android.net.Uri.parse("package:${context.packageName}")
                            }
                        )
                    }
                )
            }
        }
    }

    // Explicit confirmation UI before consequential device actions
    state.pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { vm.dismissPendingAction() },
            title = { Text(action.titleMy, fontWeight = FontWeight.Bold) },
            text = { Text(action.summaryMy) },
            confirmButton = {
                Button(onClick = { vm.confirmPendingAction() }) {
                    Text("အတည်ပြုမည်")
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissPendingAction() }) {
                    Text("ပယ်ဖျက်မည်")
                }
            }
        )
    }
}

@Composable
private fun VoiceChatScreen(
    state: JaneUiState,
    onMicClick: () -> Unit,
    onSendText: (String) -> Unit,
    onQuickAction: (PendingDeviceAction) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.statusNotice.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.statusNotice,
                    modifier = Modifier.padding(10.dp),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.messages, key = { it.id }) { msg ->
                val isUser = msg.sender == MessageSender.USER
                val isSys = msg.sender == MessageSender.SYSTEM
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = when {
                        isUser -> Arrangement.End
                        isSys -> Arrangement.Center
                        else -> Arrangement.Start
                    }
                ) {
                    Surface(
                        color = when {
                            isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            isSys -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Text(
                            text = msg.text,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            fontSize = if (isSys) 12.sp else 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (state.partialTranscript.isNotBlank()) {
            Text(
                text = "ကြားရသည်: ${state.partialTranscript}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        // Quick test chips for permission-gated actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistChip(
                onClick = { onQuickAction(PendingDeviceAction.OpenApp("YouTube", "com.google.android.youtube")) },
                label = { Text("YouTube ဖွင့်", fontSize = 11.sp) }
            )
            AssistChip(
                onClick = {
                    onQuickAction(
                        PendingDeviceAction.CreateCalendarEvent(
                            title = "Jane သတိပေးချက်",
                            startTimeMillis = System.currentTimeMillis() + 3600_000L,
                            durationMinutes = 30
                        )
                    )
                },
                label = { Text("ပြက္ခဒိန်", fontSize = 11.sp) }
            )
        }

        // Voice / Barge-In button + text composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onMicClick,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(
                        when (state.voiceState) {
                            VoiceState.LISTENING -> Color(0xFFDC2626)
                            VoiceState.SPEAKING -> Color(0xFFD4A359)
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
            ) {
                Icon(
                    imageVector = when (state.voiceState) {
                        VoiceState.LISTENING -> Icons.Default.Stop
                        VoiceState.SPEAKING -> Icons.Default.GraphicEq
                        else -> Icons.Default.Mic
                    },
                    contentDescription = "အသံဖြင့်ပြောရန်",
                    tint = Color(0xFF15120F)
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Jane ဆီ စာရိုက်ပို့ပါ...", fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = RoundedCornerShape(20.dp)
            )

            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        onSendText(inputText)
                        inputText = ""
                    }
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ပို့မည်")
            }
        }
    }
}

@Composable
private fun SettingsPermissionsScreen(
    state: JaneUiState,
    onUpdateBackend: (String) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectBehavior: (AssistantBehavior) -> Unit,
    onToggleHandsFree: (Boolean) -> Unit,
    onToggleBargeIn: (Boolean) -> Unit,
    onToggleMute: (Boolean) -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val context = LocalContext.current
    var backendDraft by remember(state.settings.backendUrl) { mutableStateOf(state.settings.backendUrl) }

    val permissionsList = remember {
        buildList {
            add("Microphone" to Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add("Notifications" to Manifest.permission.POST_NOTIFICATIONS)
            }
            add("Contacts" to Manifest.permission.READ_CONTACTS)
            add("Phone Call" to Manifest.permission.CALL_PHONE)
            add("SMS" to Manifest.permission.SEND_SMS)
            add("Calendar" to Manifest.permission.WRITE_CALENDAR)
        }
    }

    val multiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("အသံနှင့် ဆက်တင်များ", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("အဆက်မပြတ် နားထောင်ရန် (Hands-free)")
                Switch(checked = state.settings.handsFreeContinuous, onCheckedChange = onToggleHandsFree)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ကြားဖြတ်ပြောခွင့် (Barge-in)")
                Switch(checked = state.settings.allowBargeIn, onCheckedChange = onToggleBargeIn)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("အသံပိတ်ထားရန် (Mute)")
                Switch(checked = state.settings.muted, onCheckedChange = { onToggleMute() })
            }
        }

        item {
            Text("ဘာသာစကား", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = state.settings.language == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang.label, fontSize = 12.sp) }
                    )
                }
            }
        }

        item {
            Text("Jane စရိုက်လက္ခဏာ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                AssistantBehavior.entries.forEach { b ->
                    FilterChip(
                        selected = state.settings.behavior == b,
                        onClick = { onSelectBehavior(b) },
                        label = { Text(b.labelMy, fontSize = 12.sp) }
                    )
                }
            }
        }

        item {
            Text("Server-Side LLM Endpoint (API Key မပါပါ)", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = backendDraft,
                onValueChange = { backendDraft = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("HTTPS Server URL") }
            )
            Spacer(Modifier.height(6.dp))
            Button(onClick = { onUpdateBackend(backendDraft) }) {
                Text("Server URL သိမ်းမည်")
            }
        }

        item {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("ခွင့်ပြုချက်များ (Permissions)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            permissionsList.forEach { (label, perm) ->
                val granted = ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, fontSize = 14.sp)
                    Text(
                        if (granted) "ခွင့်ပြုပြီး" else "မပေးရသေး",
                        fontSize = 12.sp,
                        color = if (granted) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { multiLauncher.launch(permissionsList.map { it.second }.toTypedArray()) }) {
                    Text("ခွင့်ပြုချက်တောင်းမည်")
                }
                OutlinedButton(onClick = onOpenAppSettings) {
                    Text("App Settings")
                }
            }
        }
    }
}
