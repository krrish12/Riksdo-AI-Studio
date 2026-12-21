package com.riksdo.aistudio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private data class TrendCardData(
    val rank: Int,
    val title: String,
    val category: String,
    val approximateTraffic: String,
    val publishedAt: String
)

@Composable
fun TrendDiscoveryScreen(onUsePrompt: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var trends by remember { mutableStateOf<List<TrendCardData>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var updatedAt by remember { mutableStateOf("") }

    fun refresh() {
        if (loading) return
        scope.launch {
            loading = true
            error = null
            try {
                val response = fetchIndiaTrends()
                trends = response.first
                updatedAt = response.second
            } catch (failure: Exception) {
                error = failure.message ?: "Could not load current trends."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1020))
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("RIKSDO TREND DISCOVERY", color = Color(0xFF9AA6C2), fontSize = 11.sp, letterSpacing = 2.sp)
        Text("Find a timely idea for your next video.", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("India search topics grouped by broad category. Choose a topic to turn it into an original video prompt.", color = Color(0xFF9AA6C2), fontSize = 13.sp)

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { refresh() }, enabled = !loading) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Refreshing")
                } else {
                    Text("Refresh trends")
                }
            }
            Text("India · IN", color = Color(0xFF9AA6C2), fontSize = 12.sp)
        }

        if (updatedAt.isNotBlank()) {
            Text("Last updated: $updatedAt", color = Color(0xFF9AA6C2), fontSize = 11.sp)
        }
        error?.let {
            Surface(color = Color(0xFF35202A), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(it, color = Color.White, modifier = Modifier.padding(14.dp), fontSize = 13.sp)
            }
        }
        if (!loading && trends.isEmpty() && error == null) {
            Text("No trend topics are available right now. Try refreshing in a moment.", color = Color(0xFF9AA6C2))
        }

        trends.forEach { trend ->
            Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("#${trend.rank}", color = Color(0xFF8B7CFF), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(trend.category, color = Color(0xFFB7A9FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        Text(trend.approximateTraffic.ifBlank { "Trending search" }, color = Color(0xFF9AA6C2), fontSize = 12.sp)
                    }
                    Text(trend.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    if (trend.publishedAt.isNotBlank()) {
                        Text("Trending since: ${trend.publishedAt}", color = Color(0xFF9AA6C2), fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            onUsePrompt(
                                "Create an original, family-friendly short video about \"${trend.title}\". " +
                                    "Explain the topic clearly, use accurate and respectful context, and avoid unverified claims. " +
                                    "Use a strong opening, three visual beats, and a clear closing scene."
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create a video from this topic")
                    }
                }
            }
        }

        Text(
            "Source: Google Trends Trending Now RSS. Topics are screened using a server-side phrase filter and assigned broad categories; this is not a guarantee that every unsuitable topic will be caught. Search interest is not a measure of video views or a guarantee of audience growth.",
            color = Color(0xFF9AA6C2),
            fontSize = 11.sp
        )
    }
}

private suspend fun fetchIndiaTrends(): Pair<List<TrendCardData>, String> = withContext(Dispatchers.IO) {
    val endpoint = BuildConfig.API_BASE_URL.trimEnd('/') + "/api/v1/trends"
    val connection = URL(endpoint).openConnection() as HttpURLConnection
    try {
        connection.requestMethod = "GET"
        connection.connectTimeout = 12000
        connection.readTimeout = 15000
        connection.setRequestProperty("Accept", "application/json")
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() } ?: "No response body"
        if (code !in 200..299) throw IllegalStateException("Trend service HTTP $code: $body")
        val json = JSONObject(body)
        val items = json.optJSONArray("items")
        val result = mutableListOf<TrendCardData>()
        if (items != null) {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                result += TrendCardData(
                    rank = item.optInt("rank", index + 1),
                    title = item.optString("title"),
                    category = item.optString("category", "General"),
                    approximateTraffic = item.optString("approximateTraffic"),
                    publishedAt = item.optString("publishedAt")
                )
            }
        }
        result to json.optString("updatedAt")
    } finally {
        connection.disconnect()
    }
}
