package com.riksdo.aistudio

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF151D32)
private val Accent = Color(0xFF8B7CFF)
private val Muted = Color(0xFF9AA6C2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RiksdoApp() }
    }
}

@Composable
private fun TextToVideoScreen(initialPrompt: String = "") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf(initialPrompt) }
    LaunchedEffect(initialPrompt) { if (initialPrompt.isNotBlank()) prompt = initialPrompt }
    var ratio by remember { mutableStateOf("16:9") }
    var duration by remember { mutableIntStateOf(5) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Describe a scene to create your first RIKSDO video.") }
    var videoPath by remember { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()

    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Accent)) {
        Scaffold(containerColor = Ink) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, null, tint = Accent, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("RIKSDO", color = Muted, fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                        Text("AI STUDIO", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Turn words into video.", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Create a video directly from your text prompt.", color = Muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("VIDEO PROMPT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        modifier = Modifier.fillMaxWidth().height(155.dp),
                        placeholder = { Text("Example: A flock of birds flying over a misty green forest at sunrise, cinematic camera movement…", color = Muted) },
                        shape = RoundedCornerShape(16.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ASPECT RATIO", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("16:9", "9:16", "1:1").forEach { value ->
                            FilterChip(selected = ratio == value, onClick = { ratio = value }, label = { Text(value) })
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("VIDEO DURATION", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 5, 8, 12).forEach { value ->
                            FilterChip(
                                selected = duration == value,
                                onClick = { duration = value },
                                label = { Text("$value sec") }
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        busy = true
                        videoPath = null
                        status = "Submitting your text-to-video request…"
                        scope.launch {
                            status = try {
                                val base = BuildConfig.API_BASE_URL.trimEnd('/')
                                val request = JSONObject()
                                    .put("prompt", prompt.trim())
                                    .put("aspectRatio", ratio)
                                    .put("durationSeconds", duration)
                                val accepted = requestJson("$base/api/v1/generations/text-to-video", request.toString())
                                val jobId = JSONObject(accepted).getString("job_id")
                                status = "Your video is queued. RIKSDO is preparing the generation…"
                                var completed = false
                                var finalStatusBody = ""
                                for (attempt in 0 until 240) {
                                    delay(3000)
                                    val response = getJson("$base/api/v1/generations/text-to-video/$jobId")
                                    val statusObject = JSONObject(response)
                                    val jobStatus = statusObject.optString("status", "unknown").lowercase()
                                    val stage = statusObject.optString("stage", "")
                                    finalStatusBody = response
                                    status = when {
                                        jobStatus == "queued" -> "Video job queued. Waiting for RIKSDO…"
                                        jobStatus == "running" && stage == "image_generation" -> "Step 1 of 2: RIKSDO is generating the starting image…"
                                        jobStatus == "running" && stage == "video_generation" -> "Step 2 of 2: RIKSDO is animating the generated image…"
                                        jobStatus == "running" || jobStatus == "processing" -> "RIKSDO is generating your video…"
                                        jobStatus == "completed" || jobStatus == "succeeded" -> "Video generation complete. Preparing your MP4…"
                                        jobStatus == "failed" -> throw IllegalStateException(statusObject.optString("error", "Video generation failed."))
                                        else -> "Video job status: $jobStatus"
                                    }
                                    if (jobStatus == "completed" || jobStatus == "succeeded") {
                                        completed = true
                                        break
                                    }
                                }
                                if (!completed) {
                                    throw IllegalStateException("The job is taking longer than expected. Its status can be checked again later.")
                                }
                                val resultObject = JSONObject(getJson("$base/api/v1/generations/text-to-video/$jobId/result"))
                                val encoded = resultObject.getString("video_base64")
                                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                                val file = File(context.cacheDir, "riksdo-${System.currentTimeMillis()}.mp4")
                                file.writeBytes(bytes)
                                withContext(Dispatchers.IO) {
                                    val values = ContentValues().apply {
                                        put(MediaStore.Video.Media.DISPLAY_NAME, "RIKSDO-${System.currentTimeMillis()}.mp4")
                                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/RIKSDO")
                                            put(MediaStore.Video.Media.IS_PENDING, 1)
                                        }
                                    }
                                    val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                                        ?: throw IllegalStateException("Could not create the MP4 in Gallery.")
                                    try {
                                        val output = context.contentResolver.openOutputStream(uri)
                                            ?: throw IllegalStateException("Could not open the Gallery video.")
                                        output.use { it.write(bytes) }
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                            val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                                            context.contentResolver.update(uri, ready, null, null)
                                        }
                                    } catch (error: Exception) {
                                        context.contentResolver.delete(uri, null, null)
                                        throw error
                                    }
                                }
                                val stats = context.getSharedPreferences("riksdo_creator_stats", android.content.Context.MODE_PRIVATE)
                                stats.edit()
                                    .putInt("completed_generations", stats.getInt("completed_generations", 0) + 1)
                                    .putInt("saved_videos", stats.getInt("saved_videos", 0) + 1)
                                    .putLong("total_video_seconds", stats.getLong("total_video_seconds", 0L) + duration)
                                    .apply()
                                videoPath = file.absolutePath
                                "Video generated and saved to Movies/RIKSDO."
                            } catch (error: Exception) {
                                Log.e("RIKSDO", "Text-to-video failed", error)
                                "Generation failed: ${error.message ?: "network error"}"
                            }
                            busy = false
                        }
                    },
                    enabled = prompt.isNotBlank() && !busy,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(9.dp))
                        Text("Generating…")
                    } else {
                        Icon(Icons.Default.AutoAwesome, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Generate Video", fontWeight = FontWeight.Bold)
                    }
                }
                Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("GENERATION STATUS", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                        Spacer(Modifier.height(7.dp))
                        Text(status, color = Color.White, fontSize = 13.sp)
                    }
                }
                videoPath?.let { path ->
                    AndroidView(
                        factory = { viewContext ->
                            VideoView(viewContext).apply {
                                tag = path
                                setVideoURI(Uri.fromFile(File(path)))
                                setOnPreparedListener { player -> player.isLooping = true; start() }
                            }
                        },
                        update = { view ->
                            if (view.tag != path) {
                                view.tag = path
                                view.setVideoURI(Uri.fromFile(File(path)))
                                view.setOnPreparedListener { player ->
                                    player.isLooping = true
                                    view.start()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(230.dp)
                    )
                }
                Text("Model: RIKSDO Text-to-Video", color = Muted, fontSize = 11.sp)
                Text("Backend: ${BuildConfig.API_BASE_URL}", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

private suspend fun requestJson(endpoint: String, body: String): String = withContext(Dispatchers.IO) {
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 20000
        connection.readTimeout = 120000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() } ?: "No response body"
        if (code !in 200..299) throw IllegalStateException("Backend HTTP $code: $response")
        response
    } finally {
        connection.disconnect()
    }
}

private suspend fun getJson(endpoint: String): String = withContext(Dispatchers.IO) {
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "GET"
        connection.connectTimeout = 20000
        connection.readTimeout = 60000
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() } ?: "No response body"
        if (code !in 200..299) throw IllegalStateException("Backend HTTP $code: $response")
        response
    } finally {
        connection.disconnect()
    }
}


@Composable
private fun RiksdoApp() {
    var selectedTab by remember { mutableStateOf("Create") }
    var selectedTemplate by remember { mutableStateOf("") }
    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Accent)) {
      Column(Modifier.fillMaxSize().background(Ink)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf("Social", "Create", "Creator Hub", "Script Studio", "Trends", "Analytics", "Planner", "Drafts", "Profile", "Library").forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = { Text(tab) }
                )
            }
        }
        when (selectedTab) {
            "Social" -> SocialHomeScreen()
            "Creator Hub" -> CreatorHubScreen(onUseTemplate = {
                selectedTemplate = it
                selectedTab = "Create"
            })
            "Script Studio" -> ScriptCaptionScreen(onUsePrompt = {
                selectedTemplate = it
                selectedTab = "Create"
            })
            "Trends" -> TrendDiscoveryScreen(onUsePrompt = {
                selectedTemplate = it
                selectedTab = "Create"
            })
            "Analytics" -> CreatorAnalyticsScreen()
            "Planner" -> ContentPlannerScreen()
            "Drafts" -> SavedDraftsScreen(onUsePrompt = {
                selectedTemplate = it
                selectedTab = "Create"
            })
            "Profile" -> CreatorProfileScreen()
            "Library" -> VideoLibraryScreen()
            else -> TextToVideoScreen(initialPrompt = selectedTemplate)
        }
      }
    }
}
