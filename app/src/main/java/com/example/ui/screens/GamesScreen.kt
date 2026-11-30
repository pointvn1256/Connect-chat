package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.ChessMove
import com.example.game.ChessState
import com.example.game.LudoState
import com.example.model.GameMatch
import com.example.model.GameStatus
import com.example.model.GameType
import com.example.model.SavedContact
import com.example.ui.components.ChessBoardView
import com.example.ui.components.LudoBoardView
import com.example.ui.components.ProfileAvatar

@Composable
fun GamesListPane(
    games: List<GameMatch>,
    contacts: List<SavedContact>,
    selectedGameId: String?,
    onSelectGame: (GameMatch) -> Unit,
    onCreateGame: (opponents: List<SavedContact>, GameType) -> Unit,
    onGoToContacts: () -> Unit,
    modifier: Modifier = Modifier
) {
    var createDialogType by remember { mutableStateOf<GameType?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { createDialogType = GameType.CHESS },
                modifier = Modifier
                    .weight(1f)
                    .testTag("new_chess_button")
            ) {
                Icon(Icons.Default.SportsEsports, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Chess")
            }
            OutlinedButton(
                onClick = { createDialogType = GameType.LUDO },
                modifier = Modifier
                    .weight(1f)
                    .testTag("new_ludo_button")
            ) {
                Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New Ludo")
            }
        }

        if (games.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Casino,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(60.dp)
                    )
                    Text("Multiplayer Chess & Ludo", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (contacts.isEmpty()) {
                            "Add a contact or relative by Phone Code first, then challenge them to live Chess or 2–4 player Ludo!"
                        } else {
                            "Challenge any saved contact or relative to real-time Chess or Ludo."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (contacts.isEmpty()) {
                        Button(onClick = onGoToContacts) {
                            Text("Add Contact by Phone Code")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(games, key = { it.id }) { match ->
                    val isSelected = match.id == selectedGameId
                    val isFinished = GameStatus.fromRaw(match.status) == GameStatus.FINISHED
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelectGame(match) }
                            .testTag("game_item_${match.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (match.gameType == GameType.CHESS.name) {
                                    Icons.Default.SportsEsports
                                } else {
                                    Icons.Default.Casino
                                },
                                contentDescription = match.gameType,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(match.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${match.lastMoveText} • ${match.moveCount} moves",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = if (isFinished) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.tertiaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = if (isFinished) "Done" else "Live",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    createDialogType?.let { gameType ->
        CreateGameDialog(
            gameType = gameType,
            contacts = contacts,
            onDismiss = { createDialogType = null },
            onConfirm = { picked ->
                createDialogType = null
                onCreateGame(picked, gameType)
            },
            onGoToContacts = {
                createDialogType = null
                onGoToContacts()
            }
        )
    }
}

@Composable
fun ActiveGamePane(
    match: GameMatch,
    currentUserId: String,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onChessMove: (ChessState, ChessMove) -> Unit,
    onLudoRoll: (LudoState) -> Unit,
    onLudoMoveToken: (LudoState, Int) -> Unit,
    onResign: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (showBackButton) {
        BackHandler { onBack() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBackButton) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to games")
                }
            }
            Text(
                text = match.title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f)
            )
        }

        if (match.gameType == GameType.CHESS.name) {
            ChessBoardView(
                match = match,
                currentUserId = currentUserId,
                onMove = onChessMove,
                onResign = onResign
            )
        } else {
            LudoBoardView(
                match = match,
                currentUserId = currentUserId,
                onRollDice = onLudoRoll,
                onSelectToken = onLudoMoveToken,
                onResign = onResign
            )
        }
    }
}

@Composable
private fun CreateGameDialog(
    gameType: GameType,
    contacts: List<SavedContact>,
    onDismiss: () -> Unit,
    onConfirm: (List<SavedContact>) -> Unit,
    onGoToContacts: () -> Unit
) {
    val maxOpponents = if (gameType == GameType.CHESS) 1 else 3
    val selectedIds = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (gameType == GameType.CHESS) "Challenge to Chess (1v1)"
                else "Start Ludo Match (2–4 Players)"
            )
        },
        text = {
            if (contacts.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("You have no saved contacts yet. Add a friend or relative by their Phone Code first.")
                    Button(onClick = onGoToContacts) { Text("Go to Contacts") }
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (gameType == GameType.CHESS) "Select 1 contact or relative:"
                        else "Select 1–3 contacts or relatives:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    contacts.forEach { contact ->
                        val checked = contact.contactUserId in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable {
                                    if (checked) {
                                        selectedIds.remove(contact.contactUserId)
                                    } else {
                                        if (maxOpponents == 1) selectedIds.clear()
                                        if (selectedIds.size < maxOpponents) {
                                            selectedIds.add(contact.contactUserId)
                                        }
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null
                            )
                            ProfileAvatar(
                                profileLogo = contact.profileLogo,
                                displayName = contact.displayName,
                                size = 34.dp
                            )
                            Column {
                                Text(contact.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text("${contact.phoneCode} • ${contact.relationTag}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (contacts.isNotEmpty()) {
                Button(
                    onClick = {
                        val picked = contacts.filter { it.contactUserId in selectedIds }
                        onConfirm(picked)
                    },
                    enabled = selectedIds.isNotEmpty()
                ) {
                    Text("Start Match")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
