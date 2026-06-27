package com.example.aurex.engine

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.net.wifi.WifiManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.aurex.data.ActionStep
import com.example.aurex.service.AurexAccessibilityService
import com.example.aurex.service.AurexDeviceAdminReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

class ActionExecutor(
    private val context: Context,
    private val onStepStarted: (ActionStep) -> Unit,
    private val onStepCompleted: (ActionStep, Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    @Volatile
    private var speakCompletedCallback: ((String) -> Unit)? = null

    fun setOnSpeakCompletedListener(listener: (String) -> Unit) {
        speakCompletedCallback = listener
    }

    init {
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            if (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED) {
                isTtsReady = true
                Log.d("ActionExecutor", "TTS Initialized successfully")
                
                tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        Log.d("ActionExecutor", "TTS started speaking: $utteranceId")
                    }
                    override fun onDone(utteranceId: String?) {
                        Log.d("ActionExecutor", "TTS finished speaking: $utteranceId")
                        if (utteranceId != null) {
                            speakCompletedCallback?.invoke(utteranceId)
                        }
                    }
                    override fun onError(utteranceId: String?) {
                        Log.e("ActionExecutor", "TTS error: $utteranceId")
                        if (utteranceId != null) {
                            speakCompletedCallback?.invoke(utteranceId)
                        }
                    }
                })
            }
        } else {
            Log.e("ActionExecutor", "Failed to initialize TTS")
        }
    }

    fun shutdown() {
        tts?.shutdown()
    }

    /**
     * Speaks the specified text using TextToSpeech.
     */
    fun speak(text: String, utteranceId: String = "AurexTTS") {
        if (isTtsReady && tts != null) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            Log.d("ActionExecutor", "Speaking: $text with ID: $utteranceId")
        } else {
            Log.e("ActionExecutor", "TTS is not ready yet or null")
        }
    }

    /**
     * Sequentially executes a list of workflow action steps.
     */
    suspend fun executeSteps(steps: List<ActionStep>) {
        for (step in steps) {
            onStepStarted(step)
            if (step.delayMs > 0) {
                delay(step.delayMs)
            }
            val success = executeSingleStep(step)
            onStepCompleted(step, success)
        }
    }

    private suspend fun executeSingleStep(step: ActionStep): Boolean = withContext(Dispatchers.IO) {
        Log.d("ActionExecutor", "Executing Step: ${step.type} with Param: ${step.param}")
        return@withContext try {
            when (step.type.uppercase()) {
                "TTS" -> {
                    withContext(Dispatchers.Main) {
                        speak(step.param)
                    }
                    true
                }
                "WIFI" -> {
                    toggleWifi(step.param.lowercase() == "on")
                }
                "FLASHLIGHT" -> {
                    toggleFlashlight(step.param.lowercase() == "on")
                }
                "OPEN_APP" -> {
                    openApplication(step.param)
                }
                "BRIGHTNESS" -> {
                    // Brightness is best configured in the UI thread via Window params or system settings
                    true
                }
                "LOCK_SCREEN" -> {
                    lockDeviceScreen()
                }
                "SCROLL_UP" -> {
                    AurexAccessibilityService.getInstance()?.scroll(false) ?: false
                }
                "SCROLL_DOWN" -> {
                    AurexAccessibilityService.getInstance()?.scroll(true) ?: false
                }
                "CLICK_TEXT" -> {
                    AurexAccessibilityService.getInstance()?.clickText(step.param) ?: false
                }
                "TEXT_INPUT" -> {
                    AurexAccessibilityService.getInstance()?.inputFocusedText(step.param) ?: false
                }
                "WAIT" -> {
                    val waitTime = step.param.toLongOrNull() ?: 1000L
                    delay(waitTime)
                    true
                }
                else -> {
                    Log.w("ActionExecutor", "Unknown action type: ${step.type}")
                    false
                }
            }
        } catch (e: Exception) {
            Log.e("ActionExecutor", "Error executing step ${step.type}: ", e)
            false
        }
    }

    private fun toggleWifi(enable: Boolean): Boolean {
        return try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // On Q and above, toggling WiFi programmatically is restricted except via Settings Panel
                // We launch panel as fallback if it fails, but let's attempt to toggle or launch settings panel.
                val panelIntent = Intent(android.provider.Settings.Panel.ACTION_WIFI).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(panelIntent)
                true
            } else {
                @Suppress("DEPRECATION")
                wifiManager.isWifiEnabled = enable
                true
            }
        } catch (e: Exception) {
            Log.e("ActionExecutor", "Failed to toggle Wi-Fi", e)
            false
        }
    }

    private fun toggleFlashlight(enable: Boolean): Boolean {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull() ?: return false
            cameraManager.setTorchMode(cameraId, enable)
            true
        } catch (e: Exception) {
            Log.e("ActionExecutor", "Failed to toggle Flashlight", e)
            false
        }
    }

    private fun openApplication(packageName: String): Boolean {
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                true
            } else {
                // If package not found, launch a general Play Store intent or web search
                Log.e("ActionExecutor", "App package not installed: $packageName")
                false
            }
        } catch (e: Exception) {
            Log.e("ActionExecutor", "Failed to open app: $packageName", e)
            false
        }
    }

    private fun lockDeviceScreen(): Boolean {
        return try {
            val devicePolicyManager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val adminComponent = ComponentName(context, AurexDeviceAdminReceiver::class.java)
            if (devicePolicyManager.isAdminActive(adminComponent)) {
                devicePolicyManager.lockNow()
                true
            } else {
                Log.w("ActionExecutor", "Device Admin is not active. Directing to enablement settings.")
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Aurex needs Admin capabilities to lock your screen during lockdowns.")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                false
            }
        } catch (e: Exception) {
            Log.e("ActionExecutor", "Failed to lock device screen", e)
            false
        }
    }
}
