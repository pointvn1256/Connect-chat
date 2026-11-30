package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.media.MediaUtils
import com.example.media.VoiceNotePlayer
import com.example.media.VoiceNoteRecorder
import com.example.model.CallType
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.GameType
import com.example.model.MessageType
import com.example.model.PaymentStatus
import com.example.model.SavedContact
import com.example.model.UserProfile
import com.example.ui.components.Obj3DViewer
import com.example.ui.components.ProfileAvatar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChatsListPane(
    myUid: String,
    chats: List<ChatRoom>,
    selectedChatId: String?,
    onSelectChat: (ChatRoom) -> Unit,
    onGoToContacts: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (chats.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp)
                )
                Text("No conversations yet", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Add your first contact by their Phone Code to start chatting, calling, or sharing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onGoToContacts) {
                    Text("Add Contact by Phone Code")
                }
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(chats, key = { it.id }) { room ->
                val isSelected = room.id == selectedChatId
                Surface(
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelectChat(room) }
                        .testTag("chat_list_item_${room.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatar(
                            profileLogo = room.partnerLogo(myUid),
                            displayName = room.partnerName(myUid),
                            size = 48.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = room.partnerName(myUid),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = room.lastMessageText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatThreadPane(
    myProfile: UserProfile,
    chatRoom: ChatRoom,
    messages: List<ChatMessage>,
    contacts: List<SavedContact>,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSendMessage: (
        type: MessageType,
        text: String,
        title: String,
        sub: String,
        payload: String,
        payCents: Long,
        payCurrency: String,
        payStatus: PaymentStatus
    ) -> Unit,
    onSettlePayment: (messageId: String) -> Unit,
    onStartCall: (calleeId: String, calleeName: String, CallType) -> Unit,
    onCreateGameInvite: (SavedContact, GameType) -> Unit,
    onOpenGame: (gameId: String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val partnerId = chatRoom.partnerId(myProfile.userId)
    val partnerName = chatRoom.partnerName(myProfile.userId)
    val partnerLogo = chatRoom.partnerLogo(myProfile.userId)

    var messageInput by remember { mutableStateOf("") }
    var showShareSheet by remember { mutableStateOf(false) }
    var showCodeDialog by remember { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var show3DDialog by remember { mutableStateOf(false) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showCreateFileDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var expanded3DMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var expandedPhotoMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var expandedFileMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var expandedFolderMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var expandedVideoMessage by remember { mutableStateOf<ChatMessage?>(null) }

    // Voice Recording state
    val recorder = remember { VoiceNoteRecorder(context) }
    val player = remember { VoiceNotePlayer(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSec by remember { mutableIntStateOf(0) }
    var recordingAmp by remember { mutableFloatStateOf(0.2f) }
    var playingMsgId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            player.stop()
        }
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            recordingSec = 0
            while (isRecordingVoice) {
                recordingAmp = recorder.pollAmplitude()
                delay(250L)
                recordingSec++
            }
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    if (showBackButton) {
        BackHandler { onBack() }
    }

    // Permissions & Pickers
    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (recorder.start()) {
                isRecordingVoice = true
            } else {
                onShowMessage("Microphone unavailable on this device")
            }
        } else {
            onShowMessage("Microphone permission is needed for voice recording")
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val base64 = MediaUtils.compressImageToBase64(context, uri, maxDim = 640, maxBase64Chars = 240_000)
                if (base64 != null) {
                    onSendMessage(MessageType.PHOTO, "Photo", "Photo.jpg", "Image", base64, 0L, "", PaymentStatus.NONE)
                } else {
                    onShowMessage("Could not process photo")
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val meta = MediaUtils.extractVideoMeta(context, uri)
                onSendMessage(
                    MessageType.VIDEO,
                    meta.localUri,
                    meta.title,
                    "${meta.durationLabel} • ${meta.sizeLabel}",
                    meta.thumbnailBase64,
                    0L,
                    "",
                    PaymentStatus.NONE
                )
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val meta = MediaUtils.readFileMeta(context, uri)
                onSendMessage(
                    MessageType.FILE,
                    meta.name,
                    meta.name,
                    "${meta.mimeType} • ${MediaUtils.formatBytes(meta.sizeBytes)}",
                    meta.previewText,
                    0L,
                    "",
                    PaymentStatus.NONE
                )
            }
        }
    }

    val objFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val meta = MediaUtils.readFileMeta(context, uri)
                if (meta.previewText.isNotBlank()) {
                    onSendMessage(
                        MessageType.MODEL_3D,
                        "3D Model",
                        meta.name,
                        MediaUtils.formatBytes(meta.sizeBytes),
                        meta.previewText,
                        0L,
                        "",
                        PaymentStatus.NONE
                    )
                } else {
                    val (presetName, obj) = MediaUtils.presetModelObj("Crystal Octahedron")
                    onSendMessage(MessageType.MODEL_3D, "3D Model", meta.name.ifBlank { presetName }, "Interactive 3D Mesh", obj, 0L, "", PaymentStatus.NONE)
                }
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            scope.launch {
                val folderMeta = MediaUtils.readFolderTree(context, treeUri)
                onSendMessage(
                    MessageType.FOLDER,
                    "Folder: ${folderMeta.folderName}",
                    folderMeta.folderName,
                    "${folderMeta.itemCount} items • ${MediaUtils.formatBytes(folderMeta.totalBytes)}",
                    folderMeta.manifestText,
                    0L,
                    "",
                    PaymentStatus.NONE
                )
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Thread Top Bar with Voice Call, Video Call, Screen Share
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                    }
                }
                ProfileAvatar(profileLogo = partnerLogo, displayName = partnerName, size = 40.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(partnerName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Encrypted room • Phone & PC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(
                    onClick = { onStartCall(partnerId, partnerName, CallType.AUDIO) },
                    modifier = Modifier.testTag("thread_voice_call_button")
                ) {
                    Icon(Icons.Default.Call, contentDescription = "Voice Call")
                }
                IconButton(
                    onClick = { onStartCall(partnerId, partnerName, CallType.VIDEO) },
                    modifier = Modifier.testTag("thread_video_call_button")
                ) {
                    Icon(Icons.Default.Videocam, contentDescription = "Video Call")
                }
                IconButton(
                    onClick = { onStartCall(partnerId, partnerName, CallType.SCREEN_SHARE) },
                    modifier = Modifier.testTag("thread_screen_share_button")
                ) {
                    Icon(Icons.Default.ScreenShare, contentDescription = "Screen Share")
                }
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == myProfile.userId
                MessageBubble(
                    message = msg,
                    isMine = isMine,
                    isPlayingVoice = playingMsgId == msg.id,
                    onToggleVoice = {
                        if (playingMsgId == msg.id) {
                            player.stop()
                            playingMsgId = null
                        } else {
                            playingMsgId = msg.id
                            player.playBase64(msg.id, msg.attachmentPayload) {
                                playingMsgId = null
                            }
                        }
                    },
                    onExpand3D = { expanded3DMessage = msg },
                    onExpandPhoto = { expandedPhotoMessage = msg },
                    onOpenFile = { expandedFileMessage = msg },
                    onOpenFolder = { expandedFolderMessage = msg },
                    onOpenVideo = { expandedVideoMessage = msg },
                    onSettlePayment = { onSettlePayment(msg.id) },
                    onOpenGame = { onOpenGame(msg.gameId) },
                    onShowToast = onShowMessage
                )
            }
        }

        // Composer / Voice Recorder Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 4.dp
        ) {
            if (isRecordingVoice) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(onClick = {
                        recorder.cancel()
                        isRecordingVoice = false
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel recording", tint = MaterialTheme.colorScheme.error)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val secs = recordingSec / 4
                        Text(
                            text = String.format("Recording Voice Note... %d:%02d", secs / 60, secs % 60),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        LinearProgressIndicator(
                            progress = { recordingAmp },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Button(
                        onClick = {
                            isRecordingVoice = false
                            val recorded = recorder.stopAndEncodeBase64()
                            if (recorded != null) {
                                val (b64, durMs) = recorded
                                val durLabel = String.format("%d:%02d", (durMs / 1000) / 60, (durMs / 1000) % 60)
                                onSendMessage(MessageType.VOICE, "Voice Note", "Voice Recording", durLabel, b64, 0L, "", PaymentStatus.NONE)
                            } else {
                                onShowMessage("Voice recording was empty or too long")
                            }
                        },
                        modifier = Modifier.testTag("send_voice_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Send")
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { showShareSheet = true },
                        modifier = Modifier.testTag("attach_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Share Code, Media, 3D, File, Payment, Game")
                    }
                    OutlinedTextField(
                        value = messageInput,
                        onValueChange = { messageInput = it },
                        placeholder = { Text("Message $partnerName...") },
                        maxLines = 4,
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { event ->
                                // PC / Hardware keyboard Enter-to-send (Shift+Enter adds newline)
                                if (event.type == KeyEventType.KeyDown && event.key == Key.Enter && !event.isShiftPressed) {
                                    val trimmed = messageInput.trim()
                                    if (trimmed.isNotEmpty()) {
                                        onSendMessage(MessageType.TEXT, trimmed, "", "", "", 0L, "", PaymentStatus.NONE)
                                        messageInput = ""
                                    }
                                    true
                                } else false
                            }
                            .testTag("chat_message_input")
                    )
                    if (messageInput.isBlank()) {
                        IconButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    if (recorder.start()) isRecordingVoice = true
                                    else onShowMessage("Microphone unavailable")
                                } else {
                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.testTag("record_voice_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "Record Voice Note", tint = MaterialTheme.colorScheme.secondary)
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val trimmed = messageInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    onSendMessage(MessageType.TEXT, trimmed, "", "", "", 0L, "", PaymentStatus.NONE)
                                    messageInput = ""
                                }
                            },
                            modifier = Modifier.testTag("send_message_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }

    if (showShareSheet) {
        ShareAttachmentSheet(
            onDismiss = { showShareSheet = false },
            onSelect = { opt ->
                when (opt) {
                    ShareMenuOption.CODE -> showCodeDialog = true
                    ShareMenuOption.PHOTO -> {
                        try {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        } catch (_: ActivityNotFoundException) {
                            onShowMessage("Photo picker unavailable on this device")
                        }
                    }
                    ShareMenuOption.VIDEO -> {
                        try {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        } catch (_: ActivityNotFoundException) {
                            onShowMessage("Video picker unavailable on this device")
                        }
                    }
                    ShareMenuOption.LINK -> showLinkDialog = true
                    ShareMenuOption.MODEL_3D -> show3DDialog = true
                    ShareMenuOption.FOLDER -> {
                        try {
                            folderPicker.launch(null)
                        } catch (_: ActivityNotFoundException) {
                            showCreateFolderDialog = true
                        }
                    }
                    ShareMenuOption.FILE -> {
                        try {
                            filePicker.launch(arrayOf("*/*"))
                        } catch (_: ActivityNotFoundException) {
                            showCreateFileDialog = true
                        }
                    }
                    ShareMenuOption.PAYMENT -> showPaymentDialog = true
                    ShareMenuOption.CHESS, ShareMenuOption.LUDO -> {
                        val targetContact = contacts.firstOrNull { it.contactUserId == partnerId }
                            ?: SavedContact(
                                id = partnerId,
                                contactUserId = partnerId,
                                phoneCode = "DIRECT",
                                displayName = partnerName,
                                profileLogo = partnerLogo,
                                chatId = chatRoom.id
                            )
                        onCreateGameInvite(targetContact, if (opt == ShareMenuOption.CHESS) GameType.CHESS else GameType.LUDO)
                    }
                }
            }
        )
    }

    if (showCodeDialog) {
        CodeSnippetDialog(
            onDismiss = { showCodeDialog = false },
            onSend = { lang, title, code ->
                showCodeDialog = false
                onSendMessage(MessageType.CODE, code, title, lang, code, 0L, "", PaymentStatus.NONE)
            }
        )
    }

    if (showLinkDialog) {
        ShareLinkDialog(
            onDismiss = { showLinkDialog = false },
            onSend = { title, url ->
                showLinkDialog = false
                onSendMessage(MessageType.LINK, url, title, Uri.parse(url).host ?: "Web Link", url, 0L, "", PaymentStatus.NONE)
            }
        )
    }

    if (show3DDialog) {
        Share3DModelDialog(
            onDismiss = { show3DDialog = false },
            onPickObjFile = {
                try {
                    objFilePicker.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    onShowMessage("File picker unavailable; select a 3D mesh preset instead")
                }
            },
            onSendPreset = { modelName, obj ->
                show3DDialog = false
                onSendMessage(MessageType.MODEL_3D, "Interactive 3D Model", modelName, "Wavefront OBJ Mesh", obj, 0L, "", PaymentStatus.NONE)
            }
        )
    }

    if (showPaymentDialog) {
        SharePaymentDialog(
            partnerName = partnerName,
            onDismiss = { showPaymentDialog = false },
            onSend = { cents, currency, note, method, upiUri, status ->
                showPaymentDialog = false
                onSendMessage(MessageType.PAYMENT, note, method, currency, upiUri, cents, currency, status)
            }
        )
    }

    if (showCreateFileDialog) {
        InAppCreateFileDialog(
            onDismiss = { showCreateFileDialog = false },
            onPickFromDevice = {
                try {
                    filePicker.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    onShowMessage("No system file manager installed; create your file directly here")
                }
            },
            onSendFile = { name, mime, content ->
                showCreateFileDialog = false
                val bytesLen = content.toByteArray(Charsets.UTF_8).size.toLong()
                onSendMessage(
                    MessageType.FILE,
                    name,
                    name,
                    "$mime • ${MediaUtils.formatBytes(bytesLen)}",
                    content,
                    0L,
                    "",
                    PaymentStatus.NONE
                )
            }
        )
    }

    if (showCreateFolderDialog) {
        InAppCreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onPickFromDevice = {
                try {
                    folderPicker.launch(null)
                } catch (_: ActivityNotFoundException) {
                    onShowMessage("No system folder picker installed; build your folder manifest here")
                }
            },
            onSendFolder = { folderName, itemsText ->
                showCreateFolderDialog = false
                val itemCount = itemsText.lines().count { it.isNotBlank() }
                onSendMessage(
                    MessageType.FOLDER,
                    "Folder: $folderName",
                    folderName,
                    "$itemCount items",
                    itemsText,
                    0L,
                    "",
                    PaymentStatus.NONE
                )
            }
        )
    }

    expanded3DMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { expanded3DMessage = null },
            title = { Text(msg.attachmentTitle.ifBlank { "3D Model Viewer" }) },
            text = {
                Obj3DViewer(
                    modelName = msg.attachmentTitle,
                    objSource = msg.attachmentPayload,
                    height = 300.dp,
                    autoSpin = false,
                    showZoomSlider = true
                )
            },
            confirmButton = {
                TextButton(onClick = { expanded3DMessage = null }) { Text("Close") }
            }
        )
    }

    expandedPhotoMessage?.let { msg ->
        val bmp = remember(msg.attachmentPayload) { MediaUtils.decodeBase64Bitmap(msg.attachmentPayload) }
        AlertDialog(
            onDismissRequest = { expandedPhotoMessage = null },
            title = { Text(msg.attachmentTitle.ifBlank { "Photo" }) },
            text = {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Full photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(MaterialTheme.shapes.medium)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { expandedPhotoMessage = null }) { Text("Close") }
            }
        )
    }

    expandedFileMessage?.let { msg ->
        InAppFileViewerDialog(
            message = msg,
            onDismiss = { expandedFileMessage = null },
            onShowMessage = onShowMessage
        )
    }

    expandedFolderMessage?.let { msg ->
        InAppFolderViewerDialog(
            message = msg,
            onDismiss = { expandedFolderMessage = null }
        )
    }

    expandedVideoMessage?.let { msg ->
        InAppVideoViewerDialog(
            message = msg,
            onDismiss = { expandedVideoMessage = null },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    isPlayingVoice: Boolean,
    onToggleVoice: () -> Unit,
    onExpand3D: () -> Unit,
    onExpandPhoto: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenVideo: () -> Unit,
    onSettlePayment: () -> Unit,
    onOpenGame: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val msgType = MessageType.fromRaw(message.messageType)

    val containerColor = if (isMine) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = containerColor),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isMine) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                when (msgType) {
                    MessageType.TEXT -> {
                        Text(message.textContent, style = MaterialTheme.typography.bodyMedium)
                    }

                    MessageType.VOICE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = onToggleVoice,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingVoice) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play voice recording",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Column {
                                Text("Voice Recording", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = if (isPlayingVoice) "Playing... (${message.attachmentSub})" else "Duration ${message.attachmentSub}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }

                    MessageType.CODE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("${message.attachmentTitle} (${message.attachmentSub})", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(message.attachmentPayload.ifBlank { message.textContent }))
                                    onShowToast("Code copied")
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy code", modifier = Modifier.size(16.dp))
                            }
                        }
                        Surface(
                            color = Color(0xFF060B17),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = message.attachmentPayload.ifBlank { message.textContent },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF67E8F9),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    MessageType.PHOTO -> {
                        val bmp = remember(message.attachmentPayload) { MediaUtils.decodeBase64Bitmap(message.attachmentPayload) }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Shared photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onExpandPhoto() }
                            )
                        } else {
                            Text("Photo attachment", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    MessageType.VIDEO -> {
                        val thumb = remember(message.attachmentPayload) { MediaUtils.decodeBase64Bitmap(message.attachmentPayload) }
                        if (thumb != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onOpenVideo() }
                            ) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = "Video thumbnail",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = Color.Black.copy(alpha = 0.6f),
                                    shape = CircleShape,
                                    modifier = Modifier.align(Alignment.Center).size(48.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.padding(10.dp))
                                }
                            }
                        } else {
                            OutlinedButton(onClick = onOpenVideo) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Preview Video")
                            }
                        }
                        Text("${message.attachmentTitle} • ${message.attachmentSub}", style = MaterialTheme.typography.labelMedium)
                    }

                    MessageType.LINK -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.clickable {
                                try {
                                    val url = message.attachmentPayload.ifBlank { message.textContent }
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                    if (intent.resolveActivity(context.packageManager) != null) {
                                        uriHandler.openUri(url)
                                    } else {
                                        clipboard.setText(AnnotatedString(url))
                                        onShowToast("No browser app available — link copied to clipboard")
                                    }
                                } catch (_: Exception) {
                                    onShowToast("Unable to open link")
                                }
                            }
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(message.attachmentTitle, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(message.attachmentSub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Icon(Icons.Default.OpenInNew, contentDescription = "Open link", modifier = Modifier.size(16.dp))
                        }
                    }

                    MessageType.MODEL_3D -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.ViewInAr, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(message.attachmentTitle, style = MaterialTheme.typography.labelLarge)
                            }
                            TextButton(onClick = onExpand3D) { Text("Inspect 3D") }
                        }
                        Obj3DViewer(
                            modelName = message.attachmentTitle,
                            objSource = message.attachmentPayload,
                            height = 170.dp,
                            autoSpin = true
                        )
                    }

                    MessageType.FOLDER -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenFolder() },
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Column {
                                        Text(message.attachmentTitle, style = MaterialTheme.typography.labelLarge)
                                        Text(message.attachmentSub, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                TextButton(onClick = onOpenFolder) { Text("Open") }
                            }
                            if (message.attachmentPayload.isNotBlank()) {
                                HorizontalDivider()
                                Text(
                                    text = message.attachmentPayload.lines().take(6).joinToString("\n"),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.verticalScroll(rememberScrollState()).height(72.dp)
                                )
                            }
                        }
                    }

                    MessageType.FILE -> {
                        Column(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenFile() },
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text(message.attachmentTitle, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(message.attachmentSub, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                TextButton(onClick = onOpenFile) { Text("Open") }
                            }
                            if (message.attachmentPayload.isNotBlank() && !message.attachmentPayload.startsWith("B64:")) {
                                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.small) {
                                    Text(
                                        text = message.attachmentPayload.take(260),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }

                    MessageType.PAYMENT -> {
                        val payStatus = PaymentStatus.fromRaw(message.paymentStatus)
                        val formattedAmt = String.format("%.2f", message.paymentAmountCents / 100.0)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.AttachMoney, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${message.paymentCurrency} $formattedAmt", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("${message.textContent} • ${message.attachmentTitle}", style = MaterialTheme.typography.bodySmall)
                            }
                            Surface(
                                color = if (payStatus == PaymentStatus.PAID) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = payStatus.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (payStatus != PaymentStatus.PAID) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (message.attachmentPayload.startsWith("upi://")) {
                                    OutlinedButton(onClick = {
                                        try { uriHandler.openUri(message.attachmentPayload) }
                                        catch (_: Exception) { onShowToast("No UPI app installed") }
                                    }) {
                                        Text("Pay via UPI")
                                    }
                                }
                                Button(onClick = onSettlePayment) {
                                    Text("Mark Paid")
                                }
                            }
                        }
                    }

                    MessageType.GAME_INVITE -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Casino, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(message.attachmentTitle, style = MaterialTheme.typography.labelLarge)
                                Text(message.textContent, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Button(
                            onClick = onOpenGame,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open ${message.gameType.lowercase().replaceFirstChar { it.uppercase() }} Board")
                        }
                    }
                }
            }
        }
    }
}
