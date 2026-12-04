package com.omnicode.ai

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val Bg = Color(0xFF0B1020)
private val Panel = Color(0xFF151D30)
private val Panel2 = Color(0xFF1D2940)
private val Accent = Color(0xFF9B8CFF)
private val Muted = Color(0xFFAAB6CC)
private val Green = Color(0xFF55D6A0)
private val Orange = Color(0xFFFFB86B)
private val Red = Color(0xFFFF7070)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { OmniCodeApp() }
    }
}

@Composable
private fun OmniCodeApp() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var projectUri by remember { mutableStateOf<Uri?>(null) }
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            projectUri = uri
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            secondary = Green,
            background = Bg,
            surface = Panel,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    val labels = listOf("Home", "Agent", "Files", "Runtime", "Settings")
                    val icons = listOf("⌂", "✦", "▤", "▣", "⚙")
                    labels.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Text(icons[index], fontSize = 19.sp) },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }
            }
        ) { padding ->
            when (selectedTab) {
                0 -> Dashboard(
                    modifier = Modifier.padding(padding),
                    projectUri = projectUri,
                    onChooseProject = { folderPicker.launch(null) },
                    onOpenAgent = { selectedTab = 1 },
                    onOpenRuntime = { selectedTab = 3 }
                )
                1 -> PlaceholderScreen(
                    "AI Agent",
                    "OpenCode Agent · Phase 4",
                    "The Ubuntu root filesystem installer is being added first. OpenCode will be connected after the Linux execution engine is integrated.",
                    Modifier.padding(padding)
                )
                2 -> PlaceholderScreen(
                    "Project Files",
                    projectUri?.lastPathSegment ?: "No project selected",
                    "Choose a project folder from Home. File browsing and safe project sync are planned for Phase 5.",
                    Modifier.padding(padding)
                )
                3 -> RuntimeScreen(Modifier.padding(padding))
                else -> ProviderSettingsScreen(
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}

@Composable
private fun Dashboard(
    modifier: Modifier = Modifier,
    projectUri: Uri?,
    onChooseProject: () -> Unit,
    onOpenAgent: () -> Unit,
    onOpenRuntime: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark()
                Column(Modifier.padding(start = 11.dp).weight(1f)) {
                    Text("OmniCode AI", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("Your mobile AI development workspace", color = Muted, fontSize = 11.sp)
                }
                StatusPill("PHASE 2A")
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(17.dp)) {
                    Text("WORKSPACE OVERVIEW", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("Build something great.", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Prepare your standalone Linux coding environment.", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(15.dp))
                    Button(
                        onClick = onOpenAgent,
                        colors = ButtonDefaults.buttonColors(containerColor = Accent),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open Agent Workspace", color = Color(0xFF101326), fontWeight = FontWeight.Bold) }
                }
            }
        }
        item {
            Text("SERVICES", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                ServiceCard("Ubuntu Root Filesystem", "Ubuntu 24.04.5 · ARM64", "Installer ready", "▣", true)
                ServiceCard("PRoot Engine", "Android-native Linux execution", "Phase 2B", "⌘", false)
                ServiceCard("OmniRoute", "Provider gateway", "Phase 3", "⇄", false)
                ServiceCard("OpenCode", "AI coding agent", "Phase 4", "✦", false)
            }
            OutlinedButton(onClick = onOpenRuntime, modifier = Modifier.fillMaxWidth()) {
                Text("Open Ubuntu Runtime Manager")
            }
        }
        item {
            Text("CURRENT PROJECT", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("📁", fontSize = 22.sp)
                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(if (projectUri == null) "No project selected" else "Project folder selected", fontWeight = FontWeight.SemiBold)
                            Text(projectUri?.lastPathSegment ?: "Select a folder to prepare your workspace", color = Muted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    OutlinedButton(onClick = onChooseProject, modifier = Modifier.fillMaxWidth()) {
                        Text(if (projectUri == null) "Choose Project Folder" else "Change Project Folder")
                    }
                    Text("Android folder access is saved when supported. File sync is a later milestone.", color = Muted, fontSize = 10.sp)
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun RuntimeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val workManager = remember { WorkManager.getInstance(context) }
    val scope = rememberCoroutineScope()
    var workInfo by remember { mutableStateOf<WorkInfo?>(null) }
    var installed by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var runtimeTestResult by remember { mutableStateOf<String?>(null) }
    var testingRuntime by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (isActive) {
            val infos = runCatching {
                withContext(Dispatchers.IO) {
                    workManager.getWorkInfosForUniqueWork(UbuntuRootfsWorker.UNIQUE_WORK).get()
                }
            }.getOrNull()
            workInfo = infos?.firstOrNull()
            installed = withContext(Dispatchers.IO) { UbuntuRootfsWorker.isInstalled(context) }
            delay(1000)
        }
    }

    val progress = workInfo?.progress?.getInt("progress", 0) ?: 0
    val stage = workInfo?.progress?.getString("stage") ?: ""
    val running = workInfo?.state == WorkInfo.State.RUNNING || workInfo?.state == WorkInfo.State.ENQUEUED
    val failedMessage = workInfo?.outputData?.getString("error")
    val isArm64 = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    var omniRouteRunning by remember { mutableStateOf(false) }
    var omniRouteMessage by remember { mutableStateOf("OmniRoute is stopped.") }

    LaunchedEffect(Unit) {
        while (isActive) {
            val prefs = context.getSharedPreferences(
                "omniroute_server_runtime",
                android.content.Context.MODE_PRIVATE
            )
            omniRouteRunning = prefs.getBoolean("running", false)
            omniRouteMessage = prefs.getString("message", "OmniRoute is stopped.")
                ?: "OmniRoute is stopped."
            delay(1000)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Ubuntu Runtime", fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("Embedded Linux · standalone mode · no Termux dependency", color = Muted, fontSize = 12.sp)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("UBUNTU 24.04.5", fontSize = 11.sp, color = Muted, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        StatusPill(if (installed) "ROOTFS READY" else if (running) "INSTALLING" else "NOT INSTALLED")
                    }
                    Text(if (installed) "Ubuntu root filesystem is installed" else "Install Ubuntu Base", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("ARM64 root filesystem from the official Ubuntu image server. Download is about 29 MB; extracted storage is larger.", color = Muted, fontSize = 12.sp)
                    if (running) {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("${progress}% · $stage", color = Accent, fontSize = 11.sp)
                    }
                    if (!isArm64) {
                        Text("This build requires an ARM64 (arm64-v8a) Android device.", color = Red, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            localError = null
                            val request = OneTimeWorkRequestBuilder<UbuntuRootfsWorker>()
                                .setConstraints(
                                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                                )
                                .addTag(UbuntuRootfsWorker.UNIQUE_WORK)
                                .build()
                            workManager.enqueueUniqueWork(
                                UbuntuRootfsWorker.UNIQUE_WORK,
                                ExistingWorkPolicy.KEEP,
                                request
                            )
                        },
                        enabled = !installed && !running && isArm64,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent)
                    ) {
                        Text(if (running) "Ubuntu setup running…" else if (installed) "Ubuntu Installed" else "Download & Install Ubuntu", color = Color(0xFF101326), fontWeight = FontWeight.Bold)
                    }
                    if (running) {
                        OutlinedButton(
                            onClick = { workManager.cancelUniqueWork(UbuntuRootfsWorker.UNIQUE_WORK) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Cancel installation") }
                    }
                    if (installed) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        File(context.filesDir, UbuntuRootfsWorker.ROOTFS_DIR).deleteRecursively()
                                    }
                                    installed = false
                                    workInfo = null
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Remove Ubuntu files") }
                    }
                    if (failedMessage != null) Text("Install failed: $failedMessage", color = Red, fontSize = 11.sp)
                    if (localError != null) Text(localError ?: "", color = Red, fontSize = 11.sp)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel2), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("LINUX ENGINE", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("PRoot engine integration · Phase 2B", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        "PRoot and its Android loader are included in the app source. Use Test Ubuntu Runtime to verify binary extraction and Ubuntu startup. Interactive terminal support is a later step.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                    Button(
    onClick = {
        scope.launch {
            testingRuntime = true
            runtimeTestResult = UbuntuRuntime.test(context)
            testingRuntime = false
        }
    },
    enabled = installed && !running && !testingRuntime && isArm64,
    modifier = Modifier.fillMaxWidth(),
    colors = ButtonDefaults.buttonColors(containerColor = Accent)
) {
    Text(if (testingRuntime) "Testing Ubuntu..." else "Test Ubuntu Runtime")
}

runtimeTestResult?.let {
    Text(
        it,
        color = if (it.contains("OMNICODE_PROOT_OK")) Green else Red,
        fontSize = 11.sp
    )
}
                    OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                        Text("Stop Ubuntu")
                    }
                }
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel2),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("OMNIROUTE MODEL ROUTER", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("OmniRoute ${BundledOmniRouteRuntime.VERSION}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    StatusPill(if (omniRouteRunning) "RUNNING" else "STOPPED")
                    Text(omniRouteMessage, color = Muted, fontSize = 12.sp)
                    Text("API: http://127.0.0.1:20128/v1", color = Muted, fontSize = 11.sp)
                    Text("Dashboard: http://127.0.0.1:20128/dashboard", color = Muted, fontSize = 11.sp)

                    Button(
                        onClick = {
                            val intent = Intent(context, OmniRouteServerService::class.java)
                                .setAction(OmniRouteServerService.ACTION_START)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                context.startForegroundService(intent)
                            } else {
                                context.startService(intent)
                            }
                        },
                        enabled = installed && !omniRouteRunning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Start OmniRoute")
                    }

                    OutlinedButton(
                        onClick = {
                            context.startService(
                                Intent(context, OmniRouteServerService::class.java)
                                    .setAction(OmniRouteServerService.ACTION_STOP)
                            )
                        },
                        enabled = omniRouteRunning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Stop OmniRoute")
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("http://127.0.0.1:20128/dashboard"))
                                )
                            }.onFailure {
                                omniRouteMessage = "Could not open Dashboard in browser."
                            }
                        },
                        enabled = omniRouteRunning,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open OmniRoute Dashboard")
                    }

                    if (!installed) {
                        Text("Install Ubuntu first.", color = Orange, fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Panel),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "OPENCODE AI AGENT",
                                color = Accent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "OpenCode ${BundledOpenCodeRuntime.VERSION}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        StatusPill("BUNDLED")
                    }

                    Text(
                        "OpenCode is included in the APK. It is extracted automatically into Ubuntu when the AI server starts. No separate download, Node.js or npm installation is required.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("DEVICE", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("ABI: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown"}", fontSize = 12.sp)
                    Text("Storage: app-private internal storage", color = Muted, fontSize = 11.sp)
                    Text("Rootfs source: cdimage.ubuntu.com", color = Muted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun ServiceCard(title: String, subtitle: String, status: String, glyph: String, ready: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(40.dp).background(Panel2, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Text(glyph, color = Accent, fontSize = 21.sp)
            }
            Column(Modifier.padding(start = 11.dp).weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Muted, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Box(Modifier.size(7.dp).background(if (ready) Green else Orange, CircleShape))
                Spacer(Modifier.height(4.dp))
                Text(status, color = Muted, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(title: String, subtitle: String, description: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(22.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("⌘", color = Accent, fontSize = 48.sp)
        Spacer(Modifier.height(16.dp))
        Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = Accent, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(description, color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun BrandMark() {
    Box(
        modifier = Modifier.size(42.dp).background(Accent.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) { Text("⌘", color = Accent, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun StatusPill(text: String) {
    Box(Modifier.background(Accent.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(text, color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
