package com.riksdo.aistudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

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
    var imageUrl by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Text to Image") }
    var ratio by remember { mutableStateOf("16:9") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("Connect a deployed backend to begin.") }
    val scroll = rememberScrollState()
    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Accent)) {
        Scaffold(containerColor = Ink) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Accent, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("RIKSDO", color = Muted, fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                        Text("AI STUDIO", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text("Create beyond imagination.", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("Write a scene, then create an image or animate an image.", color = Muted)
                Spacer(Modifier.height(22.dp))
                Text("CREATE MODE", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeTile("Text to Image", Icons.Default.Photo, mode == "Text to Image", Modifier.weight(1f)) { mode = "Text to Image" }
                    ModeTile("Image to Video", Icons.Default.Movie, mode == "Image to Video", Modifier.weight(1f)) { mode = "Image to Video" }
                }
                Spacer(Modifier.height(20.dp))
                Text("YOUR PROMPT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.fillMaxWidth().height(135.dp),
                    placeholder = { Text("Describe your cinematic scene…", color = Muted) }, shape = RoundedCornerShape(16.dp))
                if (mode == "Image to Video") {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(value = imageUrl, onValueChange = { imageUrl = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Source image URL") }, placeholder = { Text("https://…") }, singleLine = true)
                }
                Spacer(Modifier.height(16.dp))
                Text("ASPECT RATIO", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("16:9", "9:16", "1:1").forEach { FilterChip(selected = ratio == it, onClick = { ratio = it }, label = { Text(it) }) }
                }
                Spacer(Modifier.height(18.dp))
                Button(onClick = {
                    busy = true
                    result = "Sending request…"
                    kotlinx.coroutines.MainScope().launch {
                        val path = if (mode == "Text to Image") "/api/v1/generations/images" else "/api/v1/generations/videos"
                        val payload = if (mode == "Text to Image")
                            """{"prompt":${json(prompt)},"aspectRatio":"$ratio"}"""
                        else """{"prompt":${json(prompt)},"imageUrl":${json(imageUrl)},"aspectRatio":"$ratio","durationSeconds":5}"""
                        result = try { postJson(BuildConfig.API_BASE_URL.trimEnd('/') + path, payload) }
                        catch (e: Exception) { "Request failed: ${e.message ?: "network error"}" }
                        busy = false
                    }
                }, enabled = prompt.isNotBlank() && !busy && (mode != "Image to Video" || imageUrl.startsWith("https://")),
                    modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(15.dp)) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else { Icon(Icons.Default.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("Create with AI", fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(14.dp))
                Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("GENERATION STATUS", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(result, color = Color.White, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Backend: ${BuildConfig.API_BASE_URL}", color = Muted, fontSize = 10.sp)
                Text("Model inference remains disabled until a verified model runtime is connected.", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

private fun json(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

private suspend fun postJson(endpoint: String, body: String): String = withContext(Dispatchers.IO) {
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() } ?: "No response body"
        "HTTP $code\n$response"
    } finally { connection.disconnect() }
}

@Composable
private fun ModeTile(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.height(84.dp), shape = RoundedCornerShape(15.dp),
        color = if (selected) Accent.copy(alpha = .18f) else Panel,
        border = if (selected) BorderStroke(1.dp, Accent) else null) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = if (selected) Accent else Muted)
            Spacer(Modifier.height(7.dp))
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}