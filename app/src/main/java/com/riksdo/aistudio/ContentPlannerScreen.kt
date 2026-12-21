package com.riksdo.aistudio

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class PlannedPost(
    val id: Long,
    val title: String,
    val dateMillis: Long,
    val platform: String,
    val status: String
)

@Composable
fun ContentPlannerScreen() {
    val context = LocalContext.current
    val posts = remember { mutableStateListOf<PlannedPost>() }
    var title by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("YouTube Shorts") }
    var plannedDate by remember { mutableLongStateOf(startOfToday()) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        posts.clear()
        posts.addAll(loadPlannedPosts(context).sortedBy { it.dateMillis })
    }

    fun persist() {
        savePlannedPosts(context, posts)
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1020))
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("CREATOR WORKSPACE", color = Color(0xFF9AA6C2), fontSize = 11.sp, letterSpacing = 2.sp)
        Text("Content Planner", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(
            "Plan ideas and keep track of what you intend to publish. RIKSDO does not publish posts for you.",
            color = Color(0xFF9AA6C2), fontSize = 13.sp
        )

        Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("ADD TO YOUR PLAN", color = Color.White, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Video idea or working title") },
                    singleLine = true
                )
                Text("PLATFORM", color = Color(0xFF9AA6C2), fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("YouTube Shorts", "Instagram Reels", "Other").forEach { option ->
                        FilterChip(
                            selected = platform == option,
                            onClick = { platform = option },
                            label = { Text(option, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        val calendar = Calendar.getInstance().apply { timeInMillis = plannedDate }
                        DatePickerDialog(
                            context,
                            { _, year, month, day ->
                                val chosen = Calendar.getInstance().apply {
                                    set(year, month, day, 12, 0, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }
                                plannedDate = chosen.timeInMillis
                            },
                            calendar.get(Calendar.YEAR),
                            calendar.get(Calendar.MONTH),
                            calendar.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Publish date: ${formatPlannerDate(plannedDate)}")
                }
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        if (cleanTitle.isEmpty()) {
                            message = "Enter a video idea first."
                        } else {
                            posts.add(
                                PlannedPost(
                                    id = System.currentTimeMillis(),
                                    title = cleanTitle,
                                    dateMillis = plannedDate,
                                    platform = platform,
                                    status = "Planned"
                                )
                            )
                            val sorted = posts.sortedBy { it.dateMillis }
                            posts.clear()
                            posts.addAll(sorted)
                            persist()
                            title = ""
                            message = "Added to your content plan."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add to calendar")
                }
                message?.let { Text(it, color = Color(0xFFB9AEFF), fontSize = 12.sp) }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("YOUR PUBLISHING PLAN", color = Color.White, fontWeight = FontWeight.Bold)
            Text("${posts.size} items", color = Color(0xFF9AA6C2), fontSize = 12.sp)
        }

        if (posts.isEmpty()) {
            Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Your calendar is ready", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Add your first video idea above. Your plan is saved on this device.", color = Color(0xFF9AA6C2), fontSize = 13.sp)
                }
            }
        } else {
            posts.forEach { post ->
                PlannerPostCard(
                    post = post,
                    onStatusChange = { newStatus ->
                        val index = posts.indexOfFirst { it.id == post.id }
                        if (index >= 0) {
                            posts[index] = post.copy(status = newStatus)
                            persist()
                        }
                    },
                    onDelete = {
                        posts.removeAll { it.id == post.id }
                        persist()
                    }
                )
            }
        }
        Text(
            "Saved locally on this device • Status labels are your own checklist, not proof of a live social post.",
            color = Color(0xFF9AA6C2), fontSize = 11.sp
        )
    }
}

@Composable
private fun PlannerPostCard(
    post: PlannedPost,
    onStatusChange: (String) -> Unit,
    onDelete: () -> Unit
) {
    Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(post.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text("${formatPlannerDate(post.dateMillis)}  •  ${post.platform}", color = Color(0xFF9AA6C2), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("Planned", "Ready", "Published").forEach { status ->
                    FilterChip(
                        selected = post.status == status,
                        onClick = { onStatusChange(status) },
                        label = { Text(status, fontSize = 11.sp) }
                    )
                }
            }
            TextButton(onClick = onDelete, contentPadding = PaddingValues(0.dp)) {
                Text("Remove from plan", color = Color(0xFFFF9B9B), fontSize = 12.sp)
            }
        }
    }
}

private fun startOfToday(): Long =
    Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

private fun formatPlannerDate(millis: Long): String =
    SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date(millis))

private fun loadPlannedPosts(context: Context): List<PlannedPost> {
    val raw = context.getSharedPreferences("riksdo_content_planner", Context.MODE_PRIVATE)
        .getString("items", "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            PlannedPost(
                id = item.getLong("id"),
                title = item.getString("title"),
                dateMillis = item.getLong("dateMillis"),
                platform = item.getString("platform"),
                status = item.optString("status", "Planned")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun savePlannedPosts(context: Context, posts: List<PlannedPost>) {
    val array = JSONArray()
    posts.forEach { post ->
        array.put(
            JSONObject()
                .put("id", post.id)
                .put("title", post.title)
                .put("dateMillis", post.dateMillis)
                .put("platform", post.platform)
                .put("status", post.status)
        )
    }
    context.getSharedPreferences("riksdo_content_planner", Context.MODE_PRIVATE)
        .edit().putString("items", array.toString()).apply()
}
