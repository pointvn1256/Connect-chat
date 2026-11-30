package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.LudoColor
import com.example.game.LudoEngine
import com.example.game.LudoState
import com.example.model.GameMatch
import com.example.model.GameStatus
import com.example.ui.theme.LudoBlue
import com.example.ui.theme.LudoGreen
import com.example.ui.theme.LudoRed
import com.example.ui.theme.LudoYellow
import kotlin.math.hypot

@Composable
fun LudoBoardView(
    match: GameMatch,
    currentUserId: String,
    onRollDice: (LudoState) -> Unit,
    onSelectToken: (LudoState, Int) -> Unit,
    onResign: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playerCount = match.memberUids.size.coerceIn(2, 4)
    val ludoState = remember(match.boardState, playerCount) {
        LudoState.deserialize(match.boardState, playerCount)
    }
    val currentTurnIdx = match.currentTurnIndex.toInt().coerceIn(0, playerCount - 1)
    val isFinished = GameStatus.fromRaw(match.status) == GameStatus.FINISHED
    val isMyTurn = !isFinished && match.memberUids.getOrNull(currentTurnIdx) == currentUserId
    val dice = match.diceValue.toInt()
    val legalTokens = remember(ludoState, currentTurnIdx, dice, isMyTurn) {
        if (isMyTurn && ludoState.awaitMove) {
            LudoEngine.legalTokenIndices(ludoState, currentTurnIdx, dice)
        } else emptyList()
    }

    val playerColors = listOf(LudoRed, LudoGreen, LudoYellow, LudoBlue)

    Column(
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Player Scoreboard
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isFinished && match.winnerName.isNotBlank()) {
                                "Winner: ${match.winnerName}"
                            } else {
                                "Turn: ${match.playerNames.getOrNull(currentTurnIdx) ?: "Player"} (${LudoColor.entries[currentTurnIdx].label})"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = playerColors[currentTurnIdx]
                        )
                        Text(
                            text = match.lastMoveText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isFinished) {
                        OutlinedButton(onClick = onResign) {
                            Text("Leave")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (pIdx in 0 until playerCount) {
                        val homeCount = ludoState.tokensByPlayer.getOrNull(pIdx)?.count { it == 56 } ?: 0
                        val activeBorder = if (pIdx == currentTurnIdx && !isFinished) playerColors[pIdx] else Color.Transparent
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.5.dp, activeBorder, MaterialTheme.shapes.small)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(playerColors[pIdx])
                            )
                            Text(
                                text = "${match.playerNames.getOrNull(pIdx)?.take(8) ?: "P${pIdx + 1}"} ($homeCount/4)",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 15x15 Interactive Canvas Board
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.medium)
                .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                .background(Color(0xFFF8FAFC))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(ludoState, isMyTurn, legalTokens, currentTurnIdx) {
                        detectTapGestures { tap ->
                            if (!isMyTurn || !ludoState.awaitMove) return@detectTapGestures
                            val cell = size.width / 15f
                            val myTokens = ludoState.tokensByPlayer.getOrNull(currentTurnIdx) ?: return@detectTapGestures
                            var bestIdx = -1
                            var bestDist = cell * 1.15f
                            for (tIdx in legalTokens) {
                                val pos = myTokens[tIdx]
                                val (bx, by) = LudoEngine.tokenBoardCoord(currentTurnIdx, tIdx, pos)
                                val px = bx * cell
                                val py = by * cell
                                val dist = hypot(tap.x - px, tap.y - py)
                                if (dist < bestDist) {
                                    bestDist = dist
                                    bestIdx = tIdx
                                }
                            }
                            if (bestIdx >= 0) {
                                onSelectToken(ludoState, bestIdx)
                            }
                        }
                    }
            ) {
                val cell = size.width / 15f

                // Draw 15x15 grid background cells
                for (r in 0 until 15) {
                    for (c in 0 until 15) {
                        val rectColor = when {
                            r in 0..5 && c in 0..5 -> LudoRed.copy(alpha = 0.18f)
                            r in 0..5 && c in 9..14 -> LudoGreen.copy(alpha = 0.18f)
                            r in 9..14 && c in 9..14 -> LudoYellow.copy(alpha = 0.22f)
                            r in 9..14 && c in 0..5 -> LudoBlue.copy(alpha = 0.18f)
                            r == 7 && c in 1..5 -> LudoRed.copy(alpha = 0.45f)
                            c == 7 && r in 1..5 -> LudoGreen.copy(alpha = 0.45f)
                            r == 7 && c in 9..13 -> LudoYellow.copy(alpha = 0.50f)
                            c == 7 && r in 9..13 -> LudoBlue.copy(alpha = 0.45f)
                            r == 6 && c == 1 -> LudoRed
                            r == 1 && c == 8 -> LudoGreen
                            r == 8 && c == 13 -> LudoYellow
                            r == 13 && c == 6 -> LudoBlue
                            else -> Color.White
                        }
                        drawRect(
                            color = rectColor,
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell, cell)
                        )
                        drawRect(
                            color = Color(0xFFCBD5E1),
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell, cell),
                            style = Stroke(width = 1f)
                        )
                    }
                }

                // Draw 4 corner home yards
                val yards = listOf(
                    Triple(0f, 0f, LudoRed),
                    Triple(9f, 0f, LudoGreen),
                    Triple(9f, 9f, LudoYellow),
                    Triple(0f, 9f, LudoBlue)
                )
                for ((xc, yc, col) in yards) {
                    drawRoundRect(
                        color = col,
                        topLeft = Offset(xc * cell + 2f, yc * cell + 2f),
                        size = Size(6 * cell - 4f, 6 * cell - 4f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset((xc + 0.8f) * cell, (yc + 0.8f) * cell),
                        size = Size(4.4f * cell, 4.4f * cell),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }

                // Draw yard token pads
                for (pIdx in 0 until 4) {
                    for ((bx, by) in LudoEngine.yardCoords[pIdx]) {
                        drawCircle(
                            color = playerColors[pIdx].copy(alpha = 0.25f),
                            radius = cell * 0.42f,
                            center = Offset(bx * cell, by * cell)
                        )
                    }
                }

                // Draw safe star dots
                for (sIdx in LudoEngine.safeTrackIndices) {
                    val (sr, sc) = LudoEngine.outerTrackCoords[sIdx]
                    drawCircle(
                        color = Color(0xFF475569).copy(alpha = 0.35f),
                        radius = cell * 0.24f,
                        center = Offset((sc + 0.5f) * cell, (sr + 0.5f) * cell)
                    )
                }

                // Center home triangles
                val cx = 7.5f * cell
                val cy = 7.5f * cell
                val l = 6f * cell
                val r = 9f * cell
                val t = 6f * cell
                val b = 9f * cell
                drawPath(Path().apply { moveTo(l, t); lineTo(cx, cy); lineTo(l, b); close() }, LudoRed)
                drawPath(Path().apply { moveTo(l, t); lineTo(r, t); lineTo(cx, cy); close() }, LudoGreen)
                drawPath(Path().apply { moveTo(r, t); lineTo(r, b); lineTo(cx, cy); close() }, LudoYellow)
                drawPath(Path().apply { moveTo(l, b); lineTo(r, b); lineTo(cx, cy); close() }, LudoBlue)

                // Draw all player tokens
                for (pIdx in 0 until playerCount) {
                    val tokens = ludoState.tokensByPlayer.getOrNull(pIdx) ?: continue
                    tokens.forEachIndexed { tIdx, progress ->
                        val (bx, by) = LudoEngine.tokenBoardCoord(pIdx, tIdx, progress)
                        val offsetShift = ((pIdx - 1.5f) * 2.5f)
                        val center = Offset(
                            bx * cell + if (progress >= 0) offsetShift else 0f,
                            by * cell + if (progress >= 0) offsetShift else 0f
                        )
                        val isMovable = isMyTurn && pIdx == currentTurnIdx && tIdx in legalTokens
                        if (isMovable) {
                            drawCircle(
                                color = Color(0xFF0F172A),
                                radius = cell * 0.48f,
                                center = center,
                                style = Stroke(width = 4f)
                            )
                        }
                        drawCircle(
                            color = playerColors[pIdx],
                            radius = cell * 0.36f,
                            center = center
                        )
                        drawCircle(
                            color = Color.White,
                            radius = cell * 0.36f,
                            center = center,
                            style = Stroke(width = 2.5f)
                        )
                    }
                }
            }
        }

        // Dice & Action Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Casino,
                        contentDescription = "Dice value",
                        tint = playerColors[currentTurnIdx],
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (dice > 0) "Rolled: $dice" else "Ready to roll",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Button(
                onClick = { onRollDice(ludoState) },
                enabled = isMyTurn && !ludoState.awaitMove && !isFinished,
                modifier = Modifier
                    .height(50.dp)
                    .testTag("ludo_roll_dice_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = playerColors[currentTurnIdx],
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = when {
                        isFinished -> "Finished"
                        !isMyTurn -> "Opponent Turn"
                        ludoState.awaitMove -> "Tap Token"
                        else -> "Roll Dice"
                    }
                )
            }
        }
    }
}
