package com.riksdo.aistudio

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import org.json.JSONArray
import org.json.JSONObject

private data class SavedPrompt(val id: Long, val title: String, val prompt: String)

@Composable
fun SavedDraftsScreen(onUsePrompt: (String) -> Unit) {
    val context = LocalContext.current
    val drafts = remember { mutableStateListOf<SavedPrompt>() }
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        drafts.clear()
        drafts.addAll(readSavedPrompts(context).sortedByDescending { it.id })
    }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1020))
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("CREATOR WORKSPACE", color = Color(0xFF9AA6C2), fontSize = 11.sp, letterSpacing = 2.sp)
        Text("Saved Drafts", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(
            "Keep reusable video prompts on this device and send them back to Text-to-Video whenever you're ready.",
            color = Color(0xFF9AA6C2), fontSize = 13.sp
        )

        Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("SAVE A NEW PROMPT", color = Color.White, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Draft title") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth().height(145.dp),
                    label = { Text("Video prompt") },
                    placeholder = { Text("Describe the video you want to create…") }
                )
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        val cleanPrompt = prompt.trim()
                        if (cleanTitle.isEmpty() || cleanPrompt.isEmpty()) {
                            notice = "Add both a title and a prompt."
                        } else if (drafts.any { it.title.equals(cleanTitle, ignoreCase = true) }) {
                            notice = "A draft with that title already exists. Choose another title."
                        } else {
                            drafts.add(0, SavedPrompt(System.currentTimeMillis(), cleanTitle, cleanPrompt))
                            writeSavedPrompts(context, drafts)
                            title = ""
                            prompt = ""
                            notice = "Prompt saved on this device."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save prompt") }
                notice?.let { Text(it, color = Color(0xFFB9AEFF), fontSize = 12.sp) }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("YOUR PROMPTS", color = Color.White, fontWeight = FontWeight.Bold)
            Text("${drafts.size} saved", color = Color(0xFF9AA6C2), fontSize = 12.sp)
        }

        if (drafts.isEmpty()) {
            Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("No saved prompts yet", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Save a prompt above and it will appear here for reuse.", color = Color(0xFF9AA6C2), fontSize = 13.sp)
                }
            }
        } else {
            drafts.forEach { draft ->
                Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text(draft.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(draft.prompt, color = Color(0xFFB8C2D9), fontSize = 13.sp, maxLines = 5)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onUsePrompt(draft.prompt) }, modifier = Modifier.weight(1f)) {
                                Text("Use in Create")
                            }
                            OutlinedButton(
                                onClick = {
                                    drafts.removeAll { it.id == draft.id }
                                    writeSavedPrompts(context, drafts)
                                    notice = "Draft deleted."
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Delete") }
                        }
                    }
                }
            }
        }
        Text("Drafts are stored locally and are not uploaded to RIKSDO servers.", color = Color(0xFF9AA6C2), fontSize = 11.sp)
    }
}

private fun readSavedPrompts(context: Context): List<SavedPrompt> {
    val raw = context.getSharedPreferences("riksdo_saved_drafts", Context.MODE_PRIVATE)
        .getString("items", "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            SavedPrompt(item.getLong("id"), item.getString("title"), item.getString("prompt"))
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun writeSavedPrompts(context: Context, drafts: List<SavedPrompt>) {
    val array = JSONArray()
    drafts.forEach { draft ->
        array.put(
            JSONObject()
                .put("id", draft.id)
                .put("title", draft.title)
                .put("prompt", draft.prompt)
        )
    }
    context.getSharedPreferences("riksdo_saved_drafts", Context.MODE_PRIVATE)
        .edit().putString("items", array.toString()).apply()
}
