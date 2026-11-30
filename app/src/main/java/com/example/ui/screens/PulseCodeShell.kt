package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.GameType
import com.example.model.UiState
import com.example.ui.components.ProfileAvatar
import com.example.viewmodel.PulseViewModel

enum class PulseTab(val label: String, val icon: ImageVector) {
    CHATS("Chats", Icons.AutoMirrored.Filled.Chat),
    SPACES("Spaces", Icons.Default.Groups),
    CONTACTS("Contacts", Icons.Default.Contacts),
    GAMES("Games", Icons.Default.Casino),
    PROFILE("Profile", Icons.Default.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PulseCodeShell(
    viewModel: PulseViewModel,
    userEmail: String,
    initialDisplayName: String,
    onSignOut: () -> Unit
) {
    val profileUi by viewModel.profileState.collectAsStateWithLifecycle()
    val contactsUi by viewModel.contactsState.collectAsStateWithLifecycle()
    val chatsUi by viewModel.chatsState.collectAsStateWithLifecycle()
    val callsUi by viewModel.callsState.collectAsStateWithLifecycle()
    val gamesUi by viewModel.gamesState.collectAsStateWithLifecycle()
    val messagesUi by viewModel.messagesState.collectAsStateWithLifecycle()
    val spacesUi by viewModel.spacesState.collectAsStateWithLifecycle()
    val spaceMessagesUi by viewModel.spaceMessagesState.collectAsStateWithLifecycle()
    val codelineGamesUi by viewModel.codelineGamesState.collectAsStateWithLifecycle()
    val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
    val selectedSpaceId by viewModel.selectedSpaceId.collectAsStateWithLifecycle()
    val activeGameId by viewModel.activeGameId.collectAsStateWithLifecycle()
    val activeCallId by viewModel.activeCallId.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    val showSnack: (String) -> Unit = { msg -> uiScope.launch { snackbarHostState.showSnackbar(msg) } }
    var currentTab by rememberSaveable { mutableStateOf(PulseTab.CHATS) }

    LaunchedEffect(viewModel) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (val pState = profileUi) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return
        }
        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Unable to load profile", style = MaterialTheme.typography.titleLarge)
                    Text(pState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onSignOut) { Text("Sign Out") }
                }
            }
            return
        }
        is UiState.Success -> {
            val myProfile = pState.data
            if (myProfile == null) {
                ProfileSetupScreen(
                    uid = viewModel.currentUserId,
                    email = userEmail,
                    initialDisplayName = initialDisplayName,
                    existingProfile = null,
                    isSaving = isBusy,
                    onSave = { name, logo, code, status ->
                        viewModel.saveProfile(null, userEmail, name, logo, code, status)
                    },
                    onSignOut = onSignOut
                )
                return
            }

            val contacts = (contactsUi as? UiState.Success)?.data ?: emptyList()
            val chats = (chatsUi as? UiState.Success)?.data ?: emptyList()
            val calls = (callsUi as? UiState.Success)?.data ?: emptyList()
            val games = (gamesUi as? UiState.Success)?.data ?: emptyList()
            val messages = (messagesUi as? UiState.Success)?.data ?: emptyList()
            val spaces = (spacesUi as? UiState.Success)?.data ?: emptyList()
            val spaceMessages = (spaceMessagesUi as? UiState.Success)?.data ?: emptyList()
            val codelineGames = (codelineGamesUi as? UiState.Success)?.data ?: emptyList()

            val incomingRingingCall = calls.firstOrNull {
                it.status == CallStatus.RINGING.name && it.callerId != viewModel.currentUserId
            }
            val activeCall = calls.firstOrNull {
                it.id == activeCallId && (it.status == CallStatus.RINGING.name || it.status == CallStatus.ACTIVE.name)
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ProfileAvatar(
                                        profileLogo = myProfile.profileLogo,
                                        displayName = myProfile.displayName,
                                        size = 34.dp
                                    )
                                    Column {
                                        Text("Connect Chat", style = MaterialTheme.typography.titleLarge)
                                        Text(
                                            text = "${myProfile.displayName} • ${myProfile.phoneCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        )
                    },
                    bottomBar = {
                        if (!isWideScreen) {
                            NavigationBar {
                                PulseTab.entries.forEach { tab ->
                                    NavigationBarItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (isWideScreen) {
                            NavigationRail(
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Spacer(modifier = Modifier.size(12.dp))
                                PulseTab.entries.forEach { tab ->
                                    NavigationRailItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                    )
                                }
                            }
                            VerticalDivider()
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            // Incoming Call Alert Banner
                            if (incomingRingingCall != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Incoming ${incomingRingingCall.callType.replace('_', ' ')}",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                            Text(incomingRingingCall.callerName, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { viewModel.declineCall(incomingRingingCall) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                                            ) {
                                                Icon(Icons.Default.CallEnd, contentDescription = "Decline", modifier = Modifier.size(16.dp))
                                            }
                                            Button(
                                                onClick = { viewModel.acceptCall(incomingRingingCall) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                                            ) {
                                                Icon(Icons.Default.Call, contentDescription = "Accept", modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Accept")
                                            }
                                        }
                                    }
                                }
                            }

                            when (currentTab) {
                                PulseTab.CHATS -> {
                                    val selectedRoom = chats.firstOrNull { it.id == selectedChatId }
                                    if (isWideScreen) {
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            ChatsListPane(
                                                myUid = myProfile.userId,
                                                chats = chats,
                                                selectedChatId = selectedChatId,
                                                onSelectChat = { viewModel.selectChat(it.id) },
                                                onGoToContacts = { currentTab = PulseTab.CONTACTS },
                                                modifier = Modifier.width(320.dp).fillMaxHeight()
                                            )
                                            VerticalDivider()
                                            if (selectedRoom != null) {
                                                ChatThreadPane(
                                                    myProfile = myProfile,
                                                    chatRoom = selectedRoom,
                                                    messages = messages,
                                                    contacts = contacts,
                                                    showBackButton = false,
                                                    onBack = { viewModel.selectChat(null) },
                                                    onSendMessage = { type, text, title, sub, payload, payCents, payCur, payStatus ->
                                                        viewModel.sendRichMessage(selectedRoom, myProfile, type, text, title, sub, payload, payCents, payCur, payStatus)
                                                    },
                                                    onSettlePayment = { msgId -> viewModel.markPaymentPaid(selectedRoom.id, msgId) },
                                                    onStartCall = { calleeId, calleeName, callType ->
                                                        viewModel.startCall(myProfile, calleeId, calleeName, callType)
                                                    },
                                                    onCreateGameInvite = { contact, gameType ->
                                                        viewModel.createGameMatch(myProfile, listOf(contact), gameType, selectedRoom) {
                                                            currentTab = PulseTab.GAMES
                                                        }
                                                    },
                                                    onOpenGame = { gameId ->
                                                        viewModel.selectGame(gameId)
                                                        currentTab = PulseTab.GAMES
                                                    },
                                                    onShowMessage = showSnack,
                                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                                )
                                            } else {
                                                Box(modifier = Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = if (chats.isEmpty()) "Add a contact by Phone Code to begin chatting" else "Select a conversation",
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        if (selectedRoom != null) {
                                            ChatThreadPane(
                                                myProfile = myProfile,
                                                chatRoom = selectedRoom,
                                                messages = messages,
                                                contacts = contacts,
                                                showBackButton = true,
                                                onBack = { viewModel.selectChat(null) },
                                                onSendMessage = { type, text, title, sub, payload, payCents, payCur, payStatus ->
                                                    viewModel.sendRichMessage(selectedRoom, myProfile, type, text, title, sub, payload, payCents, payCur, payStatus)
                                                },
                                                onSettlePayment = { msgId -> viewModel.markPaymentPaid(selectedRoom.id, msgId) },
                                                onStartCall = { calleeId, calleeName, callType ->
                                                    viewModel.startCall(myProfile, calleeId, calleeName, callType)
                                                },
                                                onCreateGameInvite = { contact, gameType ->
                                                    viewModel.createGameMatch(myProfile, listOf(contact), gameType, selectedRoom) {
                                                        currentTab = PulseTab.GAMES
                                                    }
                                                },
                                                onOpenGame = { gameId ->
                                                    viewModel.selectGame(gameId)
                                                    currentTab = PulseTab.GAMES
                                                },
                                                onShowMessage = showSnack
                                            )
                                        } else {
                                            ChatsListPane(
                                                myUid = myProfile.userId,
                                                chats = chats,
                                                selectedChatId = selectedChatId,
                                                onSelectChat = { viewModel.selectChat(it.id) },
                                                onGoToContacts = { currentTab = PulseTab.CONTACTS }
                                            )
                                        }
                                    }
                                }

                                PulseTab.SPACES -> {
                                    val selectedSpace = spaces.firstOrNull { it.id == selectedSpaceId }
                                    if (isWideScreen) {
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            SpacesListPane(
                                                spaces = spaces,
                                                contacts = contacts,
                                                selectedSpaceId = selectedSpaceId,
                                                isBusy = isBusy,
                                                onSelectSpace = { viewModel.selectSpace(it.id) },
                                                onCreateSpace = { type, title, desc, code, invitees ->
                                                    viewModel.createSpace(myProfile, type, title, desc, code, invitees)
                                                },
                                                onJoinByCode = { code ->
                                                    viewModel.joinSpaceByCode(myProfile, code)
                                                },
                                                modifier = Modifier.width(340.dp).fillMaxHeight()
                                            )
                                            VerticalDivider()
                                            if (selectedSpace != null) {
                                                SpaceDetailPane(
                                                    myProfile = myProfile,
                                                    space = selectedSpace,
                                                    messages = spaceMessages,
                                                    codelineGames = codelineGames,
                                                    contacts = contacts,
                                                    showBackButton = false,
                                                    isBusy = isBusy,
                                                    onBack = { viewModel.selectSpace(null) },
                                                    onAddMembers = { picked ->
                                                        viewModel.addMembersToSpace(selectedSpace, picked)
                                                    },
                                                    onSendSpaceMessage = { kind, text, title, pyCode, gameId ->
                                                        viewModel.sendSpaceMessage(selectedSpace, myProfile, kind, text, title, pyCode, gameId)
                                                    },
                                                    onPublishCodelineGame = { title, desc, pyCode, mode ->
                                                        viewModel.publishCodelineGame(selectedSpace, myProfile, title, desc, pyCode, mode)
                                                    },
                                                    onRecordScore = { game, score ->
                                                        viewModel.recordCodelineScore(selectedSpace.id, game, myProfile.displayName, score)
                                                    },
                                                    onShowMessage = showSnack,
                                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                                )
                                            } else {
                                                Box(modifier = Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "Create or select a Group, Channel, or Python Codeline",
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        if (selectedSpace != null) {
                                            SpaceDetailPane(
                                                myProfile = myProfile,
                                                space = selectedSpace,
                                                messages = spaceMessages,
                                                codelineGames = codelineGames,
                                                contacts = contacts,
                                                showBackButton = true,
                                                isBusy = isBusy,
                                                onBack = { viewModel.selectSpace(null) },
                                                onAddMembers = { picked ->
                                                    viewModel.addMembersToSpace(selectedSpace, picked)
                                                },
                                                onSendSpaceMessage = { kind, text, title, pyCode, gameId ->
                                                    viewModel.sendSpaceMessage(selectedSpace, myProfile, kind, text, title, pyCode, gameId)
                                                },
                                                onPublishCodelineGame = { title, desc, pyCode, mode ->
                                                    viewModel.publishCodelineGame(selectedSpace, myProfile, title, desc, pyCode, mode)
                                                },
                                                onRecordScore = { game, score ->
                                                    viewModel.recordCodelineScore(selectedSpace.id, game, myProfile.displayName, score)
                                                },
                                                onShowMessage = showSnack
                                            )
                                        } else {
                                            SpacesListPane(
                                                spaces = spaces,
                                                contacts = contacts,
                                                selectedSpaceId = selectedSpaceId,
                                                isBusy = isBusy,
                                                onSelectSpace = { viewModel.selectSpace(it.id) },
                                                onCreateSpace = { type, title, desc, code, invitees ->
                                                    viewModel.createSpace(myProfile, type, title, desc, code, invitees)
                                                },
                                                onJoinByCode = { code ->
                                                    viewModel.joinSpaceByCode(myProfile, code)
                                                }
                                            )
                                        }
                                    }
                                }

                                PulseTab.CONTACTS -> {
                                    ContactsScreen(
                                        myProfile = myProfile,
                                        contacts = contacts,
                                        isBusy = isBusy,
                                        onAddContactByCode = { code, tag ->
                                            viewModel.addContactByCode(myProfile, code, tag)
                                        },
                                        onRemoveContact = { contactUid ->
                                            viewModel.removeContact(myProfile, contactUid)
                                        },
                                        onOpenChat = { contact ->
                                            viewModel.openChatWithContact(myProfile, contact) {
                                                currentTab = PulseTab.CHATS
                                            }
                                        },
                                        onStartCall = { contact, callType ->
                                            viewModel.startCall(myProfile, contact.contactUserId, contact.displayName, callType)
                                        },
                                        onInviteGame = { contact, gameType ->
                                            viewModel.createGameMatch(myProfile, listOf(contact), gameType) {
                                                currentTab = PulseTab.GAMES
                                            }
                                        },
                                        onShowMessage = showSnack
                                    )
                                }

                                PulseTab.GAMES -> {
                                    val selectedGame = games.firstOrNull { it.id == activeGameId }
                                    if (isWideScreen) {
                                        Row(modifier = Modifier.fillMaxSize()) {
                                            GamesListPane(
                                                games = games,
                                                contacts = contacts,
                                                selectedGameId = activeGameId,
                                                onSelectGame = { viewModel.selectGame(it.id) },
                                                onCreateGame = { opponents, gameType ->
                                                    viewModel.createGameMatch(myProfile, opponents, gameType)
                                                },
                                                onGoToContacts = { currentTab = PulseTab.CONTACTS },
                                                modifier = Modifier.width(320.dp).fillMaxHeight()
                                            )
                                            VerticalDivider()
                                            if (selectedGame != null) {
                                                ActiveGamePane(
                                                    match = selectedGame,
                                                    currentUserId = myProfile.userId,
                                                    showBackButton = false,
                                                    onBack = { viewModel.selectGame(null) },
                                                    onChessMove = { st, mv -> viewModel.makeChessMove(selectedGame, st, mv) },
                                                    onLudoRoll = { st -> viewModel.rollLudoDice(selectedGame, st) },
                                                    onLudoMoveToken = { st, tok -> viewModel.moveLudoToken(selectedGame, st, tok) },
                                                    onResign = { viewModel.resignGame(selectedGame) },
                                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                                )
                                            } else {
                                                Box(modifier = Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "Create or select a Chess or Ludo match",
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        if (selectedGame != null) {
                                            ActiveGamePane(
                                                match = selectedGame,
                                                currentUserId = myProfile.userId,
                                                showBackButton = true,
                                                onBack = { viewModel.selectGame(null) },
                                                onChessMove = { st, mv -> viewModel.makeChessMove(selectedGame, st, mv) },
                                                onLudoRoll = { st -> viewModel.rollLudoDice(selectedGame, st) },
                                                onLudoMoveToken = { st, tok -> viewModel.moveLudoToken(selectedGame, st, tok) },
                                                onResign = { viewModel.resignGame(selectedGame) }
                                            )
                                        } else {
                                            GamesListPane(
                                                games = games,
                                                contacts = contacts,
                                                selectedGameId = activeGameId,
                                                onSelectGame = { viewModel.selectGame(it.id) },
                                                onCreateGame = { opponents, gameType ->
                                                    viewModel.createGameMatch(myProfile, opponents, gameType)
                                                },
                                                onGoToContacts = { currentTab = PulseTab.CONTACTS }
                                            )
                                        }
                                    }
                                }

                                PulseTab.PROFILE -> {
                                    ProfileSetupScreen(
                                        uid = myProfile.userId,
                                        email = myProfile.email,
                                        initialDisplayName = myProfile.displayName,
                                        existingProfile = myProfile,
                                        isSaving = isBusy,
                                        onSave = { name, logo, code, status ->
                                            viewModel.saveProfile(myProfile, myProfile.email, name, logo, code, status)
                                        },
                                        onSignOut = onSignOut
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Call Overlay (Voice / Video / Screen Sharing)
                if (activeCall != null) {
                    CallStageOverlay(
                        call = activeCall,
                        currentUserId = myProfile.userId,
                        myName = myProfile.displayName,
                        onToggleMute = { muted -> viewModel.toggleCallMute(activeCall, muted) },
                        onToggleVideo = { videoOn -> viewModel.toggleCallVideo(activeCall, videoOn) },
                        onToggleScreenShare = { sharing -> viewModel.setCallScreenSharing(activeCall, myProfile.displayName, sharing) },
                        onEndCall = { viewModel.endCall(activeCall) }
                    )
                }
            }
        }
    }
}
