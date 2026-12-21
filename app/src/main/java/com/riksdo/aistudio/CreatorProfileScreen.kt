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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ProfileInk = Color(0xFF0B1020)
private val ProfilePanel = Color(0xFF151D32)
private val ProfileMuted = Color(0xFF9AA6C2)

@Composable
fun CreatorProfileScreen() {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("riksdo_creator_profile", Context.MODE_PRIVATE)
    }
    var displayName by remember { mutableStateOf(preferences.getString("display_name", "") ?: "") }
    var channelName by remember { mutableStateOf(preferences.getString("channel_name", "") ?: "") }
    var bio by remember { mutableStateOf(preferences.getString("bio", "") ?: "") }
    var platform by remember { mutableStateOf(preferences.getString("platform", "YouTube") ?: "YouTube") }
    var language by remember { mutableStateOf(preferences.getString("language", "English") ?: "English") }
    var notice by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().background(ProfileInk)
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("CREATOR WORKSPACE", color = ProfileMuted, fontSize = 11.sp, letterSpacing = 2.sp)
        Text("Creator Profile", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(
            "Set up the creator details RIKSDO can use to personalize your workspace.",
            color = ProfileMuted, fontSize = 13.sp
        )

        Surface(color = ProfilePanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("YOUR DETAILS", color = Color.White, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it; notice = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Display name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = channelName,
                    onValueChange = { channelName = it; notice = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Channel or creator handle (optional)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(180); notice = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Short creator bio") },
                    placeholder = { Text("What kind of videos do you make?") },
                    minLines = 3,
                    supportingText = { Text("${bio.length}/180") }
                )
            }
        }

        Surface(color = ProfilePanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("CREATOR PREFERENCES", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Primary platform", color = ProfileMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("YouTube", "Instagram", "Other").forEach { item ->
                        FilterChip(selected = platform == item, onClick = { platform = item }, label = { Text(item) })
                    }
                }
                Text("Preferred language", color = ProfileMuted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("English", "Telugu", "Hindi").forEach { item ->
                        FilterChip(selected = language == item, onClick = { language = item }, label = { Text(item) })
                    }
                }
            }
        }

        Button(
            onClick = {
                if (displayName.isBlank()) {
                    notice = "Enter a display name before saving."
                } else {
                    preferences.edit()
                        .putString("display_name", displayName.trim())
                        .putString("channel_name", channelName.trim())
                        .putString("bio", bio.trim())
                        .putString("platform", platform)
                        .putString("language", language)
                        .apply()
                    notice = "Creator profile saved on this device."
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text("Save profile", fontWeight = FontWeight.Bold) }

        notice?.let { Text(it, color = Color(0xFFB9AEFF), fontSize = 12.sp) }

        Surface(color = ProfilePanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("PRIVACY", color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    "These profile details are saved only in this app on this device. They are not sent to RIKSDO servers or connected to a social account.",
                    color = ProfileMuted, fontSize = 12.sp
                )
                Text(
                    "Social sign-in, account verification, profile photos and cross-device sync are not enabled.",
                    color = ProfileMuted, fontSize = 12.sp
                )
            }
        }
    }
}
