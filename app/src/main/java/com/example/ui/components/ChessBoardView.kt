package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.ChessColor
import com.example.game.ChessEngine
import com.example.game.ChessMove
import com.example.game.ChessPieceType
import com.example.game.ChessState
import com.example.model.GameMatch
import com.example.model.GameStatus
import com.example.ui.theme.ChessDarkSquare
import com.example.ui.theme.ChessHighlightSquare
import com.example.ui.theme.ChessLightSquare

@Composable
fun ChessBoardView(
    match: GameMatch,
    currentUserId: String,
    onMove: (ChessState, ChessMove) -> Unit,
    onResign: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chessState = remember(match.boardState) {
        ChessState.deserialize(match.boardState)
    }
    val myColor = remember(match.memberUids, currentUserId) {
        if (match.memberUids.firstOrNull() == currentUserId) ChessColor.WHITE else ChessColor.BLACK
    }
    val isFinished = GameStatus.fromRaw(match.status) == GameStatus.FINISHED
    val isMyTurn = !isFinished && chessState.turn == myColor
    val inCheck = remember(chessState) { ChessEngine.isKingInCheck(chessState, chessState.turn) }

    var selectedSquare by remember(match.boardState) { mutableIntStateOf(-1) }
    val legalMoves = remember(chessState, selectedSquare, isMyTurn) {
        if (isMyTurn && selectedSquare in 0..63) {
            ChessEngine.legalMovesFrom(chessState, selectedSquare)
        } else emptyList()
    }
    val legalTargets = remember(legalMoves) { legalMoves.associateBy { it.to } }

    Column(
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Players & Turn Status Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    val whiteName = match.playerNames.getOrNull(0) ?: "White"
                    val blackName = match.playerNames.getOrNull(1) ?: "Black"
                    Text(
                        text = "♔ $whiteName vs ♚ $blackName",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = when {
                            isFinished && match.winnerName.isNotBlank() -> "Winner: ${match.winnerName} • ${match.lastMoveText}"
                            isFinished -> match.lastMoveText
                            isMyTurn -> "Your turn (${myColor.name.lowercase().replaceFirstChar { it.uppercase() }})" + if (inCheck) " • CHECK!" else ""
                            else -> "Waiting for ${chessState.turn.name.lowercase()} • ${match.lastMoveText}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isMyTurn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isFinished) {
                    OutlinedButton(
                        onClick = onResign,
                        modifier = Modifier.testTag("chess_resign_button")
                    ) {
                        Text("Resign")
                    }
                }
            }
        }

        // 8x8 Interactive Board
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.medium)
                .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val rows = if (myColor == ChessColor.WHITE) (0..7).toList() else (7 downTo 0).toList()
                val cols = if (myColor == ChessColor.WHITE) (0..7).toList() else (7 downTo 0).toList()

                for (r in rows) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        for (c in cols) {
                            val idx = r * 8 + c
                            val isLight = (r + c) % 2 == 0
                            val piece = chessState.board[idx]
                            val isSelected = selectedSquare == idx
                            val moveToHere = legalTargets[idx]
                            val isKingAlert = inCheck && piece?.type == ChessPieceType.KING && piece.color == chessState.turn

                            val squareColor = when {
                                isSelected -> ChessHighlightSquare.copy(alpha = 0.65f)
                                isKingAlert -> Color(0xFFEF4444).copy(alpha = 0.75f)
                                isLight -> ChessLightSquare
                                else -> ChessDarkSquare
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .background(squareColor)
                                    .clickable(enabled = isMyTurn) {
                                        if (moveToHere != null) {
                                            selectedSquare = -1
                                            onMove(chessState, moveToHere)
                                        } else if (piece?.color == myColor) {
                                            selectedSquare = if (selectedSquare == idx) -1 else idx
                                        } else {
                                            selectedSquare = -1
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (piece != null) {
                                    Text(
                                        text = piece.unicode(),
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (piece.color == ChessColor.WHITE) Color(0xFFFFFFFF) else Color(0xFF0F172A)
                                    )
                                }
                                if (moveToHere != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(if (piece != null) 34.dp else 14.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (piece != null) {
                                                    Modifier.border(3.dp, ChessHighlightSquare, CircleShape)
                                                } else {
                                                    Modifier.background(ChessHighlightSquare.copy(alpha = 0.75f))
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
