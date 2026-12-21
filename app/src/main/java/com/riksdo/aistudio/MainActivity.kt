package com.riksdo.aistudio

import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Build
import android.content.ContentValues
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import java.net.SocketTimeoutException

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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("Text to Image") }
    var ratio by remember { mutableStateOf("16:9") }
    var imageBase64 by remember { mutableStateOf<String?>(null) }
    var imageName by remember { mutableStateOf("") }
    var videoPath by remember { mutableStateOf<String?>(null) }
    var imagePreview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("Choose a mode and connect your trained RIKSDO model.") }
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
                Text("Generate with your own RIKSDO model runtime.", color = Muted)
                Spacer(Modifier.height(22.dp))
                Text("CREATE MODE", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeTile("Text to Image", Icons.Default.Photo, mode == "Text to Image", Modifier.weight(1f)) {
                        mode = "Text to Image"; videoPath = null
                    }
                    ModeTile("Image to Video", Icons.Default.Movie, mode == "Image to Video", Modifier.weight(1f)) {
                        mode = "Image to Video"; videoPath = null
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(if (mode == "Image to Video") "MOTION PROMPT" else "IMAGE PROMPT", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = prompt, onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth().height(135.dp),
                    placeholder = { Text(if (mode == "Image to Video") "Describe movement and camera motion…" else "Describe your cinematic scene…", color = Muted) },
                    shape = RoundedCornerShape(16.dp)
                )
                if (mode == "Image to Video") {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (imageBase64.isNullOrBlank()) "Generate an image first. RIKSDO will use it automatically here."
                        else "Ready: your latest generated image will be animated automatically.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text("ASPECT RATIO", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("16:9", "9:16", "1:1").forEach {
                        FilterChip(selected = ratio == it, onClick = { ratio = it }, label = { Text(it) })
                    }
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        busy = true
                        videoPath = null
                        imagePreview = null
                        result = "Sending image and prompt to RIKSDO…"
                        scope.launch {
                            result = try {
                                val isVideo = mode == "Image to Video"
                                val endpoint = BuildConfig.API_BASE_URL.trimEnd('/') +
                                    if (isVideo) "/api/v1/generations/videos" else "/api/v1/generations/images"
                                val payloadObject = JSONObject().put("prompt", prompt)
                                if (isVideo) payloadObject.put("imageBase64", imageBase64).put("aspectRatio", ratio)
                                else payloadObject.put("aspectRatio", ratio)
                                Log.i("RIKSDO", "Submitting generation mode=${if (isVideo) "video" else "image"} endpoint=$endpoint")
                                val response = postJson(endpoint, payloadObject.toString())
                                val split = response.indexOf('\n')
                                val status = response.substring(0, split).trim().toIntOrNull() ?: 0
                                var body = if (split >= 0) response.substring(split + 1) else response
                                if (status !in 200..299) {
                                    "RIKSDO request failed (HTTP " + status + "): " + body
                                } else if (isVideo) {
                                    val jobId = JSONObject(body).getString("job_id")
                                    Log.i("RIKSDO", "Video job accepted jobId=$jobId")
                                    var jobStatus = "queued"
                                    var completed = false
                                    for (attempt in 0 until 240) {
                                        delay(3000)
                                        val statusResponse = getJson(
                                            BuildConfig.API_BASE_URL.trimEnd('/') +
                                                "/api/v1/generations/videos/" + jobId
                                        )
                                        val statusSplit = statusResponse.indexOf('\n')
                                        val statusCode = statusResponse.substring(0, statusSplit).trim().toIntOrNull() ?: 0
                                        val statusBody = if (statusSplit >= 0) statusResponse.substring(statusSplit + 1) else statusResponse
                                        if (statusCode !in 200..299) {
                                            throw IllegalStateException("Video status check failed (HTTP " + statusCode + "): " + statusBody)
                                        }
                                        jobStatus = JSONObject(statusBody).getString("status")
                                        Log.i("RIKSDO", "Video job status jobId=$jobId status=$jobStatus")
                                        result = when (jobStatus) {
                                            "queued" -> "Video job queued. Waiting for RIKSDO…"
                                            "running" -> "RIKSDO is generating your video. This can take several minutes…"
                                            "completed" -> "Video generated. Preparing your download…"
                                            else -> "Video job status: " + jobStatus
                                        }
                                        if (jobStatus == "completed") {
                                            completed = true
                                            break
                                        }
                                        if (jobStatus == "failed") {
                                            throw IllegalStateException(JSONObject(statusBody).optString("error", "Video generation failed"))
                                        }
                                    }
                                    if (!completed) {
                                        throw IllegalStateException("Video generation is still running. Try checking again later.")
                                    }
                                    val resultResponse = getJson(
                                        BuildConfig.API_BASE_URL.trimEnd('/') +
                                            "/api/v1/generations/videos/" + jobId + "/result"
                                    )
                                    val resultSplit = resultResponse.indexOf('\n')
                                    val resultCode = resultResponse.substring(0, resultSplit).trim().toIntOrNull() ?: 0
                                    body = if (resultSplit >= 0) resultResponse.substring(resultSplit + 1) else resultResponse
                                    if (resultCode !in 200..299) {
                                        throw IllegalStateException("Video download failed (HTTP " + resultCode + "): " + body)
                                    }
                                    val encoded = JSONObject(body).getString("video_base64")
                                    val videoBytes = Base64.decode(encoded, Base64.DEFAULT)
                                    val file = File(context.cacheDir, "riksdo-" + System.currentTimeMillis() + ".mp4")
                                    file.writeBytes(videoBytes)
                                    videoPath = file.absolutePath
                                    val savedUri = withContext(Dispatchers.IO) {
                                        val values = ContentValues().apply {
                                            put(MediaStore.Video.Media.DISPLAY_NAME, "RIKSDO-" + System.currentTimeMillis() + ".mp4")
                                            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/RIKSDO")
                                                put(MediaStore.Video.Media.IS_PENDING, 1)
                                            }
                                        }
                                        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                                            ?: throw IllegalStateException("Could not create video in Gallery")
                                        try {
                                            val output = context.contentResolver.openOutputStream(uri)
                                                ?: throw IllegalStateException("Could not open Gallery video")
                                            output.use { it.write(videoBytes) }
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                val complete = ContentValues().apply {
                                                    put(MediaStore.Video.Media.IS_PENDING, 0)
                                                }
                                                context.contentResolver.update(uri, complete, null, null)
                                            }
                                            uri
                                        } catch (e: Exception) {
                                            context.contentResolver.delete(uri, null, null)
                                            throw e
                                        }
                                    }
                                    "Video generated and saved to Movies/RIKSDO. Preview below."
                                } else {
                                    val encoded = JSONObject(body).getString("image_base64")
                                    val bytes = Base64.decode(encoded, Base64.DEFAULT)
                                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                        ?: throw IllegalStateException("RIKSDO returned an unreadable image")
                                    imagePreview = bitmap
                                    imageBase64 = encoded
                                    imageName = "Generated by RIKSDO"
                                    "Image generated by RIKSDO. You can switch to Image to Video to animate it."
                                }
                            } catch (e: Exception) {
                                Log.e("RIKSDO", "Generation failed", e)
                                "Generation failed: " + (e.message ?: "network error")
                            }
                            busy = false
                        }
                    },
                    enabled = prompt.isNotBlank() && !busy && (mode != "Image to Video" || !imageBase64.isNullOrBlank()),
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else {
                        Icon(Icons.Default.AutoAwesome, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (mode == "Image to Video") "Convert to Video & Download" else "Generate with RIKSDO", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("GENERATION STATUS", color = Muted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(result, color = Color.White, fontSize = 13.sp)
                    }
                }
                if (imagePreview != null) {
                    Spacer(Modifier.height(14.dp))
                    Image(
                        bitmap = imagePreview!!.asImageBitmap(),
                        contentDescription = "Generated by RIKSDO",
                        modifier = Modifier.fillMaxWidth().height(220.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val bitmapToSave = imagePreview
                            if (bitmapToSave != null) {
                                scope.launch {
                                    result = try {
                                        withContext(Dispatchers.IO) {
                                            val values = ContentValues().apply {
                                                put(MediaStore.Images.Media.DISPLAY_NAME, "RIKSDO-" + System.currentTimeMillis() + ".png")
                                                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/RIKSDO")
                                                    put(MediaStore.Images.Media.IS_PENDING, 1)
                                                }
                                            }
                                            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                                ?: throw IllegalStateException("Could not create Gallery image")
                                            try {
                                                val output = context.contentResolver.openOutputStream(uri)
                                                    ?: throw IllegalStateException("Could not open Gallery file")
                                                output.use {
                                                    if (!bitmapToSave.compress(Bitmap.CompressFormat.PNG, 100, it)) {
                                                        throw IllegalStateException("Could not save image")
                                                    }
                                                }
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                                    val complete = ContentValues().apply {
                                                        put(MediaStore.Images.Media.IS_PENDING, 0)
                                                    }
                                                    context.contentResolver.update(uri, complete, null, null)
                                                }
                                                "Saved to Gallery: Pictures/RIKSDO"
                                            } catch (e: Exception) {
                                                context.contentResolver.delete(uri, null, null)
                                                throw e
                                            }
                                        }
                                    } catch (e: Exception) {
                                        "Save failed: " + (e.message ?: "unknown error")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save to Gallery")
                    }
                }
                if (videoPath != null) {
                    Spacer(Modifier.height(14.dp))
                    AndroidView(
                        factory = { vc -> VideoView(vc).apply {
                            tag = videoPath
                            setVideoURI(Uri.fromFile(File(videoPath!!)))
                            setOnPreparedListener { it.isLooping = true; start() }
                        } },
                        update = { view ->
                            if (view.tag != videoPath) {
                                view.tag = videoPath
                                view.setVideoURI(Uri.fromFile(File(videoPath!!)))
                                view.setOnPreparedListener { it.isLooping = true; it.start() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(220.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("Backend: " + BuildConfig.API_BASE_URL, color = Muted, fontSize = 10.sp)
                Text("A trained RIKSDO checkpoint must be mounted on the inference server.", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

private suspend fun postJson(endpoint: String, body: String): String {
    var dnsError: UnknownHostException? = null
    // Only retry DNS lookup failures; retrying a POST after sending it could duplicate jobs.
    for (attempt in 0 until 3) {
        try {
            return withContext(Dispatchers.IO) {
                val connection = URL(endpoint).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 20000
                    connection.readTimeout = 180000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    val code = connection.responseCode
                    Log.i("RIKSDO", "POST response status=$code endpoint=$endpoint")
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val response = stream?.bufferedReader()?.use { it.readText() } ?: "No response body"
                    code.toString() + "\n" + response
                } finally { connection.disconnect() }
            }
        } catch (e: UnknownHostException) {
            dnsError = e
            if (attempt < 2) delay(1000L * (attempt + 1))
        }
    }
    throw IllegalStateException("Cannot resolve the RIKSDO backend after 3 DNS attempts. Check Private DNS or your network, then retry.", dnsError)
}

private suspend fun getJson(endpoint: String): String {
    var lastNetworkError: Exception? = null
    // GET requests are safe to retry: a temporary read timeout does not create another video job.
    for (attempt in 0 until 6) {
        try {
            return withContext(Dispatchers.IO) {
                val connection = URL(endpoint).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 20000
                    connection.readTimeout = 45000
                    val code = connection.responseCode
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val response = stream?.bufferedReader()?.use { it.readText() } ?: "No response body"
                    code.toString() + "\n" + response
                } finally { connection.disconnect() }
            }
        } catch (e: UnknownHostException) {
            lastNetworkError = e
            Log.w("RIKSDO", "GET DNS lookup failed attempt=${attempt + 1}/6 endpoint=$endpoint", e)
            if (attempt < 5) delay(1500L * (attempt + 1))
        } catch (e: SocketTimeoutException) {
            lastNetworkError = e
            Log.w("RIKSDO", "GET timed out attempt=${attempt + 1}/6 endpoint=$endpoint", e)
            if (attempt < 5) delay(2000L * (attempt + 1))
        }
    }
    throw IllegalStateException("RIKSDO status request timed out or could not connect after 6 attempts. The video job may still be running; try again later.", lastNetworkError)
}

@Composable
private fun ModeTile(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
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
