package com.example.aurex.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.aurex.data.ActionStep
import com.example.aurex.data.ChatLog
import com.example.aurex.data.SavedWorkflow
import com.example.aurex.service.AurexDeviceAdminReceiver
import kotlinx.coroutines.launch

// Color Scheme Palette
val CyberDarkBg = Color(0xFF0F1113)
val CyberCardBg = Color(0xFF1C1B1F)
val CyberCyan = Color(0xFFD0BCFF)
val CyberMagenta = Color(0xFFEFB8C8)
val CyberGold = Color(0xFFEFB8C8)
val CyberGray = Color(0xFF909094)
val CyberBorder = Color(0xFF44474E)
val CyberHeaderBg = Color(0xFF2F3033)
val CyberBottomBg = Color(0xFF1A1C1E)
val CyberDeepPurple = Color(0xFF381E72)

@Composable
fun DashboardScreen(viewModel: AurexViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    // ViewModel states
    val logs by viewModel.chatLogs.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val workflows by viewModel.workflows.collectAsStateWithLifecycle()
    val state by viewModel.assistantState.collectAsStateWithLifecycle()
    val currentStep by viewModel.currentExecutingStep.collectAsStateWithLifecycle()
    val currentThought by viewModel.currentThought.collectAsStateWithLifecycle()
    val wakeWordStatus by viewModel.wakeWordStatus.collectAsStateWithLifecycle()
    val isWakeWordActive by viewModel.isWakeWordActive.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionStatus.collectAsStateWithLifecycle()

    var activeTab by remember { mutableIntStateOf(0) } // 0: Chat, 1: Workflows, 2: System Status
    var inputText by remember { mutableStateOf("") }

    // Auto-refresh permissions when view displays
    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CyberDarkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "AUREX SYSTEM",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CyberCyan,
                        letterSpacing = 1.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "AI-NATIVE SYSTEM INTERFACE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = CyberGray,
                        letterSpacing = 1.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                
                // Voice Wake Engine Toggle Indicator
                IconButton(
                    onClick = { viewModel.toggleWakeWordEngine() },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isWakeWordActive) CyberCyan.copy(alpha = 0.15f) else CyberCardBg)
                        .border(1.dp, if (isWakeWordActive) CyberCyan else CyberGray.copy(alpha = 0.5f), CircleShape)
                        .testTag("wake_word_toggle")
                ) {
                    Icon(
                        imageVector = if (isWakeWordActive) Icons.Default.Face else Icons.Default.Lock,
                        contentDescription = "Toggle Wake Word Engine",
                        tint = if (isWakeWordActive) CyberCyan else CyberGray
                    )
                }
            }

            // Waveform Visualizer
            AssistantVisualizer(state = state, currentStep = currentStep)

            // Current state status banner
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                color = CyberCardBg,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "STATUS: ${state.name}",
                            color = when(state) {
                                AssistantState.IDLE -> CyberCyan
                                AssistantState.LISTENING -> CyberMagenta
                                AssistantState.THINKING -> CyberGold
                                AssistantState.SPEAKING -> CyberCyan
                                AssistantState.EXECUTING_ACTIONS -> CyberGold
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (isWakeWordActive) "WAKE ACTIVE" else "WAKE INACTIVE",
                            color = if (isWakeWordActive) CyberCyan else CyberGray,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (currentThought.isNotBlank() && state == AssistantState.THINKING) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "THOUGHT: $currentThought",
                            color = CyberGray,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (currentStep != null && state == AssistantState.EXECUTING_ACTIONS) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            color = CyberGold,
                            trackColor = CyberCardBg,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "RUNNING ACTION: ${currentStep?.type} -> ${currentStep?.param}",
                            color = CyberGold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Tab Bar
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = Color.Transparent,
                contentColor = CyberCyan,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[activeTab]),
                        color = CyberCyan
                    )
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("AI CHAT", fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("WORKFLOWS", fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("SYSTEM", fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
                )
            }

            // Display Tab Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    0 -> ChatTabContent(
                        logs = logs,
                        memories = memories,
                        inputText = inputText,
                        onInputChanged = { inputText = it },
                        onSend = {
                            viewModel.sendMessage(inputText)
                            inputText = ""
                        },
                        onClear = { viewModel.clearConversation() }
                    )
                    1 -> WorkflowsTabContent(
                        workflows = workflows,
                        onTrigger = { viewModel.triggerWorkflow(it) },
                        onAddCustom = { name, desc, steps -> viewModel.addCustomWorkflow(name, desc, steps) }
                    )
                    2 -> SystemStatusTabContent(
                        permissions = permissions,
                        wakeWordStatus = wakeWordStatus,
                        onRefresh = { viewModel.refreshPermissions() },
                        context = context
                    )
                }
            }
        }
    }
}

@Composable
fun AssistantVisualizer(state: AssistantState, currentStep: ActionStep?) {
    // Dynamic animations depending on state
    val infiniteTransition = rememberInfiniteTransition(label = "Visualizer")
    
    // Animate heights of the 5 bars based on state
    val bar1Height by infiniteTransition.animateFloat(
        initialValue = when (state) {
            AssistantState.IDLE -> 12f
            AssistantState.LISTENING -> 8f
            AssistantState.THINKING -> 16f
            AssistantState.SPEAKING -> 10f
            AssistantState.EXECUTING_ACTIONS -> 14f
        },
        targetValue = when (state) {
            AssistantState.IDLE -> 18f
            AssistantState.LISTENING -> 32f
            AssistantState.THINKING -> 24f
            AssistantState.SPEAKING -> 40f
            AssistantState.EXECUTING_ACTIONS -> 28f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == AssistantState.LISTENING) 250 else 600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Bar1"
    )

    val bar2Height by infiniteTransition.animateFloat(
        initialValue = when (state) {
            AssistantState.IDLE -> 18f
            AssistantState.LISTENING -> 12f
            AssistantState.THINKING -> 24f
            AssistantState.SPEAKING -> 14f
            AssistantState.EXECUTING_ACTIONS -> 20f
        },
        targetValue = when (state) {
            AssistantState.IDLE -> 24f
            AssistantState.LISTENING -> 48f
            AssistantState.THINKING -> 36f
            AssistantState.SPEAKING -> 55f
            AssistantState.EXECUTING_ACTIONS -> 40f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == AssistantState.LISTENING) 300 else 700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Bar2"
    )

    val bar3Height by infiniteTransition.animateFloat(
        initialValue = when (state) {
            AssistantState.IDLE -> 28f
            AssistantState.LISTENING -> 16f
            AssistantState.THINKING -> 32f
            AssistantState.SPEAKING -> 20f
            AssistantState.EXECUTING_ACTIONS -> 26f
        },
        targetValue = when (state) {
            AssistantState.IDLE -> 36f
            AssistantState.LISTENING -> 64f
            AssistantState.THINKING -> 48f
            AssistantState.SPEAKING -> 70f
            AssistantState.EXECUTING_ACTIONS -> 50f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == AssistantState.LISTENING) 200 else 500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Bar3"
    )

    val bar4Height by infiniteTransition.animateFloat(
        initialValue = when (state) {
            AssistantState.IDLE -> 16f
            AssistantState.LISTENING -> 10f
            AssistantState.THINKING -> 20f
            AssistantState.SPEAKING -> 12f
            AssistantState.EXECUTING_ACTIONS -> 18f
        },
        targetValue = when (state) {
            AssistantState.IDLE -> 22f
            AssistantState.LISTENING -> 40f
            AssistantState.THINKING -> 30f
            AssistantState.SPEAKING -> 48f
            AssistantState.EXECUTING_ACTIONS -> 35f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == AssistantState.LISTENING) 350 else 800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Bar4"
    )

    val bar5Height by infiniteTransition.animateFloat(
        initialValue = when (state) {
            AssistantState.IDLE -> 10f
            AssistantState.LISTENING -> 6f
            AssistantState.THINKING -> 12f
            AssistantState.SPEAKING -> 8f
            AssistantState.EXECUTING_ACTIONS -> 10f
        },
        targetValue = when (state) {
            AssistantState.IDLE -> 14f
            AssistantState.LISTENING -> 24f
            AssistantState.THINKING -> 18f
            AssistantState.SPEAKING -> 30f
            AssistantState.EXECUTING_ACTIONS -> 22f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == AssistantState.LISTENING) 150 else 400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Bar5"
    )

    // Pulse animation for outer glow
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
        contentAlignment = Alignment.Center
    ) {
        // Glowing Backgrounds (from design HTML)
        Box(
            modifier = Modifier
                .size(160.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(CyberCyan.copy(alpha = 0.12f * pulseScale), Color.Transparent),
                    ),
                    shape = CircleShape
                )
        )
        Box(
            modifier = Modifier
                .size(110.dp)
                .offset(x = 24.dp, y = (-16).dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(CyberMagenta.copy(alpha = 0.08f), Color.Transparent),
                    ),
                    shape = CircleShape
                )
        )

        // Main Pulse Orb (w-48 h-48 bg-gradient-to-br from-[#D0BCFF] to-[#381E72] p-1 shadow)
        Box(
            modifier = Modifier
                .size(128.dp)
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(CyberCyan, CyberDeepPurple)
                    ),
                    shape = CircleShape
                )
                .padding(3.dp), // p-1 equivalent
            contentAlignment = Alignment.Center
        ) {
            // Inner Core (bg-[#0F1113])
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CyberDarkBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                // Radial gradient highlight in background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(CyberCyan.copy(alpha = 0.18f), Color.Transparent)
                            ),
                            shape = CircleShape
                        )
                )

                // Waveform Bars
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(72.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(bar1Height.dp)
                            .background(CyberCyan, RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(bar2Height.dp)
                            .background(CyberCyan.copy(alpha = 0.8f), RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(bar3Height.dp)
                            .background(CyberCyan, RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(bar4Height.dp)
                            .background(CyberCyan.copy(alpha = 0.8f), RoundedCornerShape(3.dp))
                    )
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(bar5Height.dp)
                            .background(CyberCyan.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                    )
                }
            }
        }

        // Mini floating status indicator badge
        Box(
            modifier = Modifier
                .size(32.dp)
                .offset(x = 44.dp, y = 44.dp)
                .background(CyberCardBg, CircleShape)
                .border(1.dp, CyberCyan.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when (state) {
                    AssistantState.IDLE -> Icons.Default.Face
                    AssistantState.LISTENING -> Icons.Default.Search
                    AssistantState.THINKING -> Icons.Default.Build
                    AssistantState.SPEAKING -> Icons.Default.Info
                    AssistantState.EXECUTING_ACTIONS -> Icons.Default.PlayArrow
                },
                contentDescription = "State",
                tint = when (state) {
                    AssistantState.IDLE -> CyberCyan
                    AssistantState.LISTENING -> CyberMagenta
                    AssistantState.THINKING -> CyberMagenta
                    AssistantState.SPEAKING -> CyberCyan
                    AssistantState.EXECUTING_ACTIONS -> CyberCyan
                },
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun ChatTabContent(
    logs: List<ChatLog>,
    memories: List<com.example.aurex.data.MemoryItem>,
    inputText: String,
    onInputChanged: (String) -> Unit,
    onSend: () -> Unit,
    onClear: () -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    // Scroll to bottom on log additions
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Memories Section Row
        if (memories.isNotEmpty()) {
            Text(
                text = "PERSISTENT MEMORIES",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = CyberCyan,
                letterSpacing = 1.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(45.dp)
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .background(CyberCardBg, RoundedCornerShape(6.dp))
                    .border(1.dp, CyberCyan.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                    .padding(6.dp)
            ) {
                items(memories) { memory ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "• ${memory.key.uppercase()}: ${memory.value}",
                            color = CyberCyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Chat Log List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (logs.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Face,
                                contentDescription = "Face",
                                tint = CyberCyan.copy(alpha = 0.3f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Aurex is ready for inputs.",
                                color = CyberGray,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Try typing: 'Turn on flashlight and say Hello!'",
                                color = CyberCyan.copy(alpha = 0.5f),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            } else {
                items(logs) { log ->
                    val isUser = log.sender == "user"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(
                                    RoundedCornerShape(
                                        topStart = 12.dp,
                                        topEnd = 12.dp,
                                        bottomStart = if (isUser) 12.dp else 0.dp,
                                        bottomEnd = if (isUser) 0.dp else 12.dp
                                    )
                                )
                                .background(if (isUser) CyberCyan.copy(alpha = 0.15f) else CyberCardBg)
                                .border(
                                    width = 1.dp,
                                    color = if (isUser) CyberCyan else CyberGray.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(
                                        topStart = 12.dp,
                                        topEnd = 12.dp,
                                        bottomStart = if (isUser) 12.dp else 0.dp,
                                        bottomEnd = if (isUser) 0.dp else 12.dp
                                    )
                                )
                                .padding(12.dp)
                                .widthIn(max = 280.dp)
                        ) {
                            Column {
                                Text(
                                    text = if (isUser) "USER" else "AUREX AI",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = if (isUser) CyberCyan else CyberMagenta,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 1.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = log.message,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.SansSerif,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Input Bar Area
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClear,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(CyberCardBg)
                    .border(1.dp, Color.Red.copy(alpha = 0.4f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Clear logs",
                    tint = Color.Red
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            TextField(
                value = inputText,
                onValueChange = onInputChanged,
                placeholder = { Text("Command Aurex AI...", color = CyberGray, fontSize = 12.sp, fontFamily = FontFamily.Monospace) },
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, CyberCyan.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                    .testTag("chat_text_input"),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = CyberCardBg,
                    unfocusedContainerColor = CyberCardBg,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (inputText.isNotBlank()) {
                        onSend()
                    }
                }),
                singleLine = true
            )

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = onSend,
                enabled = inputText.isNotBlank(),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (inputText.isNotBlank()) CyberCyan else CyberCardBg)
                    .testTag("send_message_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Send Command",
                    tint = if (inputText.isNotBlank()) CyberDarkBg else CyberGray
                )
            }
        }
    }
}

@Composable
fun WorkflowsTabContent(
    workflows: List<SavedWorkflow>,
    onTrigger: (SavedWorkflow) -> Unit,
    onAddCustom: (String, String, List<ActionStep>) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var workflowName by remember { mutableStateOf("") }
    var workflowDesc by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SAVED SYSTEM WORKFLOWS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = CyberCyan,
                letterSpacing = 1.sp,
                fontFamily = FontFamily.Monospace
            )
            Button(
                onClick = { showDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = CyberDarkBg),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.testTag("create_workflow_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ADD", fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(workflows) { workflow ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTrigger(workflow) },
                    colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = workflow.name,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = workflow.description,
                                color = CyberGray,
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                            if (workflow.wakeWordTrigger != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Wake Command: 'Hello Aurex, ${workflow.wakeWordTrigger}'",
                                    color = CyberGold,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        
                        Spacer(modifier = Modifier.width(12.dp))
                        
                        IconButton(
                            onClick = { onTrigger(workflow) },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CyberCyan.copy(alpha = 0.1f))
                                .border(1.dp, CyberCyan, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Execute Workflow",
                                tint = CyberCyan
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            containerColor = CyberCardBg,
            title = {
                Text(
                    "CREATE CYBER WORKFLOW",
                    color = CyberCyan,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = workflowName,
                        onValueChange = { workflowName = it },
                        label = { Text("Workflow Name", color = CyberGray) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = CyberGray
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = workflowDesc,
                        onValueChange = { workflowDesc = it },
                        label = { Text("Description", color = CyberGray) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = CyberGray
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "* Steps added will be simple TTS vocalization & flashlight flash as demonstration template.",
                        color = CyberGray,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (workflowName.isNotBlank() && workflowDesc.isNotBlank()) {
                            onAddCustom(
                                workflowName,
                                workflowDesc,
                                listOf(
                                    ActionStep("TTS", "Executing custom workflow $workflowName"),
                                    ActionStep("FLASHLIGHT", "on", 500),
                                    ActionStep("FLASHLIGHT", "off", 500),
                                    ActionStep("TTS", "Custom workflow completed successfully")
                                )
                            )
                            workflowName = ""
                            workflowDesc = ""
                            showDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = CyberDarkBg)
                ) {
                    Text("SAVE", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text("CANCEL", color = Color.Red)
                }
            }
        )
    }
}

@Composable
fun SystemStatusTabContent(
    permissions: PermissionStatus,
    wakeWordStatus: String,
    onRefresh: () -> Unit,
    context: Context
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AUREX SYSTEM SERVICE PANEL",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = CyberCyan,
                    letterSpacing = 1.sp,
                    fontFamily = FontFamily.Monospace
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Services", tint = CyberCyan)
                }
            }
        }

        // Microphone Voice Recording status
        item {
            PermissionTile(
                title = "1. Record Audio (Microphone)",
                description = "Required to capture the voice wake word continuous audio feed.",
                isGranted = permissions.hasMicrophone,
                actionLabel = "GRANT RECORDING",
                onClick = {
                    // Since it's runtime permission, we show it in UI for simple app.
                    // Guide to system settings if denied.
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            )
        }

        // Accessibility Service Status
        item {
            PermissionTile(
                title = "2. Accessibility Service",
                description = "Required to scan other apps' on-screen text, click automation buttons, and type text inputs.",
                isGranted = permissions.isAccessibilityActive,
                actionLabel = "ENABLE ACCESSIBILITY",
                onClick = {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            )
        }

        // Notification Listener service
        item {
            PermissionTile(
                title = "3. Notification Interception Service",
                description = "Required for Aurex to intercept, scan, and auto-reply to other applications' incoming notification logs.",
                isGranted = permissions.isNotificationListenerActive,
                actionLabel = "ENABLE INTERCEPT",
                onClick = {
                    val intent = Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            )
        }

        // Device administrator API status
        item {
            PermissionTile(
                title = "4. Device Policy Admin API",
                description = "Grants authority to execute security procedures, including immediate system screens locking during lockdowns.",
                isGranted = permissions.isDeviceAdminActive,
                actionLabel = "ACTIVATE ADMIN",
                onClick = {
                    val adminComponent = ComponentName(context, AurexDeviceAdminReceiver::class.java)
                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                        putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Aurex admin powers needed to lock screen.")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            )
        }

        // Default Assistant Settings
        item {
            PermissionTile(
                title = "5. Default Digital Assistant",
                description = "Allows Aurex to respond immediately when pressing home buttons or standard assistant triggers.",
                isGranted = permissions.isDefaultAssistant,
                actionLabel = "CONFIGURE DEFAULT",
                onClick = {
                    val intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            )
        }

        // Diagnostics / Wake engine diagnostic status
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                border = BorderStroke(1.dp, CyberGray.copy(alpha = 0.25f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "VOICE ENGINE DIAGNOSTIC LOG",
                        color = CyberCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = wakeWordStatus,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
fun PermissionTile(
    title: String,
    description: String,
    isGranted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, if (isGranted) CyberCyan.copy(alpha = 0.4f) else Color.Red.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                
                Spacer(modifier = Modifier.width(8.dp))
                
                Icon(
                    imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = if (isGranted) "Granted" else "Pending",
                    tint = if (isGranted) CyberCyan else Color.Red,
                    modifier = Modifier.size(20.dp)
                )
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = description,
                color = CyberGray,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
            
            if (!isGranted) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(alpha = 0.15f), contentColor = Color.Red),
                    border = BorderStroke(1.dp, Color.Red),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(actionLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
