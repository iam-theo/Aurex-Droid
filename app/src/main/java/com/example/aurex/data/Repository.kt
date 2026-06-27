package com.example.aurex.data

import kotlinx.coroutines.flow.Flow
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

data class ActionStep(
    val type: String,    // "WIFI", "FLASHLIGHT", "OPEN_APP", "TTS", "BRIGHTNESS", "LOCK_SCREEN", "SCROLL_UP", "SCROLL_DOWN", "CLICK_TEXT", "TEXT_INPUT", "WAIT"
    val param: String,   // parameter for the action (e.g. "on", "off", app package name, text content, etc.)
    val delayMs: Long = 0
)

class AurexRepository(
    private val chatLogDao: ChatLogDao,
    private val memoryItemDao: MemoryItemDao,
    private val workflowDao: WorkflowDao
) {
    val allLogs: Flow<List<ChatLog>> = chatLogDao.getAllLogs()
    val allMemory: Flow<List<MemoryItem>> = memoryItemDao.getAllMemory()
    val allWorkflows: Flow<List<SavedWorkflow>> = workflowDao.getAllWorkflowsFlow()

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val stepListType = Types.newParameterizedType(List::class.java, ActionStep::class.java)
    private val stepListAdapter = moshi.adapter<List<ActionStep>>(stepListType)

    fun stepsToJson(steps: List<ActionStep>): String {
        return stepListAdapter.toJson(steps)
    }

    fun jsonToSteps(json: String): List<ActionStep> {
        return try {
            stepListAdapter.fromJson(json) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun addLog(sender: String, message: String) {
        chatLogDao.insertLog(ChatLog(sender = sender, message = message))
    }

    suspend fun clearLogs() {
        chatLogDao.clearLogs()
    }

    suspend fun saveMemory(key: String, value: String, category: String = "general") {
        memoryItemDao.insertMemory(MemoryItem(key = key, value = value, category = category))
    }

    suspend fun getMemoryValue(key: String): String? {
        return memoryItemDao.getMemoryByKey(key)?.value
    }

    suspend fun deleteMemory(key: String) {
        memoryItemDao.deleteMemoryByKey(key)
    }

    suspend fun addWorkflow(name: String, description: String, steps: List<ActionStep>, wakeWordTrigger: String? = null) {
        val stepsJson = stepsToJson(steps)
        workflowDao.insertWorkflow(
            SavedWorkflow(
                name = name,
                description = description,
                stepsJson = stepsJson,
                wakeWordTrigger = wakeWordTrigger
            )
        )
    }

    suspend fun deleteWorkflow(id: Int) {
        workflowDao.deleteWorkflowById(id)
    }

    suspend fun getWorkflowsList(): List<SavedWorkflow> {
        return workflowDao.getAllWorkflows()
    }

    suspend fun populateDefaultWorkflowsIfEmpty() {
        val currentList = workflowDao.getAllWorkflows()
        if (currentList.isEmpty()) {
            // Good Morning Workflow
            addWorkflow(
                name = "☀️ Good Morning",
                description = "Wakes you up, announces the start, turns on Wi-Fi, and opens Chrome.",
                steps = listOf(
                    ActionStep("TTS", "Good morning! Initializing your device system workflow now."),
                    ActionStep("WIFI", "on", 1000),
                    ActionStep("BRIGHTNESS", "200", 500),
                    ActionStep("OPEN_APP", "com.android.chrome", 2000),
                    ActionStep("TTS", "Chrome opened successfully. Wifi is connected. Have a nice day!")
                ),
                wakeWordTrigger = "morning routine"
            )

            // Threat/Security Lockdown Workflow
            addWorkflow(
                name = "🔒 Emergency Lockdown",
                description = "Instantly disables Wi-Fi, dims screen brightness, announces security, and locks device screen.",
                steps = listOf(
                    ActionStep("TTS", "Critical override. Initiating device lockdown security protocols!"),
                    ActionStep("WIFI", "off", 1000),
                    ActionStep("BRIGHTNESS", "10", 500),
                    ActionStep("FLASHLIGHT", "off", 500),
                    ActionStep("LOCK_SCREEN", "", 1000),
                    ActionStep("TTS", "Device secure. Intrusions locked.")
                ),
                wakeWordTrigger = "lockdown"
            )

            // Cyber Torch Workflow
            addWorkflow(
                name = "🔦 Cyber Torch",
                description = "Flashes the flashlight twice as an emergency beacon.",
                steps = listOf(
                    ActionStep("TTS", "Activating beacon mode."),
                    ActionStep("FLASHLIGHT", "on", 500),
                    ActionStep("FLASHLIGHT", "off", 500),
                    ActionStep("FLASHLIGHT", "on", 500),
                    ActionStep("FLASHLIGHT", "off", 100)
                ),
                wakeWordTrigger = "torch beam"
            )
        }
    }
}
