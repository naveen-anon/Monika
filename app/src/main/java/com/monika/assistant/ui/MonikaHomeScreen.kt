package com.monika.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DesignServices
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monika.assistant.ChatMessage

private val Bg = Color(0xFF070B14)
private val CardBg = Color(0xE6121A2E)
private val Cyan = Color(0xFF00D4FF)
private val Purple = Color(0xFF8B5CFF)
private val Green = Color(0xFF22E6A6)
private val Orange = Color(0xFFFFA64D)
private val TextMain = Color(0xFFE8F4FF)
private val TextDim = Color(0xFF8BA3C7)

@Composable
fun MonikaHomeScreen(
    userName: String,
    listening: Boolean,
    statusLine: String,
    messages: List<ChatMessage>,
    showChat: Boolean,
    onTalk: () -> Unit,
    onChat: () -> Unit,
    onBackFromChat: () -> Unit,
    onSendText: (String) -> Unit,
    onTools: () -> Unit,
    onProfile: () -> Unit
) {
    if (showChat) {
        ChatScreen(messages = messages, onBack = onBackFromChat, onSend = onSendText)
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg, Color(0xFF0A1020))))
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { GreetingCard(userName) }
            item { CharacterHero(listening, statusLine, userName) }
            if (messages.isNotEmpty()) {
                item { ChatPreviewCard(messages.takeLast(3), onChat) }
            }
            item { MicOrb(listening, onTalk) }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.weight(1f)) { WeatherCard() }
                    Box(Modifier.weight(1f)) { AiInsightsCard() }
                }
            }
            item { ScheduleCard() }
            item { AiToolsGrid() }
            item { ShortcutsCard() }
            item { ConnectedDevicesCard() }
            item { TrendingCard() }
            item { Spacer(Modifier.height(8.dp)) }
        }
        BottomBar(
            onHome = { },
            onChat = onChat,
            onMic = onTalk,
            onTools = onTools,
            onProfile = onProfile
        )
    }
}

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardBg)
            .border(1.dp, Cyan.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) { content() }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = TextMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
}

@Composable
private fun GreetingCard(name: String) {
    GlassCard {
        Column {
            Text(
                "Hello, $name",
                color = TextMain,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "What would you like to accomplish today?",
                color = TextDim,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun CharacterHero(listening: Boolean, statusLine: String, userName: String) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Cyan.copy(alpha = 0.12f))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text("AI ASSISTANT", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))

        // Glowing avatar orb — stand-in for a custom illustration/photo.
        // Drop a real asset into res/drawable and swap this Box for an Image
        // if you want the exact face from the reference mockup.
        Box(
            Modifier
                .size(170.dp)
                .border(
                    width = 2.dp,
                    brush = Brush.sweepGradient(listOf(Cyan, Purple, Cyan)),
                    shape = CircleShape
                )
                .padding(6.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF1B4A6E), Color(0xFF0C1A30), Color(0xFF070B14))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text("M", color = Cyan, fontSize = 64.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))

        GlassCard {
            Text(
                "${timeOfDayGreeting()}, $userName. $statusLine",
                color = TextMain,
                fontSize = 13.sp
            )
        }
    }
}

private fun timeOfDayGreeting(): String {
    val hour = java.time.LocalTime.now().hour
    return when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
private fun ChatPreviewCard(recent: List<ChatMessage>, onOpenChat: () -> Unit) {
    GlassCard {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenChat),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionTitle("Recent conversation")
                Text("Open chat →", color = Cyan, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.forEach { ChatBubble(it) }
            }
        }
    }
}

@Composable
private fun MicOrb(listening: Boolean, onTalk: () -> Unit) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(if (listening) Purple else Cyan, Color(0xFF0A1020))
                    )
                )
                .border(2.dp, Cyan.copy(alpha = 0.65f), CircleShape)
                .clickable(onClick = onTalk),
            contentAlignment = Alignment.Center
        ) {
            Text("MIC", color = TextMain, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (listening) "Listening… Tap to stop" else "Tap to speak · Hey Moni / Monika",
            color = TextDim,
            fontSize = 12.sp
        )
    }
}

private data class ForecastDay(val day: String, val temp: Int, val icon: ImageVector)

@Composable
private fun WeatherCard() {
    val forecast = listOf(
        ForecastDay("WED", 24, Icons.Filled.Cloud),
        ForecastDay("THU", 26, Icons.Filled.WbSunny),
        ForecastDay("FRI", 25, Icons.Filled.WbSunny),
        ForecastDay("SAT", 23, Icons.Filled.Cloud),
        ForecastDay("SUN", 22, Icons.Filled.WbTwilight)
    )
    GlassCard {
        Column {
            Text("WEATHER", color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("24°", color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Icons.Filled.Cloud.let {
                    androidx.compose.material3.Icon(it, contentDescription = null, tint = Cyan)
                }
            }
            Text("Partly Cloudy", color = TextDim, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                forecast.forEach { d ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(d.day, color = TextDim, fontSize = 9.sp)
                        androidx.compose.material3.Icon(
                            d.icon,
                            contentDescription = null,
                            tint = Cyan.copy(alpha = 0.8f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text("${d.temp}°", color = TextMain, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AiInsightsCard() {
    GlassCard {
        Column {
            Text("AI INSIGHTS", color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .border(3.dp, Purple, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("76", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Productivity", color = TextDim, fontSize = 11.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(
                            Icons.Filled.TrendingUp,
                            contentDescription = null,
                            tint = Green,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("18% vs yesterday", color = Green, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

private data class ScheduleItem(
    val time: String,
    val title: String,
    val duration: String,
    val tag: Color
)

@Composable
private fun ScheduleCard() {
    val items = listOf(
        ScheduleItem("09:00", "Team Stand-up", "30 min", Cyan),
        ScheduleItem("10:30", "Project Review", "1 hr", Purple),
        ScheduleItem("14:00", "Client Meeting", "1 hr", Orange),
        ScheduleItem("16:30", "Design Feedback", "30 min", Green)
    )
    GlassCard {
        Column {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionTitle("Today's Schedule")
                androidx.compose.material3.Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = TextDim,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            items.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(width = 3.dp, height = 28.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(item.tag)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(item.time, color = TextDim, fontSize = 11.sp, modifier = Modifier.widthIn(min = 44.dp))
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(item.duration, color = TextDim, fontSize = 11.sp)
                }
            }
        }
    }
}

private data class ToolItem(val label: String, val icon: ImageVector)

@Composable
private fun AiToolsGrid() {
    val tools = listOf(
        ToolItem("Summarize", Icons.Filled.Summarize),
        ToolItem("Translate", Icons.Filled.Translate),
        ToolItem("Write", Icons.Filled.Edit),
        ToolItem("Analyze", Icons.Filled.Insights),
        ToolItem("Design", Icons.Filled.DesignServices),
        ToolItem("Code", Icons.Filled.Code)
    )
    GlassCard {
        Column {
            SectionTitle("AI Tools")
            Spacer(Modifier.height(12.dp))
            tools.chunked(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { tool ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF18233A))
                                .border(1.dp, Purple.copy(0.35f), RoundedCornerShape(12.dp))
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            androidx.compose.material3.Icon(
                                tool.icon,
                                contentDescription = null,
                                tint = Cyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(tool.label, color = TextMain, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private data class Shortcut(val title: String, val subtitle: String, val icon: ImageVector)

@Composable
private fun ShortcutsCard() {
    val items = listOf(
        Shortcut("Meeting Summary", "Summarize your meeting", Icons.Filled.Summarize),
        Shortcut("Email Assistant", "Draft a professional email", Icons.Filled.Email),
        Shortcut("Study Helper", "Explain any topic", Icons.Filled.MenuBook),
        Shortcut("Plan My Day", "Schedule and prioritize", Icons.Filled.Bolt)
    )
    GlassCard {
        Column {
            SectionTitle("Smart Shortcuts")
            Spacer(Modifier.height(10.dp))
            items.forEach { s ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Purple.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Icon(
                            s.icon,
                            contentDescription = null,
                            tint = Purple,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(s.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(s.subtitle, color = TextDim, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

private data class Device(val name: String, val status: String, val icon: ImageVector, val online: Boolean)

@Composable
private fun ConnectedDevicesCard() {
    val devices = listOf(
        Device("Alex's Phone", "This device", Icons.Filled.PhoneAndroid, true),
        Device("AI Earbuds", "100%", Icons.Filled.Headset, true),
        Device("Smart Watch", "85%", Icons.Filled.Watch, true),
        Device("Laptop Pro", "65%", Icons.Filled.Laptop, false)
    )
    GlassCard {
        Column {
            SectionTitle("Connected Devices")
            Spacer(Modifier.height(10.dp))
            devices.forEach { d ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Icon(
                        d.icon,
                        contentDescription = null,
                        tint = TextMain,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(d.name, color = TextMain, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (d.online) Green else TextDim)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(d.status, color = TextDim, fontSize = 11.sp)
                }
            }
        }
    }
}

private data class TrendingItem(val title: String, val meta: String, val icon: ImageVector)

@Composable
private fun TrendingCard() {
    val items = listOf(
        TrendingItem("AI in Everyday Life", "Tech · 5 min read", Icons.Filled.Psychology),
        TrendingItem("The Future of Work", "Business · 8 min read", Icons.Filled.TrendingUp),
        TrendingItem("Mindful Productivity", "Lifestyle · 4 min read", Icons.Filled.Insights)
    )
    GlassCard {
        Column {
            SectionTitle("Trending For You")
            Spacer(Modifier.height(10.dp))
            items.forEach { t ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(Cyan.copy(0.3f), Purple.copy(0.3f)))),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Icon(t.icon, contentDescription = null, tint = TextMain, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(t.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(t.meta, color = TextDim, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatScreen(
    messages: List<ChatMessage>,
    onBack: () -> Unit,
    onSend: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg, Color(0xFF0A1020))))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "← Back",
                color = Cyan,
                fontSize = 14.sp,
                modifier = Modifier.clickable(onClick = onBack).padding(8.dp)
            )
            Text(
                "Chat with Monika",
                color = TextMain,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Text("Say hi to Monika or type a message below.", color = TextDim, fontSize = 13.sp)
                }
            }
            items(messages.size) { index -> ChatBubble(messages[index]) }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message Monika…", color = TextDim) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextMain,
                    unfocusedTextColor = TextMain,
                    focusedBorderColor = Cyan,
                    unfocusedBorderColor = Cyan.copy(alpha = 0.3f),
                    cursorColor = Cyan
                )
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(Cyan, Purple)))
                    .clickable {
                        val text = draft.trim()
                        if (text.isNotEmpty()) {
                            onSend(text)
                            draft = ""
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text("Send", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (message.fromUser) Purple.copy(alpha = 0.25f) else CardBg)
                .border(
                    1.dp,
                    (if (message.fromUser) Purple else Cyan).copy(alpha = 0.3f),
                    RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(message.text, color = TextMain, fontSize = 13.sp)
        }
    }
}

@Composable
private fun BottomBar(
    onHome: () -> Unit,
    onChat: () -> Unit,
    onMic: () -> Unit,
    onTools: () -> Unit,
    onProfile: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xF0101624))
            .border(1.dp, Cyan.copy(0.2f), RoundedCornerShape(24.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem("Home", Icons.Filled.Home, onHome)
        NavItem("Chat", Icons.Filled.Chat, onChat)
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Cyan, Purple)))
                .clickable(onClick = onMic),
            contentAlignment = Alignment.Center
        ) {
            Text("AI", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        NavItem("Tools", Icons.Filled.Devices, onTools)
        NavItem("Profile", Icons.Filled.Person, onProfile)
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(8.dp)
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = label, tint = TextDim, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = TextDim, fontSize = 10.sp)
    }
}
