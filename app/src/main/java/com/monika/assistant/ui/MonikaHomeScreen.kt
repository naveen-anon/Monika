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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monika.assistant.ChatMessage

private val Bg = Color(0xFF070B14)
private val CardBg = Color(0xE6121A2E)
private val Cyan = Color(0xFF00D4FF)
private val Purple = Color(0xFF8B5CFF)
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
        ChatScreen(
            messages = messages,
            onBack = onBackFromChat,
            onSend = onSendText
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg, Color(0xFF0A1020))))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { GreetingCard(userName) }
            item { CharacterHero(listening, statusLine) }
            item { MicOrb(listening, onTalk) }
            item { AiToolsGrid() }
            item { ShortcutsCard() }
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
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "← Back",
                color = Cyan,
                fontSize = 14.sp,
                modifier = Modifier.clickable(onClick = onBack).padding(8.dp)
            )
            Spacer(Modifier.height(1.dp))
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
                    Text(
                        "Say hi to Monika or type a message below.",
                        color = TextDim,
                        fontSize = 13.sp
                    )
                }
            }
            items(messages.size) { index ->
                val msg = messages[index]
                ChatBubble(msg)
            }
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
private fun CharacterHero(listening: Boolean, statusLine: String) {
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
            Text(
                "AI ASSISTANT",
                color = Cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .size(210.dp)
                .border(
                    width = 2.dp,
                    brush = Brush.sweepGradient(listOf(Cyan, Purple, Cyan)),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(170.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1B4A6E), Color(0xFF0C1A30))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "M",
                    color = Cyan,
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (listening) "I'm listening..." else "Good day. How can I help you today?",
            color = TextMain,
            fontSize = 13.sp
        )
        Text(statusLine, color = TextDim, fontSize = 11.sp)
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
                        listOf(
                            if (listening) Purple else Cyan,
                            Color(0xFF0A1020)
                        )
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
            if (listening) "Listening... Tap to stop" else "Tap to speak · Hey Moni / Monika",
            color = TextDim,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun AiToolsGrid() {
    val tools = listOf(
        "Summarize", "Translate", "Write",
        "Analyze", "Design", "Code"
    )
    GlassCard {
        Column {
            Text("AI Tools", color = TextMain, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            tools.chunked(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { label ->
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF18233A))
                                .border(1.dp, Purple.copy(0.35f), RoundedCornerShape(12.dp))
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = TextMain, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ShortcutsCard() {
    val items = listOf(
        "Meeting Summary" to "Summarize your meeting",
        "Email Assistant" to "Draft a professional email",
        "Study Helper" to "Explain any topic",
        "Plan My Day" to "Schedule and prioritize"
    )
    GlassCard {
        Column {
            Text("Smart Shortcuts", color = TextMain, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            items.forEach { (title, sub) ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Text(title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(sub, color = TextDim, fontSize = 11.sp)
                }
            }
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
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xF0101624))
            .border(1.dp, Cyan.copy(0.2f), RoundedCornerShape(24.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem("Home", onHome)
        NavItem("Chat", onChat)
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
        NavItem("Tools", onTools)
        NavItem("Profile", onProfile)
    }
}

@Composable
private fun NavItem(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = TextDim,
        fontSize = 11.sp,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(8.dp)
    )
}
