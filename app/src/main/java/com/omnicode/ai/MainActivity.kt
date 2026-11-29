package com.omnicode.ai

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bg = Color(0xFF0B1020)
private val Panel = Color(0xFF151D30)
private val Panel2 = Color(0xFF1D2940)
private val Accent = Color(0xFF9B8CFF)
private val Muted = Color(0xFFAAB6CC)
private val Green = Color(0xFF55D6A0)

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
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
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
                    val labels = listOf("Home", "Agent", "Files", "Terminal", "Settings")
                    val icons = listOf("⌂", "✦", "▤", ">_", "⚙")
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
                    onOpenAgent = { selectedTab = 1 }
                )
                1 -> PlaceholderScreen(
                    "AI Agent",
                    "OpenCode Agent will be connected in Phase 4.",
                    "Agent runtime is not installed yet."
                , Modifier.padding(padding))
                2 -> PlaceholderScreen(
                    "Project Files",
                    projectUri?.lastPathSegment ?: "No project selected",
                    "Choose a project folder from the Home screen. File browsing arrives in Phase 5."
                , Modifier.padding(padding))
                3 -> PlaceholderScreen(
                    "Terminal",
                    "Embedded terminal is planned",
                    "PTY and shell integration will be added after the Runtime milestone."
                , Modifier.padding(padding))
                else -> PlaceholderScreen(
                    "Settings",
                    "OmniCode AI · v0.1.0",
                    "Runtime, Provider and security settings will appear in upcoming phases."
                , Modifier.padding(padding))
            }
        }
    }
}

@Composable
private fun Dashboard(
    modifier: Modifier = Modifier,
    projectUri: Uri?,
    onChooseProject: () -> Unit,
    onOpenAgent: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(42.dp).background(Accent.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) { Text("⌘", color = Accent, fontSize = 25.sp, fontWeight = FontWeight.Bold) }
                Column(Modifier.padding(start = 11.dp).weight(1f)) {
                    Text("OmniCode AI", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text("Your mobile AI development workspace", color = Muted, fontSize = 11.sp)
                }
                StatusPill("PHASE 1")
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(17.dp)) {
                    Text("WORKSPACE OVERVIEW", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("Build something great.", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Your AI coding environment starts here.", color = Muted, fontSize = 13.sp)
                    Spacer(Modifier.height(15.dp))
                    Button(
                        onClick = onOpenAgent,
                        colors = ButtonDefaults.buttonColors(containerColor = Accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Agent Workspace", color = Color(0xFF101326), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Text("SERVICES", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                ServiceCard("OmniRoute", "Provider gateway", "Not installed", "⇄", false)
                ServiceCard("OpenCode", "AI coding agent", "Not installed", "✦", false)
                ServiceCard("Ubuntu Runtime", "Embedded ARM64 environment", "Planned · Phase 2", "▣", false)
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
                    Text("Folder permission is saved by Android when supported. File sync will be implemented in a later phase.", color = Muted, fontSize = 10.sp)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Panel2), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(15.dp)) {
                    Text("NEXT MILESTONE", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    Text("Embedded Ubuntu ARM64 Runtime", fontWeight = FontWeight.Bold)
                    Text("The next phase adds the downloadable runtime bootstrap and health checks.", color = Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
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
            Box(
                modifier = Modifier.size(40.dp).background(Panel2, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { Text(glyph, color = Accent, fontSize = 21.sp) }
            Column(Modifier.padding(start = 11.dp).weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Muted, fontSize = 11.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Box(Modifier.size(7.dp).background(if (ready) Green else Color(0xFFFFB86B), CircleShape))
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
private fun StatusPill(text: String) {
    Box(
        modifier = Modifier.background(Accent.copy(alpha = 0.15f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text, color = Accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}
