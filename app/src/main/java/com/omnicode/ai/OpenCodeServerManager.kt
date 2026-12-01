package com.omnicode.ai

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object OpenCodeServerManager {

    private const val PREFS = "opencode_server_runtime"

    fun start(context: Context) {
        val appContext = context.applicationContext

        val intent = Intent(
            appContext,
            OpenCodeServerService::class.java
        ).setAction(OpenCodeServerService.ACTION_START)

        ContextCompat.startForegroundService(
            appContext,
            intent
        )
    }

    fun stop(context: Context) {
        val appContext = context.applicationContext

        val intent = Intent(
            appContext,
            OpenCodeServerService::class.java
        ).setAction(OpenCodeServerService.ACTION_STOP)

        appContext.startService(intent)
    }

    fun isRunning(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean("running", false)
    }

    fun lastMessage(context: Context): String {
        return context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("message", "Server status unavailable")
            ?: "Server status unavailable"
    }
}
