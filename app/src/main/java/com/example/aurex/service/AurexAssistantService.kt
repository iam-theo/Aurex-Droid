package com.example.aurex.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.util.Log

class AurexAssistantService : VoiceInteractionService() {
    override fun onCreate() {
        super.onCreate()
        Log.d("AurexAssistantService", "Aurex system voice interaction service created")
    }
}

class AurexAssistantSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return AurexAssistantSession(this)
    }
}

class AurexAssistantSession(context: Context) : VoiceInteractionSession(context) {
    override fun onCreate() {
        super.onCreate()
        Log.d("AurexAssistantSession", "Voice interaction session created")
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        Log.d("AurexAssistantSession", "Voice session onShow triggered")
        
        // Launch Aurex Main Activity with ASSIST flag
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("voice_assist_trigger", true)
        }
        if (intent != null) {
            context.startActivity(intent)
        }
        finish()
    }
}
