package com.riksdo.aistudio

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

private val AnalyticsInk = Color(0xFF0B1020)
private val AnalyticsPanel = Color(0xFF151D32)
private val AnalyticsMuted = Color(0xFF9AA6C2)
private val AnalyticsAccent = Color(0xFF8B7CFF)

@Composable
fun CreatorAnalyticsScreen() {
    val context = LocalContext.current
    var completed by remember { mutableIntStateOf(0) }
    var saved by remember { mutableIntStateOf(0) }
    var seconds by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        val stats = context.getSharedPreferences("riksdo_creator_stats", android.content.Context.MODE_PRIVATE)
        completed = stats.getInt("completed_generations", 0)
        saved = stats.getInt("saved_videos", 0)
        seconds = stats.getLong("total_video_seconds", 0L)
    }

    Column(
        Modifier.fillMaxSize()
            .background(AnalyticsInk)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("RIKSDO CREATOR ANALYTICS", color = AnalyticsMuted, fontSize = 11.sp, letterSpacing = 2.sp)
        Text("Your creator progress.", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            "A private snapshot of activity recorded by this RIKSDO app on this device.",
            color = AnalyticsMuted,
            fontSize = 13.sp
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnalyticsMetricCard("Completed videos", completed.toString(), Modifier.weight(1f))
            AnalyticsMetricCard("Saved to Gallery", saved.toString(), Modifier.weight(1f))
        }
        AnalyticsMetricCard("Video duration created", formatVideoDuration(seconds), Modifier.fillMaxWidth())

        Surface(color = AnalyticsPanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("WHAT THESE NUMBERS MEAN", color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    "RIKSDO counts a video after generation finishes and the MP4 is saved to your device. These totals are stored locally and are not synced across devices.",
                    color = AnalyticsMuted,
                    fontSize = 13.sp
                )
            }
        }

        Surface(color = AnalyticsPanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PLATFORM PERFORMANCE", color = Color.White, fontWeight = FontWeight.Bold)
                Text(
                    "YouTube views, likes, subscribers, watch time and actual earnings are not available here yet. They require an authorized platform connection and cannot be inferred from video generation counts.",
                    color = AnalyticsMuted,
                    fontSize = 13.sp
                )
                Text(
                    "No revenue or audience figures are estimated or invented.",
                    color = Color(0xFFFFC66D),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Surface(color = AnalyticsPanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("NEXT CREATOR STEPS", color = Color.White, fontWeight = FontWeight.Bold)
                Text("1. Create consistently and save your finished videos.", color = AnalyticsMuted, fontSize = 13.sp)
                Text("2. Publish through your chosen social platform.", color = AnalyticsMuted, fontSize = 13.sp)
                Text("3. Review performance in that platform's own creator dashboard.", color = AnalyticsMuted, fontSize = 13.sp)
            }
        }
        Text(
            "Local device statistics only • No platform account connected • No payments or monetization enabled",
            color = AnalyticsMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun AnalyticsMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = AnalyticsPanel, shape = RoundedCornerShape(16.dp), modifier = modifier) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, color = AnalyticsMuted, fontSize = 12.sp)
            Text(value, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun formatVideoDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m ${seconds}s"
        else -> "${seconds}s"
    }
}
