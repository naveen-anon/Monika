package com.monika.assistant.ui
import com.monika.assistant.auth.SessionStore
import com.monika.assistant.auth.AuthApi
import com.monika.assistant.auth.AccountSession
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Logout
import androidx.compose.runtime.mutableStateMapOf
import android.widget.Toast
import android.net.Uri
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.Context
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.Manifest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DesignServices
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Build
import android.view.HapticFeedbackConstants
import com.monika.assistant.ChatMessage
import com.monika.assistant.R
import kotlinx.coroutines.delay

internal val Bg = Color(0xFF05070A)
internal val CardBg = Color(0xFF0F172A).copy(alpha = 0.35f)
internal val Cyan = Color(0xFF00D4FF)
internal val Purple = Color(0xFF8B5CFF)
internal val Green = Color(0xFF22E6A6)
internal val Orange = Color(0xFFFFA64D)
internal val TextMain = Color(0xFFF8FAFC)
internal val TextDim = Color(0xFF94A3B8)

private enum class AppSection { HOME, TOOLS, PROFILE }

private data class InfoDialog(val title: String, val body: String)

@Composable
fun MonikaHomeScreen(
    speaking: Boolean = false,
    userName: String,
    listening: Boolean,
    statusLine: String,
    messages: List<ChatMessage>,
    showChat: Boolean,
    voiceEnabled: Boolean,
    onTalk: () -> Unit,
    onChat: () -> Unit,
    onBackFromChat: () -> Unit,
    onSendText: (String) -> Unit,
    onToolPrompt: (String) -> Unit,
    onVoiceEnabledChange: (Boolean) -> Unit,
    onTestVoice: () -> Unit,
    onClearChat: () -> Unit,
    onTools: () -> Unit,
    onProfile: () -> Unit
) {
    var sectionName by rememberSaveable { mutableStateOf(AppSection.HOME.name) }
    val section = AppSection.valueOf(sectionName)

    if (showChat) {
        ChatScreen(
            messages = messages,
            onBack = onBackFromChat,
            onSend = onSendText,
            voiceEnabled = voiceEnabled,
            onVoiceEnabledChange = onVoiceEnabledChange,
            listening = listening,
            onTalk = onTalk,
        )
        return
    }

    when (section) {
        AppSection.HOME -> HomeContent(
            userName = userName,
            listening = listening,
            speaking = speaking,
            statusLine = statusLine,
            messages = messages,
            onTalk = onTalk,
            onChat = onChat,
            onToolPrompt = onToolPrompt,
            onSectionChange = { sectionName = it.name }
        )

        AppSection.TOOLS -> ToolsScreen(
            listening = listening,
            onTalk = onTalk,
            onToolPrompt = onToolPrompt,
            onSectionChange = { sectionName = it.name }
        )

        AppSection.PROFILE -> ProfileScreen(
            listening = listening,
            onTalk = onTalk,
            userName = userName,
            voiceEnabled = voiceEnabled,
            onVoiceEnabledChange = onVoiceEnabledChange,
            onTestVoice = onTestVoice,
            onClearChat = onClearChat,
            onSectionChange = { sectionName = it.name }
        )
    }
}

@Composable
private fun HomeContent(
    userName: String,
    listening: Boolean,
    speaking: Boolean = false,
    statusLine: String,
    messages: List<ChatMessage>,
    onTalk: () -> Unit,
    onChat: () -> Unit,
    onToolPrompt: (String) -> Unit,
    onSectionChange: (AppSection) -> Unit
) {
    var infoDialog by remember { mutableStateOf<InfoDialog?>(null) }
    val live = rememberLiveHome()
    var toolDialog by remember { mutableStateOf<ToolSpec?>(null) }
    var devices by remember {
        mutableStateOf(
            listOf(
                Device("This Phone", "Connected", Icons.Filled.PhoneAndroid, true),
                Device("AI Earbuds", "100%", Icons.Filled.Headset, true),
                Device("Smart Watch", "85%", Icons.Filled.Watch, true),
                Device("Laptop Pro", "Offline", Icons.Filled.Laptop, false)
            )
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(
                ScreenBackground
            )
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            state = rememberLazyListState(),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { GreetingCard(userName) }
            item { CharacterHero(listening, statusLine, userName, speaking) }
            if (messages.isNotEmpty()) {
                item { ChatPreviewCard(messages.takeLast(3), onChat) }
            }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(Modifier.weight(1f)) {
                        LiveWeatherCard(live.weather) {
                            infoDialog = InfoDialog("Weather", weatherDetail(live.weather))
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        LiveInsightsCard(live.meetings) {
                            infoDialog = InfoDialog("Meetings today", insightDetail(live.meetings))
                        }
                    }
                }
            }
            item {
                LiveScheduleCard(live.meetings) { event ->
                    infoDialog = InfoDialog(event.title, eventDetail(event))
                }
            }
            item { AiToolsGrid { key -> toolDialog = toolSpecFor(key, live) } }
            item { ShortcutsCard { key -> toolDialog = toolSpecFor(key, live) } }
            item { LiveDeviceCard(live.device) }
            item { Spacer(Modifier.height(8.dp)) }
        }

        BottomBar(
            selected = AppSection.HOME,
            listening = listening,
            onMic = onTalk,
            onHome = { onSectionChange(AppSection.HOME) },
            onChat = onChat,
            onTools = { onSectionChange(AppSection.TOOLS) },
            onProfile = { onSectionChange(AppSection.PROFILE) }
        )
    }

    infoDialog?.let { dialog ->
        InfoAlertDialog(dialog, onDismiss = { infoDialog = null })
    }

    toolDialog?.let { spec ->
        ToolInputDialog(
            spec = spec,
            onSend = { prompt ->
                onToolPrompt(prompt)
                toolDialog = null
            },
            onDismiss = { toolDialog = null }
        )
    }
}

// -----------------------------------------------------------
// Liquid Glass Card - translucent card
// -----------------------------------------------------------
private val ScreenBackground = Brush.verticalGradient(
    colors = listOf(Bg, Color(0xFF0B1020), Color(0xFF0A1020))
)

private val GlassFill = Brush.linearGradient(
    colors = listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f))
)

private val GlassEdge = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.55f),
        Color.White.copy(alpha = 0.06f),
        Cyan.copy(alpha = 0.20f)
    )
)

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(GlassFill)
            .border(1.dp, GlassEdge, shape)
            .padding(16.dp)
    ) { content() }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = TextMain,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun GreetingCard(name: String) {
    GlassCard {
        Column {
            Text(
                "Hello, $name",
                color = TextMain,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Your anime AI companion is online.",
                color = TextDim.copy(alpha = 0.9f),
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun CharacterHero(
    listening: Boolean,
    statusLine: String,
    userName: String,
    speaking: Boolean = false
) {
    var celebrating by remember { mutableStateOf(false) }
    LaunchedEffect(statusLine) {
        if (statusLine.startsWith("Ready")) {
            celebrating = true
            delay(2600)
            celebrating = false
        }
    }

    val mood = when {
        speaking -> MonikaMood.TALKING
        listening -> MonikaMood.LISTENING
        celebrating -> MonikaMood.HAPPY
        statusLine.contains("Thinking", ignoreCase = true) -> MonikaMood.THINKING
        else -> MonikaMood.IDLE
    }

    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Cyan.copy(alpha = 0.25f),
                            Purple.copy(alpha = 0.15f)
                        )
                    )
                )
                .border(
                    1.dp,
                    Cyan.copy(alpha = 0.35f),
                    RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                "LIVE ANIME 3D",
                color = Cyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(8.dp))
        MoniAvatarView(talking = speaking, mood = mood, modifier = Modifier.fillMaxWidth().height(460.dp))
        Spacer(Modifier.height(4.dp))

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = if (listening) Purple else Green,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "${timeOfDayGreeting()}, $userName.",
                        color = TextMain,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(statusLine, color = TextDim.copy(alpha = 0.9f), fontSize = 12.sp)
                }
            }
        }
    }
}

private fun timeOfDayGreeting(): String {
    val hour = java.time.LocalTime.now().hour
    return when {
        hour < 5 -> "Good night"
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        hour < 21 -> "Good evening"
        else -> "Good night"
    }
}

@Composable
private fun ChatPreviewCard(recent: List<ChatMessage>, onOpenChat: () -> Unit) {
    GlassCard {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenChat)
                    .padding(vertical = 6.dp),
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
    val transition = rememberInfiniteTransition(label = "mic-pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic-pulse-scale"
    )

    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size((116f * pulse).dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                (if (listening) Purple else Cyan).copy(alpha = 0.30f),
                                Color.Transparent
                            ),
                        )
                    )
            )
            Box(
                Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(if (listening) Purple else Cyan, Color.Transparent)
                        )
                    )
                    .border(
                        2.dp,
                        if (listening) Purple.copy(alpha = 0.85f) else Cyan.copy(alpha = 0.85f),
                        CircleShape
                    )
                    .clickable(onClick = onTalk),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Mic,
                    contentDescription = if (listening) "Stop listening" else "Talk to Monika",
                    tint = if (listening) Purple else Cyan,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (listening) "Listening… tap to stop" else "Tap to speak · Hey Moni / Monika",
            color = TextDim.copy(alpha = 0.9f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
    }
}

private data class ForecastDay(val day: String, val temp: Int, val icon: ImageVector)

@Composable
private fun WeatherCard(onClick: () -> Unit) {
    val forecast = listOf(
        ForecastDay("WED", 24, Icons.Filled.Cloud),
        ForecastDay("THU", 26, Icons.Filled.WbSunny),
        ForecastDay("FRI", 25, Icons.Filled.WbSunny),
        ForecastDay("SAT", 23, Icons.Filled.Cloud),
        ForecastDay("SUN", 22, Icons.Filled.WbTwilight)
    )
    GlassCard {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
        ) {
            Text("WEATHER", color = TextDim.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("24°", color = TextMain, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.Cloud, contentDescription = null, tint = Cyan.copy(alpha = 0.9f))
            }
            Text("Partly Cloudy", color = TextDim.copy(alpha = 0.9f), fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                forecast.forEach { day ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(day.day, color = TextDim.copy(alpha = 0.8f), fontSize = 9.sp)
                        Icon(
                            day.icon,
                            contentDescription = null,
                            tint = Cyan.copy(alpha = 0.8f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text("${day.temp}°", color = TextMain, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AiInsightsCard(onClick: () -> Unit) {
    GlassCard {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
        ) {
            Text("AI INSIGHTS", color = TextDim.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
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
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Productivity", color = TextDim.copy(alpha = 0.9f), fontSize = 11.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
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
private fun ScheduleCard(onSelect: (ScheduleItem) -> Unit) {
    val items = listOf(
        ScheduleItem("09:00", "Team Stand-up", "30 min", Cyan),
        ScheduleItem("10:30", "Project Review", "1 hr", Purple),
        ScheduleItem("14:00", "Client Meeting", "1 hr", Orange),
        ScheduleItem("16:30", "Design Feedback", "30 min", Green)
    )
    GlassCard {
        Column {
            SectionTitle("Today's Schedule")
            items.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(item) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(width = 3.dp, height = 28.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(item.tag)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(item.time, color = TextDim.copy(alpha = 0.9f), fontSize = 11.sp, modifier = Modifier.widthIn(min = 44.dp))
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(item.duration, color = TextDim.copy(alpha = 0.9f), fontSize = 11.sp)
                }
            }
        }
    }
}

private data class ToolItem(
    val label: String,
    val description: String,
    val prompt: String,
    val icon: ImageVector
)

private val toolItems = listOf(
    ToolItem(
        "Summarize",
        "Turn long text into clear bullets",
        "Let's summarize. Ask me to paste the text, then summarize it in clear bullet points.",
        Icons.Filled.Summarize
    ),
    ToolItem(
        "Translate",
        "Translate naturally between languages",
        "I want to translate something. Ask me for the text and target language, then translate it naturally.",
        Icons.Filled.Translate
    ),
    ToolItem(
        "Write",
        "Draft and improve your message",
        "Help me write a polished message. Ask me for the goal, audience and tone, then draft it.",
        Icons.Filled.Edit
    ),
    ToolItem(
        "Analyze",
        "Find patterns and useful insights",
        "Act as an analyst. Ask me for the data or topic, then identify patterns, risks and useful insights.",
        Icons.Filled.Insights
    ),
    ToolItem(
        "Design",
        "Create a practical design direction",
        "Act as a UI designer. Ask me for the product and constraints, then suggest a practical design direction.",
        Icons.Filled.DesignServices
    ),
    ToolItem(
        "Code",
        "Build, debug and explain code",
        "Act as a coding assistant. Ask me for the language, code and expected behavior, then help me build or debug it.",
        Icons.Filled.Code
    )
)

@Composable
private fun AiToolsGrid(onUse: (String) -> Unit) {
    GlassCard {
        Column {
            SectionTitle("AI Tools")
            Spacer(Modifier.height(14.dp))
            toolItems.chunked(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { tool ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.10f),
                                            Color.White.copy(alpha = 0.02f)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    Purple.copy(alpha = 0.30f),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { onUse(tool.label) }
                                .padding(vertical = 14.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                tool.icon,
                                contentDescription = tool.label,
                                tint = Cyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(tool.label, color = TextMain, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

private data class Shortcut(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val icon: ImageVector
)

@Composable
private fun ShortcutsCard(onUse: (String) -> Unit) {
    val items = listOf(
        Shortcut(
            "Meeting Summary",
            "Summarize your meeting notes",
            "Let's summarize a meeting. Ask me to paste my meeting notes, then produce decisions, action items and owners.",
            Icons.Filled.Summarize
        ),
        Shortcut(
            "Email Assistant",
            "Draft a professional email",
            "Help me draft a professional email. Ask me for the recipient, purpose and tone, then write the draft.",
            Icons.Filled.Email
        ),
        Shortcut(
            "Study Helper",
            "Explain any topic simply",
            "Act as a patient study tutor. Ask me for the topic and current level, then explain it with a simple example.",
            Icons.Filled.MenuBook
        ),
        Shortcut(
            "Plan My Day",
            "Schedule and prioritize tasks",
            "Help me plan my day. Ask me for my tasks, deadlines and available time, then prioritize them into a schedule.",
            Icons.Filled.Bolt
        )
    )
    GlassCard {
        Column {
            SectionTitle("Smart Shortcuts")
            Spacer(Modifier.height(14.dp))
            items.forEach { shortcut ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onUse(shortcut.title) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Purple.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            shortcut.icon,
                            contentDescription = shortcut.title,
                            tint = Purple,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(shortcut.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(shortcut.subtitle, color = TextDim.copy(alpha = 0.9f), fontSize = 11.sp)
                    }
                    Text("→", color = Cyan, fontSize = 16.sp)
                }
            }
        }
    }
}

private data class Device(
    val name: String,
    val status: String,
    val icon: ImageVector,
    val online: Boolean
)

@Composable
private fun ConnectedDevicesCard(
    devices: List<Device>,
    onToggle: (Device) -> Unit
) {
    GlassCard {
        Column {
            SectionTitle("Connected Devices")
            Spacer(Modifier.height(14.dp))
            devices.forEach { device ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onToggle(device) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        device.icon,
                        contentDescription = device.name,
                        tint = TextMain.copy(alpha = 0.9f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(device.name, color = TextMain, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (device.online) Green else TextDim)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(device.status, color = TextDim.copy(alpha = 0.9f), fontSize = 11.sp)
                }
            }
            Text(
                "Tap a device to connect or disconnect.",
                color = TextDim.copy(alpha = 0.75f),
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

private data class TrendingItem(val title: String, val meta: String, val icon: ImageVector)

@Composable
private fun TrendingCard(onSelect: (String, String) -> Unit) {
    val items = listOf(
        TrendingItem("AI in Everyday Life", "Tech · 5 min read", Icons.Filled.Psychology),
        TrendingItem("The Future of Work", "Business · 8 min read", Icons.Filled.TrendingUp),
        TrendingItem("Mindful Productivity", "Lifestyle · 4 min read", Icons.Filled.Insights)
    )
    GlassCard {
        Column {
            SectionTitle("Trending For You")
            Spacer(Modifier.height(14.dp))
            items.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(item.title, item.meta) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Cyan.copy(0.35f), Purple.copy(0.35f))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(item.icon, contentDescription = null, tint = TextMain, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(item.meta, color = TextDim.copy(alpha = 0.9f), fontSize = 11.sp)
                    }
                    Text("→", color = Cyan)
                }
            }
        }
    }
}

@Composable
private fun ToolsScreen(
    listening: Boolean = false,
    onTalk: () -> Unit = {},
    onToolPrompt: (String) -> Unit,
    onSectionChange: (AppSection) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(
                ScreenBackground
            )
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            state = rememberLazyListState(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text("AI Workspace", color = TextMain, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Choose a tool and Monika will start the right workflow.",
                        color = TextDim.copy(alpha = 0.9f),
                        fontSize = 14.sp
                    )
                }
            }
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Purple.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Purple)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Hugging Face model", color = TextMain, fontWeight = FontWeight.SemiBold)
                            Text("DeepSeek V4.1 Flash · private Worker proxy", color = TextDim.copy(alpha = 0.9f), fontSize = 12.sp)
                        }
                    }
                }
            }
            items(toolItems.chunked(2)) { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    row.forEach { tool ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(GlassFill)
                                .border(1.dp, GlassEdge, RoundedCornerShape(20.dp))
                                .clickable { onToolPrompt(tool.prompt) }
                                .padding(18.dp)
                        ) {
                            Icon(tool.icon, contentDescription = null, tint = Cyan, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(tool.label, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Text(tool.description, color = TextDim.copy(alpha = 0.9f), fontSize = 12.sp)
                            Spacer(Modifier.height(12.dp))
                            Text("Start →", color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        BottomBar(
            selected = AppSection.TOOLS,
            listening = listening,
            onMic = onTalk,
            onHome = { onSectionChange(AppSection.HOME) },
            onChat = { onSectionChange(AppSection.HOME) },
            onTools = { onSectionChange(AppSection.TOOLS) },
            onProfile = { onSectionChange(AppSection.PROFILE) }
        )
    }
}

@Composable
private fun ProfileScreen(
    listening: Boolean = false,
    onTalk: () -> Unit = {},
    userName: String,
    voiceEnabled: Boolean,
    onVoiceEnabledChange: (Boolean) -> Unit,
    onTestVoice: () -> Unit,
    onClearChat: () -> Unit,
    onSectionChange: (AppSection) -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var session by remember { mutableStateOf(SessionStore.load(context)) }

    Column(
        Modifier
            .fillMaxSize()
            .background(
                ScreenBackground
            )
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            state = rememberLazyListState(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(Cyan, Purple))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("${timeOfDayGreeting()}, sir", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("Monika profile & preferences", color = TextDim.copy(alpha = 0.9f), fontSize = 13.sp)
                    }
                }
            }
            item { AuthCard(session) { session = SessionStore.load(context) } }
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = Purple, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Device Voice (Free)", color = TextMain, fontWeight = FontWeight.SemiBold)
                            Text("Android TTS · female voice", color = TextDim.copy(alpha = 0.9f), fontSize = 12.sp)
                        }
                        Switch(
                            checked = voiceEnabled,
                            onCheckedChange = onVoiceEnabledChange
                        )
                    }
                }
            }
            item {
                GlassCard {
                    Column {
                        SectionTitle("Voice")
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Monika uses your device's built-in text-to-speech for replies. No API cost.",
                            color = TextDim.copy(alpha = 0.9f),
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Purple.copy(alpha = 0.18f))
                                .clickable(onClick = onTestVoice)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = Purple)
                            Spacer(Modifier.width(12.dp))
                            Text("Test Monika's voice", color = TextMain, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            item {
                GlassCard {
                    Column {
                        SectionTitle("AI & Privacy")
                        Spacer(Modifier.height(12.dp))
                        ProfileRow("AI engine", "Groq, via Monika Worker")
                        ProfileRow("Voice engine", "Android Device TTS (Free)")
                        ProfileRow("Credentials", "Stored only in Cloudflare Worker")
                        ProfileRow("Connection", "Encrypted HTTPS")
                    }
                }
            }
            item {
                GlassCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { confirmClear = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = Orange)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Clear conversation", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text("Remove all messages from this device", color = TextDim.copy(alpha = 0.9f), fontSize = 11.sp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        BottomBar(
            selected = AppSection.PROFILE,
            listening = listening,
            onMic = onTalk,
            onHome = { onSectionChange(AppSection.HOME) },
            onChat = { onSectionChange(AppSection.HOME) },
            onTools = { onSectionChange(AppSection.TOOLS) },
            onProfile = { onSectionChange(AppSection.PROFILE) }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear conversation?", color = TextMain) },
            text = { Text("This removes the current chat history from this device.", color = TextDim.copy(alpha = 0.9f)) },
            confirmButton = {
                TextButton(onClick = {
                    onClearChat()
                    confirmClear = false
                }) { Text("Clear", color = Orange) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = TextDim.copy(alpha = 0.9f)) }
            }
        )
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = TextDim.copy(alpha = 0.9f), fontSize = 12.sp, modifier = Modifier.width(92.dp))
        Text(
            value,
            color = TextMain,
            fontSize = 12.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ChatScreen(
    messages: List<ChatMessage>,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    voiceEnabled: Boolean,
    onVoiceEnabledChange: (Boolean) -> Unit,
    listening: Boolean,
    onTalk: () -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    val waitingForReply = messages.lastOrNull()?.fromUser == true

    Column(
        Modifier
            .fillMaxSize()
            .background(
                ScreenBackground
            )
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Cyan.copy(alpha = 0.15f))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Cyan)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Chat with Monika",
                    color = TextMain,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text("Groq · Device Voice", color = TextDim.copy(alpha = 0.9f), fontSize = 10.sp)
            }
            Icon(Icons.Filled.CheckCircle, contentDescription = "Connected", tint = Green, modifier = Modifier.size(18.dp))
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Column {
                        Text(
                            "Say hi to Monika or start with a prompt.",
                            color = TextDim.copy(alpha = 0.9f),
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        listOf(
                            "Plan my day" to "Help me plan my day. Ask me for my tasks, deadlines and available time.",
                            "Summarize text" to "Let's summarize. Ask me to paste the text, then summarize it clearly.",
                            "Teach me" to "Act as a patient tutor. Ask me for the topic, then explain it simply."
                        ).forEach { (label, prompt) ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(GlassFill)
                                    .border(1.dp, GlassEdge, RoundedCornerShape(14.dp))
                                    .clickable { draft = prompt }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Text(label, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }
            items(messages.size) { index -> ChatBubble(messages[index]) }
            if (waitingForReply) {
                item {
                    Text(
                        "Monika is thinking…",
                        color = Purple,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f),
                maxLines = 4,
                placeholder = { Text("Message Monika…", color = TextDim.copy(alpha = 0.8f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextMain,
                    unfocusedTextColor = TextMain,
                    focusedBorderColor = Cyan,
                    unfocusedBorderColor = Cyan.copy(alpha = 0.35f),
                    cursorColor = Cyan
                )
            )
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        if (draft.isNotBlank()) Cyan else Color(0xFF1E293B)
                    )
                    .clickable(enabled = draft.isNotBlank()) {
                        val text = draft.trim()
                        if (text.isNotEmpty()) {
                            onSend(text)
                            draft = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Send, contentDescription = "Send", tint = Color.White)
            }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Cyan.copy(0.20f), Purple.copy(0.20f))
                        )
                    )
                    .border(
                        1.dp,
                        if (listening) Purple.copy(alpha = 0.8f) else Cyan.copy(alpha = 0.4f),
                        RoundedCornerShape(22.dp)
                    )
                    .clickable(onClick = onTalk),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Mic,
                    contentDescription = "Voice input",
                    tint = if (listening) Purple else Cyan,
                    modifier = Modifier.size(24.dp)
                )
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
                .widthIn(max = 292.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (message.fromUser) Purple.copy(alpha = 0.25f) else CardBg)
                .border(
                    1.dp,
                    (if (message.fromUser) Purple else Cyan).copy(alpha = 0.35f),
                    RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(message.text, color = TextMain, fontSize = 14.sp)
        }
    }
}

@Composable
private fun BottomBar(
    selected: AppSection,
    onHome: () -> Unit,
    onChat: () -> Unit,
    onTools: () -> Unit,
    onProfile: () -> Unit,
    listening: Boolean = false,
    onMic: () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(GlassFill)
            .border(
                1.dp,
                GlassEdge,
                RoundedCornerShape(28.dp)
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem("Home", Icons.Filled.Home, selected == AppSection.HOME, onHome)
        NavItem("Chat", Icons.Filled.Chat, false, onChat)
        MicNavButton(listening, onMic)
        NavItem("Tools", Icons.Filled.AutoAwesome, selected == AppSection.TOOLS, onTools)
        NavItem("Profile", Icons.Filled.Person, selected == AppSection.PROFILE, onProfile)
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(
        targetValue = if (active) Cyan else TextDim.copy(alpha = 0.8f),
        animationSpec = tween(220),
        label = "nav-color"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .padding(vertical = 4.dp, horizontal = 8.dp)
            .clickable(onClick = onClick)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun InfoAlertDialog(dialog: InfoDialog, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialog.title, color = TextMain) },
        text = { Text(dialog.body, color = TextDim.copy(alpha = 0.9f)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK", color = Cyan) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = TextDim.copy(alpha = 0.9f)) }
        }
    )
}


// -----------------------------------------------------------
// Live home data: weather, calendar meetings, phone status
// -----------------------------------------------------------

@Composable
private fun rememberLiveHome(): LiveHomeState {
    val context = LocalContext.current
    var weather by remember { mutableStateOf<LiveWeather?>(null) }
    var meetings by remember { mutableStateOf<LiveMeetings?>(null) }
    var device by remember { mutableStateOf(RealData.deviceStatus(context)) }
    var refreshTick by remember { mutableStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            RealData.permissionsToRequest()
        )
    }

    LaunchedEffect(refreshTick) {
        meetings = withContext(Dispatchers.IO) { RealData.loadMeetings(context) }
        weather = withContext(Dispatchers.IO) {
            RealData.lastKnownLocation(context)?.let { loc ->
                RealData.fetchWeather(loc.latitude, loc.longitude)
            }
        }
        device = RealData.deviceStatus(context)
    }

    return LiveHomeState(weather, meetings, device)
}

@Composable
private fun LiveWeatherCard(weather: LiveWeather?, onClick: () -> Unit) {
    GlassCard {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
        ) {
            Text("WEATHER", color = TextDim.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            if (weather == null) {
                Text(
                    "Allow location to see the weather here.",
                    color = TextDim.copy(alpha = 0.9f),
                    fontSize = 12.sp
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${weather.temp}°", color = TextMain, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Icon(weatherIcon(weather.code), contentDescription = null, tint = Cyan.copy(alpha = 0.9f))
                }
                Text(weatherLabel(weather.code), color = TextDim.copy(alpha = 0.9f), fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    weather.days.forEach { day ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(day.label, color = TextDim.copy(alpha = 0.8f), fontSize = 9.sp)
                            Icon(
                                weatherIcon(day.code),
                                contentDescription = null,
                                tint = Cyan.copy(alpha = 0.8f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text("${day.temp}°", color = TextMain, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveInsightsCard(meetings: LiveMeetings?, onClick: () -> Unit) {
    GlassCard {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
        ) {
            Text("MEETINGS TODAY", color = TextDim.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            if (meetings == null) {
                Text(
                    "Allow calendar access to see your meetings.",
                    color = TextDim.copy(alpha = 0.9f),
                    fontSize = 12.sp
                )
            } else {
                Text("${meetings.todayCount}", color = TextMain, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${meetings.todayMinutes} min scheduled",
                    color = TextDim.copy(alpha = 0.9f),
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(compareText(meetings), color = trendColor(meetings), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun LiveScheduleCard(meetings: LiveMeetings?, onSelect: (LiveEvent) -> Unit) {
    val bars = listOf(Cyan, Purple, Orange, Green)
    GlassCard {
        Column {
            SectionTitle("Today's Schedule")
            when {
                meetings == null -> Text(
                    "Allow calendar access to see today's events.",
                    color = TextDim.copy(alpha = 0.9f),
                    fontSize = 12.sp
                )
                meetings.events.isEmpty() -> Text(
                    "No events in your calendar today.",
                    color = TextDim.copy(alpha = 0.9f),
                    fontSize = 12.sp
                )
                else -> meetings.events.take(6).forEachIndexed { index, event ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(event) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(width = 3.dp, height = 28.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(bars[index % bars.size])
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            formatClock(event.startMillis),
                            color = TextDim.copy(alpha = 0.9f),
                            fontSize = 11.sp,
                            modifier = Modifier.widthIn(min = 44.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            event.title,
                            color = TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(durationText(event), color = TextDim.copy(alpha = 0.9f), fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveDeviceCard(device: LiveDevice) {
    GlassCard {
        Column {
            SectionTitle("Devices")
            Spacer(Modifier.height(6.dp))
            DeviceRow("Battery (phone)", device.batteryPercent?.let { "$it%" } ?: "Unknown")
            Spacer(Modifier.height(6.dp))
            DeviceRow("Network", device.network)
            Spacer(Modifier.height(6.dp))
            DeviceRow(
                "Bluetooth",
                when (device.bluetoothOn) {
                    true -> "On"
                    false -> "Off"
                    null -> "Permission needed"
                }
            )
            Spacer(Modifier.height(6.dp))
            DeviceRow(
                "Connected",
                if (device.connectedBluetooth.isEmpty()) "No Bluetooth device"
                else device.connectedBluetooth.joinToString(", ")
            )
        }
    }
}

@Composable
private fun DeviceRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextDim, fontSize = 13.sp)
        Text(value, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

private fun weatherIcon(code: Int): ImageVector = when (code) {
    0, 1 -> Icons.Filled.WbSunny
    in 51..67, in 80..82 -> Icons.Filled.WaterDrop
    in 71..77 -> Icons.Filled.AcUnit
    in 95..99 -> Icons.Filled.Thunderstorm
    else -> Icons.Filled.Cloud
}

private fun weatherLabel(code: Int): String = when (code) {
    0 -> "Clear"
    1 -> "Mainly clear"
    2 -> "Partly cloudy"
    3 -> "Overcast"
    45, 48 -> "Fog"
    in 51..57 -> "Drizzle"
    in 61..67 -> "Rain"
    in 71..77 -> "Snow"
    in 80..82 -> "Showers"
    in 95..99 -> "Thunderstorm"
    else -> "Cloudy"
}

private fun compareText(m: LiveMeetings): String {
    val today = m.todayMinutes
    val yesterday = m.yesterdayMinutes
    return when {
        today == 0 && yesterday == 0 -> "No meetings today or yesterday"
        yesterday == 0 -> "No meetings yesterday"
        else -> {
            val pct = ((today - yesterday) * 100) / yesterday
            (if (pct >= 0) "+" else "") + "$pct% vs yesterday"
        }
    }
}

private fun trendColor(m: LiveMeetings): Color =
    if (m.todayMinutes >= m.yesterdayMinutes) Green else Orange

private fun formatClock(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

private fun durationText(e: LiveEvent): String {
    if (e.allDay) return "All day"
    val minutes = ((e.endMillis - e.startMillis) / 60000L).toInt()
    return when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} hr"
        else -> "${minutes / 60} hr ${minutes % 60} min"
    }
}

private fun weatherDetail(w: LiveWeather?): String {
    if (w == null) return "Location is off or not granted, so the weather cannot be loaded."
    return buildString {
        append("${weatherLabel(w.code)} · ${w.temp}°C now\n\n")
        w.days.forEach { append("${it.label}: ${it.temp}°C max\n") }
        append("\nSource: Open-Meteo, using your last known location.")
    }
}

private fun insightDetail(m: LiveMeetings?): String {
    if (m == null) return "Calendar access is off."
    return "Meetings today: ${m.todayCount} (${m.todayMinutes} min)\n" +
        "Yesterday: ${m.yesterdayMinutes} min\n\n" +
        "These numbers come from your calendar. Nothing is estimated."
}

private fun eventDetail(e: LiveEvent): String =
    "${formatClock(e.startMillis)} · ${durationText(e)}\n\nFrom your calendar."


// -----------------------------------------------------------
// Working tools: each one asks for real input, then sends a
// complete prompt to Moni. Email opens the phone's email app.
// -----------------------------------------------------------

private data class ToolField(
    val key: String,
    val hint: String,
    val singleLine: Boolean = false,
    val optional: Boolean = false
)

private data class ToolSpec(
    val title: String,
    val fields: List<ToolField>,
    val isEmail: Boolean = false,
    val build: (Map<String, String>) -> String
)

private fun toolSpecFor(key: String, live: LiveHomeState): ToolSpec? = when (key) {
    "Summarize" -> ToolSpec(
        title = "Summarize",
        fields = listOf(ToolField("text", "Paste the text to summarize")),
        build = { v -> "Summarize the following into clear bullet points:\n\n${v["text"].orEmpty()}" }
    )
    "Translate" -> ToolSpec(
        title = "Translate",
        fields = listOf(
            ToolField("text", "Text to translate"),
            ToolField("to", "Target language, e.g. Hindi", singleLine = true)
        ),
        build = { v -> "Translate the following into ${v["to"].orEmpty()}, naturally:\n\n${v["text"].orEmpty()}" }
    )
    "Write" -> ToolSpec(
        title = "Write",
        fields = listOf(
            ToolField("goal", "What do you want to write?"),
            ToolField("tone", "Tone, e.g. polite and friendly", singleLine = true)
        ),
        build = { v ->
            "Draft a polished message. Goal: ${v["goal"].orEmpty()}. Tone: ${v["tone"].orEmpty()}. Keep it concise."
        }
    )
    "Analyze" -> ToolSpec(
        title = "Analyze",
        fields = listOf(ToolField("data", "Paste data or describe the topic")),
        build = { v ->
            "Analyze this and list the patterns, risks and useful insights:\n\n${v["data"].orEmpty()}"
        }
    )
    "Design" -> ToolSpec(
        title = "Design",
        fields = listOf(ToolField("product", "What is the product or screen?")),
        build = { v ->
            "Suggest a practical UI design direction for: ${v["product"].orEmpty()}. " +
                "Include layout, colors and key components."
        }
    )
    "Code" -> ToolSpec(
        title = "Code",
        fields = listOf(ToolField("task", "Describe the task and paste code if any")),
        build = { v ->
            "Help me with this coding task. Explain the fix or the code clearly:\n\n${v["task"].orEmpty()}"
        }
    )
    "Meeting Summary" -> ToolSpec(
        title = "Meeting Summary",
        fields = listOf(ToolField("notes", "Paste your meeting notes")),
        build = { v ->
            "Summarize these meeting notes: decisions, action items with owners, and next steps.\n\n" +
                v["notes"].orEmpty()
        }
    )
    "Email Assistant" -> ToolSpec(
        title = "Email Assistant",
        isEmail = true,
        fields = listOf(
            ToolField("to", "Recipient email", singleLine = true),
            ToolField("subject", "Subject", singleLine = true),
            ToolField("purpose", "What should the email say?")
        ),
        build = { v ->
            "Draft a professional email. To: ${v["to"].orEmpty()}. Subject: ${v["subject"].orEmpty()}. " +
                "Purpose: ${v["purpose"].orEmpty()}. Keep it polite and concise."
        }
    )
    "Study Helper" -> ToolSpec(
        title = "Study Helper",
        fields = listOf(
            ToolField("topic", "Topic", singleLine = true),
            ToolField("level", "Your level, e.g. beginner", singleLine = true)
        ),
        build = { v ->
            "Explain ${v["topic"].orEmpty()} simply for a ${v["level"].orEmpty()}. " +
                "Use short steps and one example."
        }
    )
    "Plan My Day" -> {
        val events = live.meetings?.events.orEmpty()
        val calendar = if (events.isEmpty()) {
            "no events in my calendar today"
        } else {
            events.joinToString("; ") { "${formatClock(it.startMillis)} ${it.title} (${durationText(it)})" }
        }
        ToolSpec(
            title = "Plan My Day",
            fields = listOf(ToolField("tasks", "Tasks, deadlines and free time (optional)", optional = true)),
            build = { v ->
                "Plan my day. Today's calendar: $calendar. My tasks: " +
                    v["tasks"].orEmpty().ifBlank { "none given" } +
                    ". Give a time-blocked plan and prioritize."
            }
        )
    }
    else -> null
}

@Composable
private fun ToolInputDialog(spec: ToolSpec, onSend: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val values = remember(spec.title) { mutableStateMapOf<String, String>() }
    val ready = spec.fields.all { it.optional || !values[it.key].isNullOrBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(spec.title, color = TextMain) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                spec.fields.forEach { field ->
                    OutlinedTextField(
                        value = values[field.key].orEmpty(),
                        onValueChange = { values[field.key] = it },
                        label = { Text(field.hint, fontSize = 12.sp) },
                        singleLine = field.singleLine,
                        minLines = if (field.singleLine) 1 else 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = { onSend(spec.build(values.toMap())) }) {
                Text("Ask Moni", color = if (ready) Cyan else TextDim)
            }
        },
        dismissButton = {
            Row {
                if (spec.isEmail) {
                    TextButton(enabled = ready, onClick = { openEmailApp(context, values.toMap()) }) {
                        Text("Open in Email", color = if (ready) Cyan else TextDim)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = TextDim.copy(alpha = 0.9f))
                }
            }
        }
    )
}

private fun openEmailApp(context: Context, values: Map<String, String>) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(values["to"].orEmpty()))
        putExtra(Intent.EXTRA_SUBJECT, values["subject"].orEmpty())
        putExtra(Intent.EXTRA_TEXT, values["purpose"].orEmpty())
    }
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No email app found on this phone.", Toast.LENGTH_LONG).show()
    }
}


@Composable
private fun MicNavButton(listening: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(
        targetValue = if (listening) Purple else Cyan,
        animationSpec = tween(220),
        label = "mic-nav"
    )
    Box(
        Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(fill, Color(0xFF0E7490))))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (listening) Icons.Filled.Stop else Icons.Filled.Mic,
            contentDescription = if (listening) "Stop listening" else "Talk to Monika",
            tint = Color.White,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
private fun AuthCard(session: AccountSession?, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("login") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    GlassCard {
        Column {
            if (session != null) {
                SectionTitle("Account")
                Spacer(Modifier.height(10.dp))
                Text(
                    "Signed in as ${session.username}",
                    color = TextMain,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Orange.copy(alpha = 0.16f))
                        .clickable(enabled = !busy) {
                            busy = true
                            scope.launch {
                                withContext(Dispatchers.IO) { AuthApi.logout(session.token) }
                                SessionStore.clear(context)
                                busy = false
                                onChanged()
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Logout, contentDescription = null, tint = Orange)
                    Spacer(Modifier.width(12.dp))
                    Text("Log out", color = TextMain, fontWeight = FontWeight.Medium)
                }
            } else {
                SectionTitle(if (mode == "login") "Log in" else "Create account")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("login" to "Log in", "register" to "Register").forEach { (key, label) ->
                        TextButton(onClick = {
                            mode = key
                            message = null
                        }) {
                            Text(label, color = if (mode == key) Cyan else TextDim)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (at least 8 characters)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                message?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Orange, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Purple.copy(alpha = 0.22f))
                        .clickable(enabled = !busy && username.isNotBlank() && password.isNotBlank()) {
                            busy = true
                            message = null
                            scope.launch {
                                val name = username.trim()
                                val pass = password
                                val result = withContext(Dispatchers.IO) {
                                    if (mode == "login") AuthApi.login(name, pass)
                                    else AuthApi.signup(name, pass)
                                }
                                busy = false
                                val saved = result.session
                                if (saved != null) {
                                    SessionStore.save(context, saved)
                                    password = ""
                                    onChanged()
                                } else {
                                    message = result.error
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when {
                            busy -> "Please wait..."
                            mode == "login" -> "Log in"
                            else -> "Create account"
                        },
                        color = TextMain,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
