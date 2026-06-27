# Aurex: AI-Native Android System Assistant

Aurex is a production-grade, highly integrated, AI-native Android system assistant. Running fully within the Android security boundaries, Aurex implements custom voice activation, speech synthesis, and deep Android automation through modern Jetpack Compose, Room persistence, and direct Gemini API planning.

---

## 🛠️ Key Architectural Components

### 1. Wake Word Voice Engine (`WakeWordEngine.kt`)
- **Continuous Detection**: Uses Android’s native `SpeechRecognizer` in an auto-restarting background listening loop.
- **Triggers**: Listens continuously for **"Hello Aurex"**, **"Aurex"**, or **"Hey Aurex"**. Once heard, it fires a callback to transition the assistant to listening state and vocalize readiness.

### 2. Direct AI Intent & Action Planner (`GeminiClient.kt`)
- **Model**: Powered by `gemini-3.5-flash`.
- **System Prompt**: Forces Gemini to output a structured JSON response schema containing:
  - `thought`: Self-explanation thinking process.
  - `reply`: A friendly vocal text message.
  - `actions`: A sequenced list of executable device command steps.
  - `memorySave`: Key-value pair database learn instructions (e.g., remembering user name or preferences).

### 3. Action Execution Engine (`ActionExecutor.kt`)
- **Text-To-Speech (TTS)**: Translates AI replies into fluid audio voice feedback.
- **Hardware Integrations**: Directly toggles the camera **Flashlight** or coordinates system **Wi-Fi** panels.
- **Default Assistant Services**: Implements standard Android `VoiceInteractionService` and `VoiceInteractionSessionService`, enabling Aurex to register as the system's **Default Assistant App**.
- **Admin Powers**: Uses Android **DevicePolicyManager** to immediately lock the screen during lockdown security procedures.

### 4. Accessibility Automator (`AurexAccessibilityService.kt`)
Allows Aurex to automate interaction on other apps:
- `extractScreenText()`: Reads visible textual details on the screen to provide real-time environment context to the AI.
- `clickText(text)`: Performs automated click actions on buttons matching target text.
- `inputFocusedText(text)`: Safely inputs text into active edit forms.
- `scroll(down)`: Performs forward/backward scrolls.

### 5. Notification Interceptor (`AurexNotificationListener.kt`)
- Extends Android `NotificationListenerService` to intercept active notifications from social, mail, or system packages, giving Aurex real-time awareness of incoming messages.

### 6. Local Memory & Workflow Engine (`Database.kt` / `Repository.kt`)
- Powered by a local **Room Database**, persistence includes:
  - **Chat Logs**: Full conversation transcripts.
  - **Memory Chunks**: Local factual memory items learned from discussions.
  - **Workflows**: Sequenced action steps matching triggers (e.g. `☀️ Good Morning` or `🔒 Emergency Lockdown`).

---

## ⚙️ Android Security & Permissions Guide

Aurex operates under strict Android sandbox guidelines. On physical devices, users can enable capabilities inside the **System Service Panel** tab:

1. **Microphone (RECORD_AUDIO)**: Captures wake-word audio triggers.
2. **Accessibility Service**: Go to `Settings > Accessibility > Aurex` and toggle on to permit screen text scans and automated button clicks.
3. **Notification Interceptor**: Go to `Settings > Notifications > Notification Access > Aurex` and toggle on to read incoming active messages.
4. **Device Policy Admin**: Go to `Settings > Security > Device Admin Apps > Aurex` and tap activate to allow automated locking during locks or threat scenarios.
5. **Default Digital Assistant**: Go to `Settings > Apps > Default Apps > Digital Assistant app > Default assistant` and select Aurex.

---

## 📋 AI Intent Response Schema

Every user prompt processed by the Gemini engine replies in the following structure:

```json
{
  "thought": "The user wants me to turn on the flashlight and remember their name is Theo.",
  "reply": "Sure thing Theo! Turning your flashlight beacon on right now.",
  "actions": [
    {
      "type": "TTS",
      "param": "Activating flashlight beacon",
      "delayMs": 0
    },
    {
      "type": "FLASHLIGHT",
      "param": "on",
      "delayMs": 500
    }
  ],
  "memorySave": {
    "key": "user_name",
    "value": "Theo"
  }
}
```
