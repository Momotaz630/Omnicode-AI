package com.omnicode.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun UbuntuTerminalPanel(installed: Boolean, installing: Boolean) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    var session by remember { mutableStateOf<UbuntuTerminalSession?>(null) }
    var command by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("Ubuntu terminal is stopped.") }
    var ready by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }

    fun append(line: String) {
        output = (output + "\n" + line).takeLast(12000)
    }

    DisposableEffect(session) {
        val activeSession = session
        onDispose {
            activeSession?.stop()
        }
    }

    LaunchedEffect(session) {
        val activeSession = session ?: return@LaunchedEffect
        ready = false

        try {
            while (true) {
                val line = activeSession.readLine() ?: break

                when (line) {
                    UbuntuTerminalSession.READY_MARKER -> {
                        ready = true
                        append("Ubuntu shell ready.")
                    }
                    UbuntuTerminalSession.PROMPT_MARKER -> {
                        if (!ready) {
                            ready = true
                            append("Ubuntu shell ready.")
                        }
                        append("root@omnicode:~#")
                    }
                    else -> append(line)
                }
            }
        } catch (e: Exception) {
            append("Terminal error: ${e.message}")
        }

        if (!activeSession.isAlive()) {
            val code = runCatching { activeSession.exitCode() }.getOrNull()
            if (code != null) append("Process exit code: $code")
        }

        ready = false
        if (session === activeSession) {
            session = null
            append("Ubuntu shell stopped.")
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF101827)
        )
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("UBUNTU TERMINAL", color = Color(0xFF9B8CFF), fontSize = 12.sp)

            Text(
                if (ready) "CONNECTED · Ubuntu 24.04.5"
                else if (starting) "STARTING..."
                else "DISCONNECTED",
                color = if (ready) Color(0xFF55D6A0) else Color.LightGray
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            starting = true
                            try {
                                session = UbuntuTerminalSession.start(context)
                            } catch (e: Exception) {
                                append("START ERROR: ${e.message}")
                            } finally {
                                starting = false
                            }
                        }
                    },
                    enabled = installed && !installing && session == null && !starting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF9B8CFF)
                    )
                ) {
                    Text("Start")
                }

                Button(
                    onClick = {
                        session?.stop()
                        session = null
                        ready = false
                    },
                    enabled = session != null
                ) {
                    Text("Stop")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 300.dp)
                    .background(Color(0xFF080D16))
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                Text(
                    output,
                    color = Color(0xFF55D6A0),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }

            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = ready,
                singleLine = true,
                label = { Text("Linux command") }
            )

            Button(
                onClick = {
                    val current = command.trim()
                    if (current.isNotEmpty()) {
                        scope.launch {
                            try {
                                append("$ $current")
                                session?.sendCommand(current)
                                command = ""
                            } catch (e: Exception) {
                                append("SEND ERROR: ${e.message}")
                            }
                        }
                    }
                },
                enabled = ready && command.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Run Command")
            }
        }
    }
}
