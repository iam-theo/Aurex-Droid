package com.example.aurex.ui

import android.app.Application
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.aurex.ai.AurexResponsePlan
import com.example.aurex.ai.GeminiClient
import com.example.aurex.data.*
import com.example.aurex.engine.ActionExecutor
import com.example.aurex.engine.WakeWordEngine
import com.example.aurex.service.AurexAccessibilityService
import com.example.aurex.service.AurexDeviceAdminReceiver
import com.example.aurex.service.AurexNotificationListener
import com.example.aurex.service.AurexVoiceService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class AssistantState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    EXECUTING_ACTIONS
}

data class PermissionStatus(
    val hasMicrophone: Boolean = false,
    val isAccessibilityActive: Boolean = false,
    val isNotificationListenerActive: Boolean = false,
    val isDeviceAdminActive: Boolean = false,
    val isDefaultAssistant: Boolean = false
)

class AurexViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val database = AurexDatabase.getDatabase(context)
    private val repository = AurexRepository(
        database.chatLogDao(),
        database.memoryItemDao(),
        database.workflowDao()
    )

    // Flow State Observers
    val chatLogs: StateFlow<List<ChatLog>> = repository.allLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryItem>> = repository.allMemory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val workflows: StateFlow<List<SavedWorkflow>> = repository.allWorkflows
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI Status States
    private val _assistantState = MutableStateFlow(AssistantState.IDLE)
    val assistantState: StateFlow<AssistantState> = _assistantState.asStateFlow()

    private val _currentExecutingStep = MutableStateFlow<ActionStep?>(null)
    val currentExecutingStep: StateFlow<ActionStep?> = _currentExecutingStep.asStateFlow()

    private val _currentThought = MutableStateFlow("")
    val currentThought: StateFlow<String> = _currentThought.asStateFlow()

    private val _wakeWordStatus = MutableStateFlow("Wake Word Engine: Offline")
    val wakeWordStatus: StateFlow<String> = _wakeWordStatus.asStateFlow()

    private val _isWakeWordActive = MutableStateFlow(false)
    val isWakeWordActive: StateFlow<Boolean> = _isWakeWordActive.asStateFlow()

    private val _permissionStatus = MutableStateFlow(PermissionStatus())
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    // Engines
    private var actionExecutor: ActionExecutor? = null
    private var commandSpeechRecognizer: SpeechRecognizer? = null

    init {
        // Initialize action executor with speaker completion handler
        actionExecutor = ActionExecutor(
            context,
            onStepStarted = { step ->
                _currentExecutingStep.value = step
                _assistantState.value = AssistantState.EXECUTING_ACTIONS
            },
            onStepCompleted = { step, success ->
                Log.d("AurexVM", "Completed step ${step.type}. Success: $success")
            }
        ).apply {
            setOnSpeakCompletedListener { utteranceId ->
                when (utteranceId) {
                    "AurexGreeting" -> {
                        startVoiceCommandListening()
                    }
                    "AurexReply" -> {
                        viewModelScope.launch {
                            if (_assistantState.value != AssistantState.EXECUTING_ACTIONS) {
                                completeInteraction()
                            }
                        }
                    }
                }
            }
        }

        // Setup background voice service callbacks
        AurexVoiceService.onWakeDetectedCallback = {
            onWakeWordDetected()
        }
        AurexVoiceService.onStatusChangedCallback = { status ->
            _wakeWordStatus.value = status
        }

        // Auto-detect service state on VM init
        _isWakeWordActive.value = AurexVoiceService.isServiceRunning()
        if (AurexVoiceService.isServiceRunning()) {
            _wakeWordStatus.value = "Wake Word Engine: Active"
        } else {
            _wakeWordStatus.value = "Wake Word Engine: Offline"
        }

        // Initialize default workflows if empty
        viewModelScope.launch {
            repository.populateDefaultWorkflowsIfEmpty()
            refreshPermissions()
        }
    }

    fun toggleWakeWordEngine() {
        if (_isWakeWordActive.value) {
            stopWakeWord()
        } else {
            startWakeWord()
        }
    }

    private fun startWakeWord() {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            _wakeWordStatus.value = "Record Audio Permission Required"
            return
        }

        try {
            val serviceIntent = Intent(context, AurexVoiceService::class.java)
            ContextCompat.startForegroundService(context, serviceIntent)
            _isWakeWordActive.value = true
            _wakeWordStatus.value = "Starting Voice Service..."
        } catch (e: Exception) {
            Log.e("AurexVM", "Failed to start background voice service: ", e)
            _wakeWordStatus.value = "Error starting Voice Service"
        }
    }

    private fun stopWakeWord() {
        try {
            val serviceIntent = Intent(context, AurexVoiceService::class.java)
            context.stopService(serviceIntent)
            _isWakeWordActive.value = false
            _wakeWordStatus.value = "Wake Word Engine: Offline"
        } catch (e: Exception) {
            Log.e("AurexVM", "Failed to stop background voice service: ", e)
        }
    }

    fun onWakeWordDetected() {
        viewModelScope.launch {
            _assistantState.value = AssistantState.LISTENING
            _wakeWordStatus.value = "Waking system up..."
            repository.addLog("aurex", "Wake-word triggered. Waking system up.")
            actionExecutor?.speak("Aurex online. Listening to your command, Master.", "AurexGreeting")
        }
    }

    private fun startVoiceCommandListening() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Main) {
            try {
                if (commandSpeechRecognizer != null) {
                    commandSpeechRecognizer?.destroy()
                }

                _assistantState.value = AssistantState.LISTENING
                _wakeWordStatus.value = "Listening to your command..."

                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                commandSpeechRecognizer = recognizer

                val recognizerIntent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                    putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }

                recognizer.setRecognitionListener(object : android.speech.RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        Log.d("AurexVM", "Ready for command speech")
                        _wakeWordStatus.value = "Aurex listening..."
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        _assistantState.value = AssistantState.THINKING
                    }

                    override fun onError(error: Int) {
                        Log.e("AurexVM", "Command recognition error: $error")
                        _assistantState.value = AssistantState.IDLE
                        _wakeWordStatus.value = "Speech input silent"
                        completeInteraction()
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            val userText = matches[0]
                            Log.d("AurexVM", "Voice Command heard: $userText")
                            _wakeWordStatus.value = "Heard: \"$userText\""
                            sendMessage(userText)
                        } else {
                            _assistantState.value = AssistantState.IDLE
                            _wakeWordStatus.value = "No speech detected"
                            completeInteraction()
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        if (!matches.isNullOrEmpty()) {
                            _wakeWordStatus.value = "Heard: \"${matches[0]}\"..."
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                recognizer.startListening(recognizerIntent)
            } catch (e: Exception) {
                Log.e("AurexVM", "Failed to start command recognition", e)
                _assistantState.value = AssistantState.IDLE
                completeInteraction()
            }
        }
    }

    private fun completeInteraction() {
        _assistantState.value = AssistantState.IDLE
        _currentExecutingStep.value = null
        if (_isWakeWordActive.value) {
            AurexVoiceService.activeInstance?.resumeWakeWord()
        }
    }

    fun refreshPermissions() {
        val hasMic = ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val isAccessibility = AurexAccessibilityService.isEnabled()
        val isNotification = AurexNotificationListener.isEnabled()
        
        val adminComponent = ComponentName(context, AurexDeviceAdminReceiver::class.java)
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val isAdmin = dpm.isAdminActive(adminComponent)

        // Simple default assistant app check
        val defaultAssist = checkIsDefaultAssistant()

        _permissionStatus.value = PermissionStatus(
            hasMicrophone = hasMic,
            isAccessibilityActive = isAccessibility,
            isNotificationListenerActive = isNotification,
            isDeviceAdminActive = isAdmin,
            isDefaultAssistant = defaultAssist
        )
    }

    private fun checkIsDefaultAssistant(): Boolean {
        return try {
            val assistSettings = Settings.Secure.getString(context.contentResolver, "assistant")
            Log.d("AurexVM", "Default assistant component name: $assistSettings")
            assistSettings != null && assistSettings.contains(context.packageName)
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Sends manual message from UI chat input and orchestrates AI interpretation.
     */
    fun sendMessage(userText: String) {
        if (userText.isBlank()) return

        viewModelScope.launch {
            // Log user message
            repository.addLog("user", userText)
            _assistantState.value = AssistantState.THINKING
            _currentThought.value = "Analyzing intent & compiling execution steps..."

            // Collect active memories, screen details, and logs as context
            val activeMemoriesText = memories.value.joinToString(", ") { "${it.key}: ${it.value}" }
            val activeNotificationsText = AurexNotificationListener.recentNotifications.joinToString(" | ") { 
                "[App: ${it.packageName}, ${it.title}: ${it.text}]"
            }.ifEmpty { "No active notifications" }

            val screenText = AurexAccessibilityService.getInstance()?.extractScreenText() ?: "Accessibility Service inactive"
            
            val recentLogsList = chatLogs.value.takeLast(6).map { "${it.sender.uppercase()}: ${it.message}" }

            // Ask Gemini to plan response plan
            val responsePlan: AurexResponsePlan = GeminiClient.planActions(
                userPrompt = userText,
                screenContext = screenText,
                recentLogs = recentLogsList,
                memories = activeMemoriesText,
                notifications = activeNotificationsText
            )

            _currentThought.value = responsePlan.thought

            // Maintain Memory If Required
            responsePlan.memorySave?.let { memory ->
                if (memory.key.isNotBlank() && memory.value.isNotBlank()) {
                    repository.saveMemory(memory.key, memory.value)
                }
            }

            // Execute Sequenced System Actions
            val plannedSteps = responsePlan.actions?.map { 
                ActionStep(type = it.type, param = it.param, delayMs = it.delayMs)
            } ?: emptyList()

            _assistantState.value = AssistantState.SPEAKING
            repository.addLog("aurex", responsePlan.reply)
            
            // Speak and save logs with the AurexReply ID to resume listening when done
            actionExecutor?.speak(responsePlan.reply, "AurexReply")

            if (plannedSteps.isNotEmpty()) {
                _assistantState.value = AssistantState.EXECUTING_ACTIONS
                actionExecutor?.executeSteps(plannedSteps)
            }

            // Complete the interaction and resume wake word
            completeInteraction()
        }
    }

    /**
     * Direct trigger for pre-saved multi-step workflows.
     */
    fun triggerWorkflow(workflow: SavedWorkflow) {
        viewModelScope.launch {
            _assistantState.value = AssistantState.EXECUTING_ACTIONS
            repository.addLog("user", "Executed workflow: ${workflow.name}")
            
            val steps = repository.jsonToSteps(workflow.stepsJson)
            if (steps.isNotEmpty()) {
                actionExecutor?.executeSteps(steps)
            } else {
                repository.addLog("aurex", "Failed to parse workflow steps JSON.")
            }
            
            _assistantState.value = AssistantState.IDLE
            _currentExecutingStep.value = null
        }
    }

    /**
     * Erases conversation chat log completely.
     */
    fun clearConversation() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    /**
     * Deletes user memory chunk by key.
     */
    fun deleteMemory(key: String) {
        viewModelScope.launch {
            repository.deleteMemory(key)
        }
    }

    /**
     * Adds custom workflow dynamically.
     */
    fun addCustomWorkflow(name: String, description: String, steps: List<ActionStep>) {
        viewModelScope.launch {
            repository.addWorkflow(name, description, steps)
        }
    }

    override fun onCleared() {
        super.onCleared()
        actionExecutor?.shutdown()
        commandSpeechRecognizer?.destroy()
        commandSpeechRecognizer = null
        AurexVoiceService.onWakeDetectedCallback = null
        AurexVoiceService.onStatusChangedCallback = null
    }
}
