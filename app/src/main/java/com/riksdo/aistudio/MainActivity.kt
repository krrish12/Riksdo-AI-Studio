package com.riksdo.aistudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF151D32)
private val Accent = Color(0xFF8B7CFF)
private val Muted = Color(0xFF9AA6C2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudioScreen() }
    }
}

@Composable
private fun StudioScreen() {
    var prompt by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Text to Image") }
    var ratio by remember { mutableStateOf("16:9") }
    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Accent)) {
        Scaffold(containerColor = Ink) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Accent, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("RIKSDO", color = Muted, fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                        Text("AI STUDIO", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
                Spacer(Modifier.height(30.dp))
                Text("Create beyond imagination.", fontSize = 29.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Turn an idea into cinematic visuals and motion.", color = Muted)
                Spacer(Modifier.height(24.dp))
                Text("CREATE MODE", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeTile("Text to Image", Icons.Default.Photo, mode == "Text to Image", Modifier.weight(1f)) { mode = "Text to Image" }
                    ModeTile("Image to Video", Icons.Default.Movie, mode == "Image to Video", Modifier.weight(1f)) { mode = "Image to Video" }
                }
                Spacer(Modifier.height(22.dp))
                Text("YOUR PROMPT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = prompt, onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth().height(145.dp),
                    placeholder = { Text("Describe your cinematic scene…", color = Muted) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Accent, unfocusedBorderColor = Color(0xFF303B58),
                        focusedContainerColor = Panel, unfocusedContainerColor = Panel
                    )
                )
                Spacer(Modifier.height(18.dp))
                Text("ASPECT RATIO", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("16:9", "9:16", "1:1").forEach {
                        FilterChip(selected = ratio == it, onClick = { ratio = it }, label = { Text(it) })
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = {}, enabled = prompt.isNotBlank(), modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Default.AutoAwesome, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create with AI", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Text("Generation API will be connected in the next milestone.", color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun ModeTile(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.height(84.dp), shape = RoundedCornerShape(15.dp),
        color = if (selected) Accent.copy(alpha = .18f) else Panel,
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, Accent) else null) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = if (selected) Accent else Muted)
            Spacer(Modifier.height(7.dp))
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
