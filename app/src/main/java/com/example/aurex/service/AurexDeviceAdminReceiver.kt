package com.example.aurex.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast

class AurexDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.d("AurexDeviceAdmin", "Device Admin Enabled")
        Toast.makeText(context, "Aurex Device Admin Enabled", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.d("AurexDeviceAdmin", "Device Admin Disabled")
        Toast.makeText(context, "Aurex Device Admin Disabled", Toast.LENGTH_SHORT).show()
    }
}
