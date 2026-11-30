package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.PythonGameTemplates
import com.example.model.CodelineGame
import com.example.model.CommunitySpace
import com.example.model.PythonGameMode
import com.example.model.SavedContact
import com.example.model.SpaceMessage
import com.example.model.SpaceMessageKind
import com.example.model.SpaceType
import com.example.model.UserProfile
import com.example.model.generateDefaultSpaceCode
import com.example.model.normalizePhoneCode

@Composable
fun SpacesListPane(
    spaces: List<CommunitySpace>,
    contacts: List<SavedContact>,
    selectedSpaceId: String?,
    isBusy: Boolean,
    onSelectSpace: (CommunitySpace) -> Unit,
    onCreateSpace: (
        type: SpaceType,
        title: String,
        description: String,
        joinCode: String,
        invitees: List<SavedContact>
    ) -> Unit,
    onJoinByCode: (joinCode: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var filterType by remember { mutableStateOf<SpaceType?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var initialCreateType by remember { mutableStateOf(SpaceType.CODELINE) }
    var showJoinDialog by remember { mutableStateOf(false) }

    val filtered = remember(spaces, filterType) {
        if (filterType == null) spaces else spaces.filter { it.spaceType == filterType?.name }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        initialCreateType = filterType ?: SpaceType.CODELINE
                        showCreateDialog = true
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).testTag("create_space_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create")
                }
                OutlinedButton(
                    onClick = { showJoinDialog = true },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).testTag("join_space_button")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Join Code")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = filterType == null,
                    onClick = { filterType = null },
                    label = { Text("All (${spaces.size})") }
                )
                SpaceType.entries.forEach { st ->
                    FilterChip(
                        selected = filterType == st,
                        onClick = { filterType = if (filterType == st) null else st },
                        label = { Text("${st.label}s") },
                        leadingIcon = {
                            Icon(spaceIcon(st), contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }

        HorizontalDivider()

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = spaceIcon(filterType ?: SpaceType.CODELINE),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp)
                    )
                    Text(
                        text = "No Groups, Channels, or Codelines yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Create your own Group, Broadcast Channel, or Python Codeline where members paste Python code and play games together.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { showCreateDialog = true }) {
                        Text("Create Group / Channel / Codeline")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { space ->
                    val sType = SpaceType.fromRaw(space.spaceType)
                    val isSelected = space.id == selectedSpaceId
                    Surface(
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelectSpace(space) }
                            .testTag("space_item_${space.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = spaceAccent(sType).copy(alpha = 0.16f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = spaceIcon(sType),
                                        contentDescription = sType.label,
                                        tint = spaceAccent(sType)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = space.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        color = spaceAccent(sType).copy(alpha = 0.16f),
                                        shape = MaterialTheme.shapes.extraSmall
                                    ) {
                                        Text(
                                            text = sType.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = spaceAccent(sType),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = space.lastMessageText.ifBlank { space.description },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${space.memberUids.size} members • Code: ${space.joinCode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateSpaceDialog(
            initialType = initialCreateType,
            contacts = contacts,
            onDismiss = { showCreateDialog = false },
            onCreate = { type, title, desc, code, invitees ->
                showCreateDialog = false
                onCreateSpace(type, title, desc, code, invitees)
            }
        )
    }

    if (showJoinDialog) {
        JoinSpaceByCodeDialog(
            onDismiss = { showJoinDialog = false },
            onJoin = { code ->
                showJoinDialog = false
                onJoinByCode(code)
            }
        )
    }
}

@Composable
fun SpaceDetailPane(
    myProfile: UserProfile,
    space: CommunitySpace,
    messages: List<SpaceMessage>,
    codelineGames: List<CodelineGame>,
    contacts: List<SavedContact>,
    showBackButton: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onAddMembers: (List<SavedContact>) -> Unit,
    onSendSpaceMessage: (SpaceMessageKind, String, String, String, String) -> Unit,
    onPublishCodelineGame: (title: String, description: String, pythonCode: String, mode: PythonGameMode) -> Unit,
    onRecordScore: (CodelineGame, Long) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val spaceType = SpaceType.fromRaw(space.spaceType)
    val isOwner = space.ownerId == myProfile.userId
    val canPostMessage = spaceType != SpaceType.CHANNEL || isOwner

    var codelineSubTab by remember(space.id) {
        mutableIntStateOf(if (spaceType == SpaceType.CODELINE) 1 else 0)
    }
    var showAddPeopleDialog by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showCodePostDialog by remember { mutableStateOf(false) }

    // Python Studio state (for Codelines)
    var studioCode by remember(space.id) { mutableStateOf(PythonGameTemplates.all.first().code) }
    var studioMode by remember(space.id) { mutableStateOf(PythonGameTemplates.all.first().mode) }
    var showPublishDialog by remember { mutableStateOf(false) }

    // Active runner state: Pair(title, code) + optional CodelineGame if published
    var runnerTitle by remember { mutableStateOf("") }
    var runnerCode by remember { mutableStateOf("") }
    var runnerPublishedGame by remember { mutableStateOf<CodelineGame?>(null) }
    var showRunner by remember { mutableStateOf(false) }

    if (showBackButton) {
        BackHandler { onBack() }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Space Header
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to spaces")
                    }
                }
                Icon(
                    imageVector = spaceIcon(spaceType),
                    contentDescription = spaceType.label,
                    tint = spaceAccent(spaceType),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = space.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${spaceType.label} • ${space.memberUids.size} members • ${space.joinCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { showMembersDialog = true }
                        )
                    }
                }
                IconButton(onClick = {
                    clipboard.setText(AnnotatedString(space.joinCode))
                    onShowMessage("Copied ${spaceType.label} code: ${space.joinCode}")
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy join code")
                }
                if (isOwner) {
                    IconButton(
                        onClick = { showAddPeopleDialog = true },
                        modifier = Modifier.testTag("add_space_members_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = "Add people")
                    }
                }
            }
        }

        if (spaceType == SpaceType.CODELINE) {
            TabRow(selectedTabIndex = codelineSubTab) {
                Tab(
                    selected = codelineSubTab == 0,
                    onClick = { codelineSubTab = 0 },
                    text = { Text("Codeline Chat (${messages.size})") },
                    icon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = codelineSubTab == 1,
                    onClick = { codelineSubTab = 1 },
                    text = { Text("Python Games (${codelineGames.size})") },
                    icon = { Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("codeline_python_tab")
                )
            }
        }

        if (spaceType == SpaceType.CODELINE && codelineSubTab == 1) {
            // Codeline Python Studio & Games Arcade
            CodelineStudioAndGamesPane(
                space = space,
                games = codelineGames,
                studioCode = studioCode,
                studioMode = studioMode,
                isBusy = isBusy,
                onCodeChange = { studioCode = it },
                onSelectTemplate = { tpl ->
                    studioCode = tpl.code
                    studioMode = tpl.mode
                },
                onModeChange = { studioMode = it },
                onTestRun = {
                    if (studioCode.isBlank()) {
                        onShowMessage("Paste Python code first")
                    } else {
                        runnerTitle = "Codeline Sandbox"
                        runnerCode = studioCode
                        runnerPublishedGame = null
                        showRunner = true
                    }
                },
                onOpenPublish = {
                    if (studioCode.isBlank()) {
                        onShowMessage("Paste Python code before publishing")
                    } else {
                        showPublishDialog = true
                    }
                },
                onPlayGame = { game ->
                    runnerTitle = game.title
                    runnerCode = game.pythonCode
                    runnerPublishedGame = game
                    showRunner = true
                },
                onForkToEditor = { game ->
                    studioCode = game.pythonCode
                    studioMode = PythonGameMode.fromRaw(game.gameMode)
                    onShowMessage("Loaded '${game.title}' into Python editor")
                },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
            // Group / Channel / Codeline Chat Feed
            SpaceMessagesFeedPane(
                myUid = myProfile.userId,
                space = space,
                messages = messages,
                codelineGames = codelineGames,
                canPost = canPostMessage,
                onSendText = { text ->
                    onSendSpaceMessage(SpaceMessageKind.TEXT, text, "", "", "")
                },
                onOpenCodePost = { showCodePostDialog = true },
                onPlayLinkedGame = { msg ->
                    val matched = codelineGames.firstOrNull { it.id == msg.linkedGameId }
                    runnerTitle = matched?.title ?: msg.codeTitle.ifBlank { "Python Game" }
                    runnerCode = matched?.pythonCode ?: msg.pythonCode
                    runnerPublishedGame = matched
                    showRunner = true
                },
                onShowMessage = onShowMessage,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }

    if (showAddPeopleDialog) {
        val existingSet = space.memberUids.toSet()
        val addable = contacts.filter { it.contactUserId !in existingSet }
        AddMembersToSpaceDialog(
            spaceTitle = space.title,
            availableContacts = addable,
            onDismiss = { showAddPeopleDialog = false },
            onConfirm = { picked ->
                showAddPeopleDialog = false
                onAddMembers(picked)
            }
        )
    }

    if (showMembersDialog) {
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            title = { Text("${space.title} (${space.memberUids.size} members)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Join Code: ${space.joinCode} (share so people can join)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (space.description.isNotBlank()) {
                        Text(space.description, style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                    space.memberNames.forEachIndexed { idx, name ->
                        val uid = space.memberUids.getOrNull(idx)
                        val role = if (uid == space.ownerId) "Owner" else "Member"
                        Text("• $name ($role)", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMembersDialog = false }) { Text("Done") }
            }
        )
    }

    if (showCodePostDialog) {
        CodeSnippetDialog(
            onDismiss = { showCodePostDialog = false },
            onSend = { _, title, code ->
                showCodePostDialog = false
                onSendSpaceMessage(SpaceMessageKind.CODE, "Shared code snippet", title, code, "")
            }
        )
    }

    if (showPublishDialog) {
        PublishPythonGameDialog(
            initialMode = studioMode,
            onDismiss = { showPublishDialog = false },
            onPublish = { title, desc, mode ->
                showPublishDialog = false
                onPublishCodelineGame(title, desc, studioCode, mode)
            }
        )
    }

    if (showRunner) {
        val pubGame = runnerPublishedGame
        PythonGameRunnerDialog(
            title = runnerTitle,
            pythonCode = runnerCode,
            currentBestScore = pubGame?.topScore,
            onSaveScore = pubGame?.let { g -> { sc -> onRecordScore(g, sc) } },
            onDismiss = { showRunner = false }
        )
    }
}

@Composable
private fun SpaceMessagesFeedPane(
    myUid: String,
    space: CommunitySpace,
    messages: List<SpaceMessage>,
    codelineGames: List<CodelineGame>,
    canPost: Boolean,
    onSendText: (String) -> Unit,
    onOpenCodePost: () -> Unit,
    onPlayLinkedGame: (SpaceMessage) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    var input by remember { mutableStateOf("") }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Welcome to ${space.title}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = space.description.ifBlank {
                                    "Share the join code ${space.joinCode} or tap Add People to invite contacts."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == myUid
                val kind = SpaceMessageKind.fromRaw(msg.messageKind)
                val container = if (isMine) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = container),
                        modifier = Modifier.widthIn(max = 380.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = msg.senderName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            when (kind) {
                                SpaceMessageKind.TEXT, SpaceMessageKind.LINK -> {
                                    Text(msg.textContent, style = MaterialTheme.typography.bodyMedium)
                                }
                                SpaceMessageKind.CODE -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(msg.codeTitle.ifBlank { "Code Snippet" }, style = MaterialTheme.typography.labelLarge)
                                        IconButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(msg.pythonCode))
                                                onShowMessage("Code copied")
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Surface(color = Color(0xFF060B17), shape = MaterialTheme.shapes.small) {
                                        Text(
                                            text = msg.pythonCode.ifBlank { msg.textContent },
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            color = Color(0xFF67E8F9),
                                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                                        )
                                    }
                                }
                                SpaceMessageKind.PYTHON_GAME -> {
                                    val linked = codelineGames.firstOrNull { it.id == msg.linkedGameId }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.SportsEsports, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(msg.codeTitle.ifBlank { "Python Game" }, style = MaterialTheme.typography.titleSmall)
                                            Text(msg.textContent, style = MaterialTheme.typography.bodySmall)
                                            if (linked != null) {
                                                Text(
                                                    text = "Plays: ${linked.playCount} • Top: ${linked.topScore}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Button(
                                        onClick = { onPlayLinkedGame(msg) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Play Python Game")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 4.dp) {
            if (!canPost) {
                Text(
                    text = "Broadcast Channel • Only ${space.ownerName} can post updates",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(14.dp)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(onClick = onOpenCodePost) {
                        Icon(Icons.Default.Code, contentDescription = "Post code snippet")
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Message ${space.title}...") },
                        maxLines = 4,
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.Enter && !event.isShiftPressed) {
                                    val t = input.trim()
                                    if (t.isNotEmpty()) {
                                        onSendText(t)
                                        input = ""
                                    }
                                    true
                                } else false
                            }
                            .testTag("space_message_input")
                    )
                    IconButton(
                        onClick = {
                            val t = input.trim()
                            if (t.isNotEmpty()) {
                                onSendText(t)
                                input = ""
                            }
                        },
                        enabled = input.isNotBlank(),
                        modifier = Modifier.testTag("space_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }
}

@Composable
private fun CodelineStudioAndGamesPane(
    space: CommunitySpace,
    games: List<CodelineGame>,
    studioCode: String,
    studioMode: PythonGameMode,
    isBusy: Boolean,
    onCodeChange: (String) -> Unit,
    onSelectTemplate: (com.example.game.PythonGameTemplate) -> Unit,
    onModeChange: (PythonGameMode) -> Unit,
    onTestRun: () -> Unit,
    onOpenPublish: () -> Unit,
    onPlayGame: (CodelineGame) -> Unit,
    onForkToEditor: (CodelineGame) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Codeline Python Studio", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Paste Python code below, test live, and publish for everyone in ${space.title} to play.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Quick Templates
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PythonGameTemplates.all.forEach { tpl ->
                            FilterChip(
                                selected = studioCode == tpl.code,
                                onClick = { onSelectTemplate(tpl) },
                                label = { Text(tpl.title) }
                            )
                        }
                    }

                    // Game Mode Toggle
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PythonGameMode.entries.forEach { mode ->
                            FilterChip(
                                selected = studioMode == mode,
                                onClick = { onModeChange(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    // Python Code Paste / Editor
                    OutlinedTextField(
                        value = studioCode,
                        onValueChange = onCodeChange,
                        label = { Text("Paste Python Game Code") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        minLines = 7,
                        maxLines = 14,
                        modifier = Modifier.fillMaxWidth().testTag("codeline_python_editor")
                    )

                    Text(
                        text = "Tip: Use print()/input() for console games or game_init(w,h), clear(), draw_rect(), draw_circle(), set_score(), game_over(), and def update(btn): for 2D arcade games.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onTestRun,
                            modifier = Modifier.weight(1f).testTag("codeline_run_test_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test & Play")
                        }
                        Button(
                            onClick = onOpenPublish,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).testTag("codeline_publish_button")
                        ) {
                            Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Publish Game")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Published Games in ${space.title} (${games.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (games.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No games published yet. Tap 'Test & Play' or 'Publish Game' above so members can play!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(games, key = { it.id }) { game ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth().testTag("codeline_game_card_${game.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(game.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "By ${game.creatorName} • ${PythonGameMode.fromRaw(game.gameMode).label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = if (game.topScorerName.isNotBlank()) "${game.topScore} (${game.topScorerName})" else "${game.topScore}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }

                        if (game.description.isNotBlank()) {
                            Text(game.description, style = MaterialTheme.typography.bodySmall)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Plays: ${game.playCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onForkToEditor(game) }) {
                                Text("Edit Code")
                            }
                            Button(
                                onClick = { onPlayGame(game) },
                                modifier = Modifier.testTag("play_codeline_game_${game.id}")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Play")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateSpaceDialog(
    initialType: SpaceType,
    contacts: List<SavedContact>,
    onDismiss: () -> Unit,
    onCreate: (SpaceType, String, String, String, List<SavedContact>) -> Unit
) {
    var selectedType by remember { mutableStateOf(initialType) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf(generateDefaultSpaceCode(initialType)) }
    val selectedUids = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Group / Channel / Codeline") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpaceType.entries.forEach { st ->
                        FilterChip(
                            selected = selectedType == st,
                            onClick = {
                                selectedType = st
                                joinCode = generateDefaultSpaceCode(st)
                            },
                            label = { Text(st.label) },
                            leadingIcon = { Icon(spaceIcon(st), contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
                Text(
                    text = when (selectedType) {
                        SpaceType.GROUP -> "Multi-member group chat with contacts & family."
                        SpaceType.CHANNEL -> "Broadcast feed where you post announcements & code."
                        SpaceType.CODELINE -> "Programmable group where members paste Python code, build games, and play together."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("${selectedType.label} Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_space_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = normalizePhoneCode(it) },
                    label = { Text("Shareable Join Code (4–24 chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (contacts.isNotEmpty()) {
                    Text("Add People (${selectedUids.size} selected)", style = MaterialTheme.typography.labelLarge)
                    contacts.take(25).forEach { contact ->
                        val checked = contact.contactUserId in selectedUids
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedUids.remove(contact.contactUserId)
                                    else selectedUids.add(contact.contactUserId)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedUids.add(contact.contactUserId)
                                    else selectedUids.remove(contact.contactUserId)
                                }
                            )
                            Text("${contact.displayName} (${contact.phoneCode})", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val picked = contacts.filter { it.contactUserId in selectedUids }
                    onCreate(selectedType, title, description, joinCode, picked)
                },
                enabled = title.trim().length >= 2 && joinCode.length >= 4,
                modifier = Modifier.testTag("confirm_create_space_button")
            ) {
                Text("Create ${selectedType.label}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun JoinSpaceByCodeDialog(
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join by Code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter a Group, Channel, or Codeline join code (e.g., CL-9001) to join immediately.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = normalizePhoneCode(it) },
                    label = { Text("Join Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("join_space_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = code.length >= 4,
                modifier = Modifier.testTag("confirm_join_space_button")
            ) {
                Text("Join")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddMembersToSpaceDialog(
    spaceTitle: String,
    availableContacts: List<SavedContact>,
    onDismiss: () -> Unit,
    onConfirm: (List<SavedContact>) -> Unit
) {
    val pickedIds = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add People to $spaceTitle") },
        text = {
            if (availableContacts.isEmpty()) {
                Text(
                    text = "All of your saved contacts are already in this space, or you can share the join code for others to join.",
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableContacts.forEach { contact ->
                        val checked = contact.contactUserId in pickedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) pickedIds.remove(contact.contactUserId)
                                    else pickedIds.add(contact.contactUserId)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) pickedIds.add(contact.contactUserId)
                                    else pickedIds.remove(contact.contactUserId)
                                }
                            )
                            Text("${contact.displayName} (${contact.phoneCode})", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(availableContacts.filter { it.contactUserId in pickedIds }) },
                enabled = pickedIds.isNotEmpty()
            ) {
                Text("Add Selected")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun PublishPythonGameDialog(
    initialMode: PythonGameMode,
    onDismiss: () -> Unit,
    onPublish: (title: String, description: String, mode: PythonGameMode) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(initialMode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publish Python Game to Codeline") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Game Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("publish_game_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("How to play (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PythonGameMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPublish(title, description, mode) },
                enabled = title.trim().length >= 2,
                modifier = Modifier.testTag("confirm_publish_game_button")
            ) {
                Text("Publish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun spaceIcon(type: SpaceType): ImageVector = when (type) {
    SpaceType.GROUP -> Icons.Default.Groups
    SpaceType.CHANNEL -> Icons.Default.Campaign
    SpaceType.CODELINE -> Icons.Default.Terminal
}

@Composable
private fun spaceAccent(type: SpaceType): Color = when (type) {
    SpaceType.GROUP -> MaterialTheme.colorScheme.primary
    SpaceType.CHANNEL -> MaterialTheme.colorScheme.secondary
    SpaceType.CODELINE -> MaterialTheme.colorScheme.tertiary
}
