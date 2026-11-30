package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PulseRepository
import com.example.game.ChessColor
import com.example.game.ChessEngine
import com.example.game.ChessMove
import com.example.game.ChessState
import com.example.game.LudoEngine
import com.example.game.LudoState
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.CodelineGame
import com.example.model.CommunitySpace
import com.example.model.GameMatch
import com.example.model.GameStatus
import com.example.model.GameType
import com.example.model.MessageType
import com.example.model.PaymentStatus
import com.example.model.PythonGameMode
import com.example.model.SavedContact
import com.example.model.SpaceMessage
import com.example.model.SpaceMessageKind
import com.example.model.SpaceType
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PulseViewModel(
    private val repository: PulseRepository,
    val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Stream error in $tag", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync data"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("profile")

    val contactsState: StateFlow<UiState<List<SavedContact>>> =
        repository.observeContacts(currentUserId).toUiStateFlow("contacts")

    val chatsState: StateFlow<UiState<List<ChatRoom>>> =
        repository.observeChats(currentUserId).toUiStateFlow("chats")

    val callsState: StateFlow<UiState<List<CallSession>>> =
        repository.observeCalls(currentUserId).toUiStateFlow("calls")

    val gamesState: StateFlow<UiState<List<GameMatch>>> =
        repository.observeGames(currentUserId).toUiStateFlow("games")

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _selectedChatId.flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(chatId, currentUserId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Messages stream error", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Success(emptyList())
        )

    val spacesState: StateFlow<UiState<List<CommunitySpace>>> =
        repository.observeSpaces(currentUserId).toUiStateFlow("spaces")

    private val _selectedSpaceId = MutableStateFlow<String?>(null)
    val selectedSpaceId: StateFlow<String?> = _selectedSpaceId.asStateFlow()

    val spaceMessagesState: StateFlow<UiState<List<SpaceMessage>>> =
        _selectedSpaceId.flatMapLatest { spaceId ->
            if (spaceId.isNullOrBlank()) {
                flowOf<UiState<List<SpaceMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeSpaceMessages(spaceId, currentUserId)
                    .map<List<SpaceMessage>, UiState<List<SpaceMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Space messages stream error", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load space messages"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Success(emptyList())
        )

    val codelineGamesState: StateFlow<UiState<List<CodelineGame>>> =
        _selectedSpaceId.flatMapLatest { spaceId ->
            if (spaceId.isNullOrBlank()) {
                flowOf<UiState<List<CodelineGame>>>(UiState.Success(emptyList()))
            } else {
                repository.observeCodelineGames(spaceId, currentUserId)
                    .map<List<CodelineGame>, UiState<List<CodelineGame>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Codeline games stream error", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load Codeline games"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Success(emptyList())
        )

    private val _activeGameId = MutableStateFlow<String?>(null)
    val activeGameId: StateFlow<String?> = _activeGameId.asStateFlow()

    private val _activeCallId = MutableStateFlow<String?>(null)
    val activeCallId: StateFlow<String?> = _activeCallId.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun selectChat(chatId: String?) {
        _selectedChatId.value = chatId
    }

    fun selectSpace(spaceId: String?) {
        _selectedSpaceId.value = spaceId
    }

    fun selectGame(gameId: String?) {
        _activeGameId.value = gameId
    }

    fun selectCall(callId: String?) {
        _activeCallId.value = callId
    }

    fun saveProfile(
        existingProfile: UserProfile?,
        email: String,
        displayName: String,
        profileLogo: String,
        phoneCode: String,
        statusText: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveUserProfile(
                existingProfile = existingProfile,
                email = email,
                displayName = displayName,
                profileLogo = profileLogo,
                rawPhoneCode = phoneCode,
                statusText = statusText
            )
            _isBusy.value = false
            res.onSuccess {
                _toastMessages.tryEmit("Profile & Phone Code saved: ${it.phoneCode}")
                onComplete(true)
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Failed to save profile")
                onComplete(false)
            }
        }
    }

    fun addContactByCode(
        myProfile: UserProfile,
        phoneCode: String,
        relationTag: String,
        onAdded: (SavedContact) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addContactByPhoneCode(myProfile, phoneCode, relationTag)
            _isBusy.value = false
            res.onSuccess { contact ->
                _toastMessages.tryEmit("Added ${contact.displayName} (${contact.phoneCode})")
                onAdded(contact)
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Could not add contact")
            }
        }
    }

    fun removeContact(myProfile: UserProfile, contactUid: String) {
        viewModelScope.launch {
            val res = repository.removeContact(myProfile, contactUid)
            res.onSuccess {
                _toastMessages.tryEmit("Contact removed")
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Failed to remove contact")
            }
        }
    }

    fun openChatWithContact(
        myProfile: UserProfile,
        contact: SavedContact,
        onOpened: (ChatRoom) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.ensureChatRoom(myProfile, contact)
            res.onSuccess { room ->
                _selectedChatId.value = room.id
                onOpened(room)
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Failed to open chat")
            }
        }
    }

    fun sendRichMessage(
        chatRoom: ChatRoom,
        senderProfile: UserProfile,
        messageType: MessageType,
        textContent: String,
        attachmentTitle: String = "",
        attachmentSub: String = "",
        attachmentPayload: String = "",
        paymentAmountCents: Long = 0L,
        paymentCurrency: String = "",
        paymentStatus: PaymentStatus = PaymentStatus.NONE
    ) {
        viewModelScope.launch {
            val res = repository.sendMessage(
                chatRoom = chatRoom,
                senderProfile = senderProfile,
                messageType = messageType,
                textContent = textContent,
                attachmentTitle = attachmentTitle,
                attachmentSub = attachmentSub,
                attachmentPayload = attachmentPayload,
                paymentAmountCents = paymentAmountCents,
                paymentCurrency = paymentCurrency,
                paymentStatus = paymentStatus
            )
            res.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Failed to send message")
            }
        }
    }

    fun markPaymentPaid(chatId: String, messageId: String) {
        viewModelScope.launch {
            repository.settlePaymentMessage(chatId, messageId)
                .onSuccess { _toastMessages.tryEmit("Payment marked as Paid") }
                .onFailure { _toastMessages.tryEmit(it.localizedMessage ?: "Failed to update payment") }
        }
    }

    // --- Calls ---

    fun startCall(
        myProfile: UserProfile,
        calleeId: String,
        calleeName: String,
        callType: CallType
    ) {
        viewModelScope.launch {
            val res = repository.startCall(myProfile, calleeId, calleeName, callType)
            res.onSuccess { session ->
                _activeCallId.value = session.id
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Could not start call")
            }
        }
    }

    fun acceptCall(call: CallSession) {
        viewModelScope.launch {
            repository.updateCall(
                call.id,
                mapOf(
                    "status" to CallStatus.ACTIVE.name,
                    "liveCaption" to "Connected"
                )
            ).onSuccess {
                _activeCallId.value = call.id
            }
        }
    }

    fun declineCall(call: CallSession) {
        viewModelScope.launch {
            repository.updateCall(
                call.id,
                mapOf(
                    "status" to CallStatus.DECLINED.name,
                    "liveCaption" to "Call declined"
                )
            )
            if (_activeCallId.value == call.id) _activeCallId.value = null
        }
    }

    fun endCall(call: CallSession) {
        viewModelScope.launch {
            repository.updateCall(
                call.id,
                mapOf(
                    "status" to CallStatus.ENDED.name,
                    "screenSharingBy" to "",
                    "liveCaption" to "Call ended"
                )
            )
            if (_activeCallId.value == call.id) _activeCallId.value = null
        }
    }

    fun toggleCallMute(call: CallSession, muted: Boolean) {
        viewModelScope.launch {
            val key = if (call.callerId == currentUserId) "callerMuted" else "calleeMuted"
            repository.updateCall(call.id, mapOf(key to muted))
        }
    }

    fun toggleCallVideo(call: CallSession, videoOn: Boolean) {
        viewModelScope.launch {
            val key = if (call.callerId == currentUserId) "callerVideoOn" else "calleeVideoOn"
            repository.updateCall(
                call.id,
                mapOf(
                    key to videoOn,
                    "callType" to if (videoOn) CallType.VIDEO.name else CallType.AUDIO.name
                )
            )
        }
    }

    fun setCallScreenSharing(call: CallSession, myName: String, sharing: Boolean) {
        viewModelScope.launch {
            repository.updateCall(
                call.id,
                mapOf(
                    "callType" to if (sharing) CallType.SCREEN_SHARE.name else CallType.VIDEO.name,
                    "screenSharingBy" to if (sharing) currentUserId else "",
                    "liveCaption" to if (sharing) "$myName is sharing screen" else "Screen sharing stopped"
                )
            )
        }
    }

    // --- Multiplayer Chess & Ludo ---

    fun createGameMatch(
        host: UserProfile,
        opponents: List<SavedContact>,
        gameType: GameType,
        chatRoomForInvite: ChatRoom? = null,
        onCreated: (GameMatch) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val initialBoard = when (gameType) {
                GameType.CHESS -> ChessState.INITIAL_SERIALIZED
                GameType.LUDO -> LudoState.initial(1 + opponents.take(3).size).serialize()
                GameType.NONE -> ""
            }
            val res = repository.createGameMatch(
                host = host,
                opponents = opponents,
                gameType = gameType,
                initialBoardState = initialBoard,
                chatRoomForInvite = chatRoomForInvite
            )
            _isBusy.value = false
            res.onSuccess { match ->
                _activeGameId.value = match.id
                _toastMessages.tryEmit("${gameType.name} match created!")
                onCreated(match)
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Failed to create match")
            }
        }
    }

    fun makeChessMove(match: GameMatch, state: ChessState, move: ChessMove) {
        viewModelScope.launch {
            val nextState = ChessEngine.applyMove(state, move)
            val legalNext = ChessEngine.allLegalMoves(nextState)
            val inCheck = ChessEngine.isKingInCheck(nextState, nextState.turn)
            val isCheckmate = legalNext.isEmpty() && inCheck
            val isStalemate = legalNext.isEmpty() && !inCheck

            val myIndex = match.memberUids.indexOf(currentUserId).coerceAtLeast(0)
            val nextTurnIdx = if (nextState.turn == ChessColor.WHITE) 0 else 1
            val winnerId = if (isCheckmate) currentUserId else ""
            val winnerName = if (isCheckmate) match.playerNames.getOrNull(myIndex).orEmpty() else ""
            val status = if (isCheckmate || isStalemate) GameStatus.FINISHED else GameStatus.ACTIVE
            val note = when {
                isCheckmate -> "${move.algebraic()} — Checkmate!"
                isStalemate -> "${move.algebraic()} — Stalemate Draw"
                inCheck -> "${move.algebraic()} — Check!"
                else -> move.algebraic()
            }

            repository.updateGameMatch(
                gameId = match.id,
                boardState = nextState.serialize(),
                currentTurnIndex = nextTurnIdx.coerceIn(0, (match.memberUids.size - 1).coerceAtLeast(0)),
                moveCount = match.moveCount + 1L,
                lastMoveText = note,
                diceValue = 0,
                status = status,
                winnerId = winnerId,
                winnerName = winnerName
            )
        }
    }

    fun rollLudoDice(match: GameMatch, state: LudoState) {
        viewModelScope.launch {
            val playerIdx = match.currentTurnIndex.toInt().coerceIn(0, match.memberUids.lastIndex)
            if (match.memberUids.getOrNull(playerIdx) != currentUserId) return@launch
            if (state.awaitMove) return@launch

            val rolled = (1..6).random()
            val playerName = match.playerNames.getOrNull(playerIdx) ?: "Player"
            val legal = LudoEngine.legalTokenIndices(state, playerIdx, rolled)
            if (legal.isEmpty()) {
                val nextTurn = (playerIdx + 1) % match.memberUids.size
                repository.updateGameMatch(
                    gameId = match.id,
                    boardState = state.copy(awaitMove = false).serialize(),
                    currentTurnIndex = nextTurn,
                    moveCount = match.moveCount + 1L,
                    lastMoveText = "$playerName rolled $rolled (no valid move)",
                    diceValue = rolled
                )
            } else if (legal.size == 1) {
                // Auto-move only legal token for snappy multiplayer flow
                val moveRes = LudoEngine.moveToken(state, playerIdx, legal.first(), rolled, playerName)
                val winUid = moveRes.winnerPlayerIndex?.let { match.memberUids.getOrNull(it) }.orEmpty()
                val winName = moveRes.winnerPlayerIndex?.let { match.playerNames.getOrNull(it) }.orEmpty()
                repository.updateGameMatch(
                    gameId = match.id,
                    boardState = moveRes.nextState.serialize(),
                    currentTurnIndex = moveRes.nextTurnIndex,
                    moveCount = match.moveCount + 1L,
                    lastMoveText = moveRes.moveText,
                    diceValue = rolled,
                    status = if (winUid.isNotEmpty()) GameStatus.FINISHED else GameStatus.ACTIVE,
                    winnerId = winUid,
                    winnerName = winName
                )
            } else {
                repository.updateGameMatch(
                    gameId = match.id,
                    boardState = state.copy(awaitMove = true).serialize(),
                    currentTurnIndex = playerIdx,
                    moveCount = match.moveCount + 1L,
                    lastMoveText = "$playerName rolled $rolled — pick a token",
                    diceValue = rolled
                )
            }
        }
    }

    fun moveLudoToken(match: GameMatch, state: LudoState, tokenIdx: Int) {
        viewModelScope.launch {
            val playerIdx = match.currentTurnIndex.toInt().coerceIn(0, match.memberUids.lastIndex)
            if (match.memberUids.getOrNull(playerIdx) != currentUserId) return@launch
            if (!state.awaitMove) return@launch
            val dice = match.diceValue.toInt()
            val legal = LudoEngine.legalTokenIndices(state, playerIdx, dice)
            if (tokenIdx !in legal) return@launch

            val playerName = match.playerNames.getOrNull(playerIdx) ?: "Player"
            val moveRes = LudoEngine.moveToken(state, playerIdx, tokenIdx, dice, playerName)
            val winUid = moveRes.winnerPlayerIndex?.let { match.memberUids.getOrNull(it) }.orEmpty()
            val winName = moveRes.winnerPlayerIndex?.let { match.playerNames.getOrNull(it) }.orEmpty()
            repository.updateGameMatch(
                gameId = match.id,
                boardState = moveRes.nextState.serialize(),
                currentTurnIndex = moveRes.nextTurnIndex,
                moveCount = match.moveCount + 1L,
                lastMoveText = moveRes.moveText,
                diceValue = dice,
                status = if (winUid.isNotEmpty()) GameStatus.FINISHED else GameStatus.ACTIVE,
                winnerId = winUid,
                winnerName = winName
            )
        }
    }

    fun resignGame(match: GameMatch) {
        viewModelScope.launch {
            val oppIndex = match.memberUids.indexOfFirst { it != currentUserId }.takeIf { it >= 0 } ?: 0
            val winnerId = match.memberUids.getOrNull(oppIndex).orEmpty()
            val winnerName = match.playerNames.getOrNull(oppIndex).orEmpty()
            val myName = match.playerNames.getOrNull(match.memberUids.indexOf(currentUserId)).orEmpty()
            repository.updateGameMatch(
                gameId = match.id,
                boardState = match.boardState,
                currentTurnIndex = match.currentTurnIndex.toInt(),
                moveCount = match.moveCount + 1L,
                lastMoveText = "$myName resigned",
                diceValue = match.diceValue.toInt(),
                status = GameStatus.FINISHED,
                winnerId = winnerId,
                winnerName = winnerName
            )
        }
    }

    // --- Groups, Channels & Codelines ---

    fun createSpace(
        owner: UserProfile,
        spaceType: SpaceType,
        title: String,
        description: String,
        joinCode: String,
        initialContacts: List<SavedContact>,
        allowJoinByCode: Boolean = true,
        onCreated: (CommunitySpace) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createSpace(
                owner = owner,
                spaceType = spaceType,
                title = title,
                description = description,
                rawJoinCode = joinCode,
                initialContacts = initialContacts,
                allowJoinByCode = allowJoinByCode
            )
            _isBusy.value = false
            res.onSuccess { space ->
                _selectedSpaceId.value = space.id
                _toastMessages.tryEmit("${spaceType.label} '${space.title}' created (${space.joinCode})")
                onCreated(space)
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Failed to create ${spaceType.label}")
            }
        }
    }

    fun joinSpaceByCode(
        myProfile: UserProfile,
        joinCode: String,
        onJoined: (CommunitySpace) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.joinSpaceByCode(myProfile, joinCode)
            _isBusy.value = false
            res.onSuccess { space ->
                _selectedSpaceId.value = space.id
                _toastMessages.tryEmit("Joined ${space.title}")
                onJoined(space)
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Could not join with code")
            }
        }
    }

    fun addMembersToSpace(
        space: CommunitySpace,
        contacts: List<SavedContact>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addMembersToSpace(space, contacts)
            _isBusy.value = false
            res.onSuccess { count ->
                _toastMessages.tryEmit("Added $count member(s) to ${space.title}")
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Could not add members")
            }
        }
    }

    fun sendSpaceMessage(
        space: CommunitySpace,
        senderProfile: UserProfile,
        messageKind: SpaceMessageKind,
        textContent: String,
        codeTitle: String = "",
        pythonCode: String = "",
        linkedGameId: String = ""
    ) {
        viewModelScope.launch {
            val res = repository.sendSpaceMessage(
                space = space,
                senderProfile = senderProfile,
                messageKind = messageKind,
                textContent = textContent,
                codeTitle = codeTitle,
                pythonCode = pythonCode,
                linkedGameId = linkedGameId
            )
            res.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Failed to post message")
            }
        }
    }

    fun publishCodelineGame(
        space: CommunitySpace,
        creator: UserProfile,
        title: String,
        description: String,
        pythonCode: String,
        gameMode: PythonGameMode,
        onPublished: (CodelineGame) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.publishCodelineGame(
                space = space,
                creator = creator,
                title = title,
                description = description,
                pythonCode = pythonCode,
                gameMode = gameMode
            )
            _isBusy.value = false
            res.onSuccess { game ->
                _toastMessages.tryEmit("Published '${game.title}' to ${space.title}!")
                onPublished(game)
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Failed to publish Python game")
            }
        }
    }

    fun recordCodelineScore(
        spaceId: String,
        game: CodelineGame,
        playerName: String,
        score: Long
    ) {
        viewModelScope.launch {
            repository.recordCodelineGameScore(spaceId, game, playerName, score)
                .onSuccess {
                    if (score > game.topScore) {
                        _toastMessages.tryEmit("New Codeline High Score on ${game.title}: $score!")
                    }
                }
                .onFailure { err ->
                    _toastMessages.tryEmit(err.localizedMessage ?: "Could not save score")
                }
        }
    }

    private companion object {
        const val TAG = "PulseVM"
    }
}
