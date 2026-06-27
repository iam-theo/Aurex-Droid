package com.example

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.aurex.ui.AurexViewModel
import com.example.aurex.ui.DashboardScreen
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    
    private var activeViewModel: AurexViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        // Request microphone permission for voice activation continuous listening
        requestMicrophonePermission()

        setContent {
            MyApplicationTheme {
                val viewModel: AurexViewModel = viewModel()
                activeViewModel = viewModel
                
                // Handle voice assist trigger if passed in intent
                LaunchedEffect(intent) {
                    handleVoiceAssistIntent(intent, viewModel)
                }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    DashboardScreen(
                        viewModel = viewModel,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        activeViewModel?.let { viewModel ->
            handleVoiceAssistIntent(intent, viewModel)
        }
    }

    private fun handleVoiceAssistIntent(intent: Intent?, viewModel: AurexViewModel) {
        if (intent != null && intent.getBooleanExtra("voice_assist_trigger", false)) {
            Log.d("MainActivity", "Voice assist trigger intent received!")
            intent.removeExtra("voice_assist_trigger")
            viewModel.onWakeWordDetected()
        }
    }

    override fun onResume() {
        super.onResume()
        // Refresh permissions status automatically on returning from settings
        activeViewModel?.refreshPermissions()
    }

    private fun requestMicrophonePermission() {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(android.Manifest.permission.RECORD_AUDIO),
                101
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            activeViewModel?.refreshPermissions()
        }
    }
}
