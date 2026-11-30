package com.example.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.game.PyDrawCmd
import com.example.game.PyExecutionSnapshot
import com.example.game.PythonMiniRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
fun PythonGameRunnerDialog(
    title: String,
    pythonCode: String,
    currentBestScore: Long?,
    onSaveScore: ((Long) -> Unit)?,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val inputChannel = remember { Channel<String>(Channel.CONFLATED) }
    val btnChannel = remember { Channel<String>(Channel.UNLIMITED) }
    val runtimeMutex = remember { Mutex() }
    val focusRequester = remember { FocusRequester() }

    var runEpoch by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    var scoreSubmitted by remember { mutableStateOf(false) }
    var consoleInput by remember { mutableStateOf("") }
    var snapshot by remember { mutableStateOf(PyExecutionSnapshot()) }

    val runtime = remember(runEpoch) {
        PythonMiniRuntime { prompt ->
            snapshot = snapshot.copy(waitingInputPrompt = prompt.ifBlank { "Enter input:" })
            inputChannel.receive()
        }
    }

    LaunchedEffect(runEpoch, pythonCode) {
        scoreSubmitted = false
        isPaused = false
        snapshot = PyExecutionSnapshot()
        val initial = withContext(Dispatchers.Default) {
            runtimeMutex.withLock { runtime.loadAndStart(pythonCode) }
        }
        snapshot = initial
    }

    LaunchedEffect(runEpoch, snapshot.frame.hasArcadeCanvas, snapshot.frame.isGameOver, isPaused) {
        if (!snapshot.frame.hasArcadeCanvas || snapshot.frame.isGameOver || isPaused) return@LaunchedEffect
        focusRequester.requestFocus()
        while (!snapshot.frame.isGameOver && !isPaused) {
            delay(320L)
            val queuedBtn = btnChannel.tryReceive().getOrNull() ?: ""
            val stepped = withContext(Dispatchers.Default) {
                runtimeMutex.withLock { runtime.stepArcade(queuedBtn) }
            }
            snapshot = stepped
            if (stepped.finished) break
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            inputChannel.close()
            btnChannel.close()
        }
    }

    fun sendButton(btn: String) {
        btnChannel.trySend(btn)
        if (!isPaused && snapshot.frame.hasArcadeCanvas && !snapshot.frame.isGameOver) {
            scope.launch {
                val stepped = withContext(Dispatchers.Default) {
                    runtimeMutex.withLock {
                        val nextBtn = btnChannel.tryReceive().getOrNull() ?: btn
                        runtime.stepArcade(nextBtn)
                    }
                }
                snapshot = stepped
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 16.dp)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && snapshot.frame.hasArcadeCanvas) {
                        when (event.key) {
                            Key.DirectionUp, Key.W -> { sendButton("UP"); true }
                            Key.DirectionDown, Key.S -> { sendButton("DOWN"); true }
                            Key.DirectionLeft, Key.A -> { sendButton("LEFT"); true }
                            Key.DirectionRight, Key.D -> { sendButton("RIGHT"); true }
                            Key.Spacebar -> { sendButton("ACTION"); true }
                            else -> false
                        }
                    } else false
                }
                .testTag("python_game_runner_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (snapshot.frame.hasArcadeCanvas) "Python 2D Arcade Runtime (WASD / D-Pad)" else "Python Console Runtime",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { runEpoch++ }, modifier = Modifier.testTag("python_restart_button")) {
                            Icon(Icons.Default.Refresh, contentDescription = "Restart Python Game")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Runner")
                        }
                    }
                }

                // Score & Status Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Score: ${snapshot.frame.score}", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (currentBestScore != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "Best: $currentBestScore",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (snapshot.frame.hasArcadeCanvas && !snapshot.frame.isGameOver) {
                        OutlinedButton(onClick = { isPaused = !isPaused }) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isPaused) "Resume" else "Pause",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isPaused) "Resume" else "Pause")
                        }
                    }
                }

                // Error Banner
                snapshot.errorMessage?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // 2D Arcade Canvas
                if (snapshot.frame.hasArcadeCanvas) {
                    val frame = snapshot.frame
                    val bgColor = parseHexColor(frame.bgHex, Color(0xFF070D1B))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .background(bgColor, MaterialTheme.shapes.medium)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cellW = size.width / frame.cols.coerceAtLeast(1)
                            val cellH = size.height / frame.rows.coerceAtLeast(1)
                            drawRect(color = bgColor)
                            frame.commands.forEach { cmd ->
                                when (cmd) {
                                    is PyDrawCmd.Rect -> {
                                        drawRect(
                                            color = parseHexColor(cmd.colorHex, Color.Cyan),
                                            topLeft = Offset(cmd.x * cellW, cmd.y * cellH),
                                            size = Size(cmd.w * cellW, cmd.h * cellH)
                                        )
                                    }
                                    is PyDrawCmd.Circle -> {
                                        drawCircle(
                                            color = parseHexColor(cmd.colorHex, Color.Green),
                                            radius = cmd.r * minOf(cellW, cellH),
                                            center = Offset(cmd.x * cellW, cmd.y * cellH)
                                        )
                                    }
                                    is PyDrawCmd.Text -> {
                                        val paint = Paint().apply {
                                            color = parseHexColor(cmd.colorHex, Color.White).toArgb()
                                            textSize = (cellH * 0.72f).coerceAtLeast(24f)
                                            typeface = Typeface.MONOSPACE
                                            isAntiAlias = true
                                        }
                                        drawContext.canvas.nativeCanvas.drawText(
                                            cmd.text,
                                            cmd.x * cellW,
                                            cmd.y * cellH,
                                            paint
                                        )
                                    }
                                }
                            }
                        }

                        if (frame.isGameOver) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.76f),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(16.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = frame.statusText.ifBlank { "Game Over!" },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(onClick = { runEpoch++ }) {
                                        Text("Play Again")
                                    }
                                }
                            }
                        }
                    }

                    // D-Pad + Action Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledTonalIconButton(onClick = { sendButton("UP") }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Up")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                FilledTonalIconButton(onClick = { sendButton("LEFT") }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Left")
                                }
                                FilledTonalIconButton(onClick = { sendButton("RIGHT") }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Right")
                                }
                            }
                            FilledTonalIconButton(onClick = { sendButton("DOWN") }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Down")
                            }
                        }
                        Button(onClick = { sendButton("ACTION") }) {
                            Text("ACTION")
                        }
                    }
                }

                // Console Log
                if (snapshot.consoleLines.isNotEmpty() || !snapshot.frame.hasArcadeCanvas) {
                    Surface(
                        color = Color(0xFF060B17),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (snapshot.frame.hasArcadeCanvas) 90.dp else 210.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val lines = snapshot.consoleLines.ifEmpty { listOf("Running Python script...") }
                            lines.forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = Color(0xFF67E8F9)
                                )
                            }
                        }
                    }
                }

                // Interactive input() prompt
                snapshot.waitingInputPrompt?.let { prompt ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = consoleInput,
                            onValueChange = { consoleInput = it },
                            label = { Text(prompt) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("python_console_input")
                        )
                        Button(
                            onClick = {
                                val text = consoleInput
                                consoleInput = ""
                                snapshot = snapshot.copy(waitingInputPrompt = null)
                                inputChannel.trySend(text)
                            },
                            modifier = Modifier.testTag("python_console_submit")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send input")
                        }
                    }
                }

                // Save High Score to Codeline
                if (onSaveScore != null && snapshot.frame.score > 0L) {
                    Button(
                        onClick = {
                            if (!scoreSubmitted) {
                                scoreSubmitted = true
                                onSaveScore(snapshot.frame.score)
                            }
                        },
                        enabled = !scoreSubmitted,
                        modifier = Modifier.fillMaxWidth().testTag("python_save_score_button")
                    ) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (scoreSubmitted) "Score Recorded (${snapshot.frame.score})" else "Record Score (${snapshot.frame.score}) to Codeline")
                    }
                }
            }
        }
    }
}

private fun parseHexColor(raw: String, fallback: Color): Color {
    return try {
        val clean = raw.trim().removePrefix("#")
        if (clean.length == 6) Color(("FF$clean").toLong(16))
        else if (clean.length == 8) Color(clean.toLong(16))
        else fallback
    } catch (_: Exception) {
        fallback
    }
}
