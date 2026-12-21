package com.riksdo.aistudio

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class LibraryVideo(
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAdded: Long
)

@Composable
fun VideoLibraryScreen() {
    val context = LocalContext.current
    var videos by remember { mutableStateOf<List<LibraryVideo>>(emptyList()) }
    var message by remember { mutableStateOf("Your RIKSDO videos saved in Movies/RIKSDO will appear here.") }
    var loading by remember { mutableStateOf(false) }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO
                else Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) message = "Permission granted. Tap Refresh to load your RIKSDO videos."
        else message = "Video access was not granted. You can allow it in Android app settings."
    }

    suspend fun refreshVideos() {
        loading = true
        try {
            videos = withContext(Dispatchers.IO) {
                val resolver = context.contentResolver
                val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    arrayOf(
                        MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DURATION,
                        MediaStore.Video.Media.SIZE,
                        MediaStore.Video.Media.DATE_ADDED
                    )
                } else {
                    arrayOf(
                        MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DURATION,
                        MediaStore.Video.Media.SIZE,
                        MediaStore.Video.Media.DATE_ADDED,
                        MediaStore.Video.Media.DATA
                    )
                }
                val selection: String
                val selectionArgs: Array<String>
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    selection = "${MediaStore.Video.Media.RELATIVE_PATH} = ?"
                    selectionArgs = arrayOf("Movies/RIKSDO/")
                } else {
                    selection = "${MediaStore.Video.Media.DATA} LIKE ?"
                    selectionArgs = arrayOf("%/Movies/RIKSDO/%")
                }
                val found = mutableListOf<LibraryVideo>()
                resolver.query(
                    collection,
                    projection,
                    selection,
                    selectionArgs,
                    "${MediaStore.Video.Media.DATE_ADDED} DESC"
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        found += LibraryVideo(
                            uri = Uri.withAppendedPath(collection, id.toString()),
                            name = cursor.getString(nameColumn) ?: "RIKSDO video",
                            durationMs = cursor.getLong(durationColumn),
                            sizeBytes = cursor.getLong(sizeColumn),
                            dateAdded = cursor.getLong(dateColumn)
                        )
                    }
                }
                found
            }
            message = if (videos.isEmpty()) {
                "No videos found in Movies/RIKSDO yet. Generate a video and save it from RIKSDO."
            } else {
                "${videos.size} RIKSDO video(s) found."
            }
        } catch (error: Exception) {
            message = "Could not load videos: ${error.message ?: "unknown error"}"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) refreshVideos()
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1020))
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Text("CREATOR WORKSPACE", color = Color(0xFF9AA6C2), fontSize = 11.sp, letterSpacing = 2.sp)
        Text("Video Library", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(
            "Browse videos RIKSDO has saved to your device's Movies/RIKSDO folder.",
            color = Color(0xFF9AA6C2), fontSize = 13.sp
        )

        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Button(
                onClick = {
                    if (hasPermission) {
                        // Refresh is performed by the effect after the explicit reload key changes.
                    } else {
                        val permission = if (Build.VERSION.SDK_INT >= 33) {
                            Manifest.permission.READ_MEDIA_VIDEO
                        } else {
                            Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                        permissionLauncher.launch(permission)
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (hasPermission) "Access allowed" else "Allow video access") }
            OutlinedButton(
                onClick = {
                    if (hasPermission) {
                        // A changed refresh token below triggers a fresh MediaStore query.
                        refreshCounter++
                    }
                },
                enabled = hasPermission && !loading,
                modifier = Modifier.weight(1f)
            ) { Text(if (loading) "Loading…" else "Refresh") }
        }

        Text(message, color = Color(0xFFB9AEFF), fontSize = 12.sp)
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        if (videos.isEmpty() && !loading) {
            Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Your library is waiting", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Only videos in the RIKSDO Movies folder are listed here. Existing videos elsewhere on your phone are not changed.",
                        color = Color(0xFF9AA6C2), fontSize = 12.sp
                    )
                }
            }
        }

        videos.forEach { video ->
            Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(video.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${formatLibraryDuration(video.durationMs)} • ${formatLibrarySize(video.sizeBytes)}",
                        color = Color(0xFF9AA6C2), fontSize = 12.sp
                    )
                    Text(
                        "Saved ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(video.dateAdded * 1000))}",
                        color = Color(0xFF9AA6C2), fontSize = 11.sp
                    )
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(video.uri, "video/mp4")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                message = "No compatible video player is available on this device."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open video") }
                }
            }
        }
        Text(
            "RIKSDO lists files in its own Movies folder. It does not upload, edit or delete your videos.",
            color = Color(0xFF9AA6C2), fontSize = 11.sp
        )
    }
}

private fun formatLibraryDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

private fun formatLibrarySize(bytes: Long): String {
    return if (bytes >= 1024L * 1024L) {
        String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
    } else {
        "${bytes / 1024} KB"
    }
}
