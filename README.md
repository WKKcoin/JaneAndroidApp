# Jane — Native Android Assistant (Kotlin + Jetpack Compose)

Burmese-first, live-voice, detective-inspired AI assistant Android app project with **zero API keys in the APK** and **permission-gated phone controls**.

## Features Included
- **Burmese-first live voice chat** (`my-MM` default, English toggle) using Android `SpeechRecognizer` and `TextToSpeech`
- **Hands-free continuous listening** with automatic restart after Jane finishes speaking
- **Barge-in / interruption** while Jane is speaking (tap mic/stop button or speak to stop TTS immediately)
- **Server-side managed LLM client** (`JaneApiClient.kt` + sample `server/jane_proxy.py`) — no LLM API keys inside the APK
- **Safe detective-inspired Jane persona** (`JanePersona.kt`) — calm and observant, explicitly does not claim psychic powers or impersonate any real person
- **Permission-gated phone controls** (`DeviceActionsManager.kt`) with **explicit confirmation dialog** before consequential actions:
  - Open installed apps (`PackageManager` launch intents)
  - Initiate phone calls (`ACTION_DIAL` default; `ACTION_CALL` only if `CALL_PHONE` is granted)
  - Compose/send SMS (`ACTION_SENDTO` safe fallback or `SmsManager` only after confirmation + `SEND_SMS`)
  - Read/search contacts (only after `READ_CONTACTS` runtime permission)
  - Create calendar events/reminders (`CalendarContract` intent)
- **Transparent Permissions & Settings screen** for Microphone, Notifications, Contacts, Phone, SMS, Calendar, mute, language, behavior style, and HTTPS backend URL

## How to Build & Run in Android Studio
1. Extract `JaneAndroidApp.zip`.
2. Open the `JaneAndroidApp/` folder in **Android Studio** (Ladybug or newer with JDK 17).
3. Let Gradle sync.
4. Set your HTTPS managed backend URL in `app/build.gradle.kts` (`JANE_BACKEND_URL`) or inside the app's **Settings** screen.
5. Run on a modern Android phone (API 26–35) with **Google Speech Services** and the **Burmese (`my-MM`)** voice/language pack installed if available on the device.

## Honest Android OS Restrictions
- **Background listening / always-on wake word:** Modern Android restricts continuous microphone access from the background. Continuous listening works reliably while Jane is in the foreground (or via an explicit user-started microphone foreground service with a persistent notification).
- **Default digital assistant role:** Becoming the system default assistant requires explicit user opt-in inside Android Settings (*Default apps -> Digital assistant app*) and implementing `VoiceInteractionService`.
- **Burmese STT / TTS availability:** Support for offline/online `my-MM` speech recognition and TTS voices depends on the device manufacturer and installed Google Speech/TTS language packs.
- **Opening apps / SMS / calls:** Android 11+ restricts package visibility (`<queries>` is declared for launcher apps), and `CALL_PHONE` / `SEND_SMS` are high-risk permissions that require runtime approval or Google Play policy justification if publishing publicly (using `ACTION_DIAL` and `ACTION_SENDTO` avoids those Play Store restrictions).

## Security Note
Never place LLM provider API keys inside `BuildConfig`, `strings.xml`, or Kotlin source code. Deploy `server/jane_proxy.py` (or your production HTTPS service) and keep secrets strictly in server environment variables.
