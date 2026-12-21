package com.riksdo.aistudio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CreatorHubScreen(onUseTemplate: (String) -> Unit) {
    val templates = listOf(
        Triple("Cinematic nature", "Atmospheric wildlife and landscape reel", "A cinematic vertical video of a wild bird moving naturally through a misty forest at golden sunrise, realistic movement, detailed environment, gentle camera motion."),
        Triple("Mini story", "A short emotional visual story", "Create a short cinematic visual story about a small act of kindness that changes someone's day, expressive scenes, warm lighting, coherent visual continuity."),
        Triple("Motivation", "An uplifting creator reel", "A cinematic sunrise over a mountain landscape, a feeling of hope and fresh beginnings, inspiring atmosphere, smooth camera movement."),
        Triple("Food showcase", "A delicious food close-up", "A cinematic close-up food video showing a freshly prepared South Indian meal, steam rising naturally, rich details, warm restaurant lighting."),
        Triple("Product showcase", "A clean product promo concept", "A premium cinematic product showcase on a minimal studio set, elegant lighting, slow camera orbit, crisp details, professional advertising style.")
    )
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0B1020))
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("RIKSDO CREATOR HUB", color = Color(0xFF9AA6C2), fontSize = 11.sp, letterSpacing = 2.sp)
        Text("Create videos people want to share.", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Choose a prompt starter, customize it, then open the video creator.", color = Color(0xFF9AA6C2))
        templates.forEach { item ->
            Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(item.first, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(item.second, color = Color(0xFF9AA6C2), fontSize = 13.sp)
                    Button(onClick = { onUseTemplate(item.third) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Use prompt")
                    }
                }
            }
        }
        Surface(color = Color(0xFF151D32), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Creator Pro", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Premium templates, higher generation limits and advanced exports are planned for a future release.", color = Color(0xFF9AA6C2))
                Text("Subscriptions are not active yet. No payment is collected in this preview.", color = Color(0xFFFFC66D), fontSize = 12.sp)
            }
        }
    }
}
