package com.riksdo.aistudio

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SocialBackground = Color(0xFF090D18)
private val SocialSurface = Color(0xFF151C2C)
private val SocialAccent = Color(0xFF9A86FF)
private val SocialMuted = Color(0xFF9BA7BF)

private data class SocialStory(val name: String, val initials: String, val color: Color)
private data class SocialPost(val name: String, val handle: String, val initials: String, val caption: String, val likes: String, val colorA: Color, val colorB: Color)

@Composable
fun SocialHomeScreen() {
    var selectedSection by remember { mutableStateOf("Home") }
    MaterialTheme(colorScheme = darkColorScheme(background = SocialBackground, surface = SocialSurface, primary = SocialAccent)) {
        Scaffold(
            containerColor = SocialBackground,
            topBar = {
                Row(
                    Modifier.fillMaxWidth().background(SocialBackground).padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("RIKSDO", color = SocialMuted, fontSize = 10.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                        Text("SOCIAL", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedSection = "Explore" }) { Icon(Icons.Default.Search, "Explore", tint = Color.White) }
                        IconButton(onClick = { selectedSection = "Messages" }) { Icon(Icons.Default.Send, "Messages", tint = Color.White) }
                    }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = SocialSurface, contentColor = Color.White) {
                    val items = listOf(
                        Triple("Home", Icons.Default.Home, "Home"),
                        Triple("Explore", Icons.Default.Search, "Explore"),
                        Triple("Create", Icons.Default.AddBox, "Create"),
                        Triple("Reels", Icons.Default.VideoLibrary, "Reels"),
                        Triple("Profile", Icons.Default.Person, "Profile")
                    )
                    items.forEach { (label, icon, section) ->
                        NavigationBarItem(
                            selected = selectedSection == section,
                            onClick = { selectedSection = section },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 10.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SocialAccent,
                                selectedTextColor = SocialAccent,
                                indicatorColor = SocialAccent.copy(alpha = 0.14f),
                                unselectedIconColor = SocialMuted,
                                unselectedTextColor = SocialMuted
                            )
                        )
                    }
                }
            }
        ) { padding ->
            when (selectedSection) {
                "Home" -> SocialFeed(Modifier.padding(padding))
                "Explore" -> SocialExplore(Modifier.padding(padding))
                "Create" -> SocialCreate(Modifier.padding(padding))
                "Reels" -> SocialReels(Modifier.padding(padding))
                "Profile" -> SocialProfile(Modifier.padding(padding))
                else -> SocialMessagesPreview(Modifier.padding(padding))
            }
        }
    }
}

@Composable
private fun SocialFeed(modifier: Modifier = Modifier) {
    val stories = listOf(
        SocialStory("Your story", "You", Color(0xFF7C6CF2)),
        SocialStory("Aarav", "AR", Color(0xFFEC8A66)),
        SocialStory("Mira", "MI", Color(0xFF4DAA9B)),
        SocialStory("Dev", "DV", Color(0xFF6689D8)),
        SocialStory("Anaya", "AN", Color(0xFFC16EAC)),
        SocialStory("Rohan", "RO", Color(0xFFB28B4C))
    )
    val posts = listOf(
        SocialPost("Mira Sharma", "@mira.creates", "MS", "Chasing the last light of the day ✨", "2,481", Color(0xFF284F68), Color(0xFFB77A62)),
        SocialPost("Aarav Visuals", "@aarav.visuals", "AV", "A quiet moment above the clouds.", "986", Color(0xFF345B52), Color(0xFF92A7A0))
    )
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Spacer(Modifier.width(2.dp))
            stories.forEachIndexed { index, story ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(66.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(Modifier.size(62.dp).clip(CircleShape).background(Brush.linearGradient(listOf(SocialAccent, story.color, Color(0xFFEF8E74)))))
                        Box(Modifier.size(54.dp).clip(CircleShape).background(SocialSurface), contentAlignment = Alignment.Center) {
                            Text(story.initials, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        if (index == 0) {
                            Box(Modifier.align(Alignment.BottomEnd).size(21.dp).clip(CircleShape).background(SocialAccent), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(story.name, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
        posts.forEach { post -> SocialPostCard(post) }
        Text("You're all caught up", color = SocialMuted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun SocialPostCard(post: SocialPost) {
    var liked by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(39.dp).clip(CircleShape).background(Brush.linearGradient(listOf(post.colorA, post.colorB))), contentAlignment = Alignment.Center) {
                Text(post.initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(post.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(post.handle, color = SocialMuted, fontSize = 11.sp)
            }
            IconButton(onClick = {}) { Icon(Icons.Default.MoreHoriz, "More options", tint = Color.White) }
        }
        Box(Modifier.fillMaxWidth().height(330.dp).background(Brush.linearGradient(listOf(post.colorA, post.colorB, Color(0xFF18233A)))), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.PlayArrow, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(54.dp))
                Text("SOCIAL POST PREVIEW", color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp, letterSpacing = 2.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { liked = !liked }) {
                Icon(if (liked) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Like", tint = if (liked) Color(0xFFFF6685) else Color.White)
            }
            IconButton(onClick = {}) { Icon(Icons.Default.ChatBubbleOutline, "Comment", tint = Color.White) }
            IconButton(onClick = {}) { Icon(Icons.Default.Send, "Share", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { saved = !saved }) { Icon(Icons.Default.BookmarkBorder, "Save", tint = if (saved) SocialAccent else Color.White) }
        }
        Text("${post.likes} likes", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        Text(post.caption, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Text("View all comments", color = SocialMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
    }
}

@Composable
private fun SocialExplore(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Explore", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Find creators, ideas and communities.", color = SocialMuted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = "", onValueChange = {}, readOnly = true, placeholder = { Text("Search people, topics and hashtags") }, leadingIcon = { Icon(Icons.Default.Search, null) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
        Spacer(Modifier.height(18.dp))
        Text("Discover", color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        val colors = listOf(Color(0xFF325A70), Color(0xFF80536B), Color(0xFF4B7866), Color(0xFF8A6947), Color(0xFF4E5E91), Color(0xFF765D9B))
        for (row in 0..3) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                for (column in 0..1) {
                    val color = colors[(row * 2 + column) % colors.size]
                    Box(Modifier.weight(1f).height(if ((row + column) % 3 == 0) 190.dp else 145.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(color, SocialSurface))), contentAlignment = Alignment.BottomStart) {
                        Text("#discover", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialCreate(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.AddBox, null, tint = SocialAccent, modifier = Modifier.size(58.dp))
        Spacer(Modifier.height(14.dp))
        Text("Create a post", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("Share a photo, video or a moment with your community.", color = SocialMuted, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Button(onClick = {}, shape = RoundedCornerShape(14.dp)) { Text("Choose media — coming in milestone 2") }
    }
}

@Composable
private fun SocialReels(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF293C55), SocialBackground))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(70.dp))
            Text("Reels", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("Short videos and creator discovery", color = SocialMuted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Text("Video feed arrives in a later milestone.", color = SocialMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SocialProfile(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Profile", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(82.dp).clip(CircleShape).background(Brush.linearGradient(listOf(SocialAccent, Color(0xFF4F9A9A)))), contentAlignment = Alignment.Center) {
                Text("RS", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(24.dp))
            Column {
                Text("Your name", color = Color.White, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    SocialStat("0", "posts")
                    SocialStat("0", "followers")
                    SocialStat("0", "following")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Welcome to Riksdo Social", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text("Your bio will appear here.", color = SocialMuted, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth()) { Text("Edit profile — coming in milestone 2") }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.GridOn, null, tint = SocialAccent)
            Spacer(Modifier.width(8.dp))
            Text("POSTS", color = Color.White, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Text("Your shared posts will appear here.", color = SocialMuted, fontSize = 12.sp)
    }
}

@Composable
private fun SocialStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(label, color = SocialMuted, fontSize = 10.sp)
    }
}

@Composable
private fun SocialMessagesPreview(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.ChatBubbleOutline, null, tint = SocialAccent, modifier = Modifier.size(52.dp))
        Spacer(Modifier.height(12.dp))
        Text("Messages", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text("Private conversations will be connected in a later milestone.", color = SocialMuted, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
