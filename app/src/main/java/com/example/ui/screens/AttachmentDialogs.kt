package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.example.media.MediaUtils
import com.example.model.ChatMessage
import com.example.model.PaymentStatus
import java.io.File
import java.io.FileOutputStream

enum class ShareMenuOption(val label: String, val icon: ImageVector) {
    CODE("Code", Icons.Default.Code),
    PHOTO("Photo", Icons.Default.Photo),
    VIDEO("Video", Icons.Default.VideoFile),
    LINK("Link", Icons.Default.Link),
    MODEL_3D("3D Model", Icons.Default.ViewInAr),
    FOLDER("Folder", Icons.Default.Folder),
    FILE("File", Icons.Default.AttachFile),
    PAYMENT("Payment", Icons.Default.AttachMoney),
    CHESS("Chess", Icons.Default.SportsEsports),
    LUDO("Ludo", Icons.Default.Casino)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareAttachmentSheet(
    onDismiss: () -> Unit,
    onSelect: (ShareMenuOption) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Share in Chat", style = MaterialTheme.typography.titleLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ShareMenuOption.entries.forEach { option ->
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onSelect(option)
                        },
                        modifier = Modifier.testTag("share_option_${option.name.lowercase()}")
                    ) {
                        Icon(option.icon, contentDescription = null)
                        Text("  ${option.label}")
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Close")
            }
        }
    }
}

@Composable
fun CodeSnippetDialog(
    onDismiss: () -> Unit,
    onSend: (language: String, title: String, code: String) -> Unit
) {
    val languages = listOf("Kotlin", "Python", "TypeScript", "Java", "C++", "JSON")
    var selectedLang by remember { mutableStateOf("Kotlin") }
    var fileName by remember { mutableStateOf("Main.kt") }
    var codeText by remember { mutableStateOf("fun greet(name: String) {\n    println(\"Hello, \$name!\")\n}") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Code Snippet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    languages.take(3).forEach { lang ->
                        FilterChip(
                            selected = selectedLang == lang,
                            onClick = { selectedLang = lang },
                            label = { Text(lang, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    languages.drop(3).forEach { lang ->
                        FilterChip(
                            selected = selectedLang == lang,
                            onClick = { selectedLang = lang },
                            label = { Text(lang, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it.take(80) },
                    label = { Text("Filename / Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = codeText,
                    onValueChange = { codeText = it.take(7000) },
                    label = { Text("Code") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 220.dp),
                    textStyle = MaterialTheme.typography.labelSmall
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(selectedLang, fileName.ifBlank { "$selectedLang Snippet" }, codeText) },
                enabled = codeText.isNotBlank()
            ) {
                Text("Send Code")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ShareLinkDialog(
    onDismiss: () -> Unit,
    onSend: (title: String, url: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.take(400) },
                    label = { Text("URL (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    label = { Text("Link Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
                    onSend(title.ifBlank { normalized }, normalized)
                },
                enabled = url.length > 8
            ) {
                Text("Send Link")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun Share3DModelDialog(
    onDismiss: () -> Unit,
    onPickObjFile: () -> Unit,
    onSendPreset: (modelName: String, objSource: String) -> Unit
) {
    val presets = listOf("Cyber Cube", "Crystal Octahedron", "Toroidal Ring")
    var selected by remember { mutableStateOf(presets.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Interactive 3D Model") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick a local .OBJ mesh file from your device or send an interactive 3D geometry preset.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPickObjFile()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pick .OBJ File from Device / PC")
                }
                Text("Or choose a 3D mesh preset:", style = MaterialTheme.typography.labelMedium)
                presets.forEach { preset ->
                    FilterChip(
                        selected = selected == preset,
                        onClick = { selected = preset },
                        label = { Text(preset) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val (name, obj) = MediaUtils.presetModelObj(selected)
                    onSendPreset(name, obj)
                }
            ) {
                Text("Send 3D Model")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SharePaymentDialog(
    partnerName: String,
    onDismiss: () -> Unit,
    onSend: (amountCents: Long, currency: String, note: String, method: String, upiUri: String, status: PaymentStatus) -> Unit
) {
    var amountText by remember { mutableStateOf("25.00") }
    var currency by remember { mutableStateOf("USD") }
    var note by remember { mutableStateOf("Dinner split with $partnerName") }
    var upiId by remember { mutableStateOf("") }
    var isRequest by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Payment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isRequest,
                        onClick = { isRequest = false },
                        label = { Text("Send Payment") }
                    )
                    FilterChip(
                        selected = isRequest,
                        onClick = { isRequest = true },
                        label = { Text("Request Money") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("USD", "INR", "EUR").forEach { cur ->
                        FilterChip(
                            selected = currency == cur,
                            onClick = { currency = cur },
                            label = { Text(cur) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(10) },
                    label = { Text("Amount ($currency)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(120) },
                    label = { Text("Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it.take(80) },
                    label = { Text("UPI ID / Pay Handle (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val amountVal = amountText.toDoubleOrNull() ?: 0.0
            val cents = (amountVal * 100).toLong().coerceIn(0L, 100_000_000L)
            Button(
                onClick = {
                    val deepLink = if (upiId.isNotBlank()) {
                        "upi://pay?pa=${upiId.trim()}&pn=$partnerName&am=${String.format("%.2f", amountVal)}&cu=$currency"
                    } else ""
                    onSend(
                        cents,
                        currency,
                        note.ifBlank { "Payment" },
                        if (upiId.isNotBlank()) "UPI ($upiId)" else "Pulse Pay Record",
                        deepLink,
                        if (isRequest) PaymentStatus.REQUESTED else PaymentStatus.SENT
                    )
                },
                enabled = cents > 0L
            ) {
                Text(if (isRequest) "Send Request" else "Send Payment")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun InAppFileViewerDialog(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val fileName = message.attachmentTitle.ifBlank { "attachment.txt" }
    val mimeType = message.attachmentSub.substringBefore(" •").ifBlank { MediaUtils.guessMimeFromName(fileName) }
    val fileBytes = remember(message.attachmentPayload) {
        MediaUtils.decodeFileBytes(message.attachmentPayload)
    }
    val imageBmp = remember(message.attachmentPayload, mimeType) {
        if (mimeType.startsWith("image/") || fileName.endsWith(".png", true) || fileName.endsWith(".jpg", true) || fileName.endsWith(".jpeg", true)) {
            MediaUtils.decodeBase64Bitmap(message.attachmentPayload.removePrefix("B64:"))
        } else null
    }
    val isBinaryB64 = message.attachmentPayload.startsWith("B64:")

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(mimeType)
    ) { destUri: Uri? ->
        if (destUri != null && fileBytes != null) {
            try {
                context.contentResolver.openOutputStream(destUri)?.use { it.write(fileBytes) }
                onShowMessage("Saved $fileName to device")
            } catch (_: Exception) {
                onShowMessage("Could not write file to selected location")
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(fileName) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = message.attachmentSub.ifBlank { mimeType },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                when {
                    imageBmp != null -> {
                        Image(
                            bitmap = imageBmp.asImageBitmap(),
                            contentDescription = fileName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                    }
                    !isBinaryB64 && message.attachmentPayload.isNotBlank() -> {
                        Surface(
                            color = Color(0xFF060B17),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = message.attachmentPayload,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFF67E8F9),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    fileBytes != null -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "File payload ready (${MediaUtils.formatBytes(fileBytes.size.toLong())}). Save to device or open with an external app if supported.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = "This file is larger than the inline chat limit (${message.attachmentSub}). Ask the sender to share smaller files or text/code directly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (fileBytes != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isBinaryB64 && message.attachmentPayload.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(message.attachmentPayload))
                                    onShowMessage("File text copied")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copy")
                            }
                        }
                        Button(
                            onClick = {
                                try {
                                    saveLauncher.launch(fileName)
                                } catch (_: ActivityNotFoundException) {
                                    try {
                                        val saved = File(context.filesDir, fileName)
                                        FileOutputStream(saved).use { it.write(fileBytes) }
                                        onShowMessage("Saved inside Connect Chat files: ${saved.name}")
                                    } catch (_: Exception) {
                                        onShowMessage("Unable to save file")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save")
                        }
                    }

                    // Check if any installed app can open this MIME type before attempting ACTION_VIEW
                    val canOpenExternal = remember(fileName, mimeType) {
                        val probe = Intent(Intent.ACTION_VIEW).setType(mimeType)
                        probe.resolveActivity(context.packageManager) != null
                    }
                    if (canOpenExternal) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    val cached = File(context.cacheDir, fileName.replace("/", "_"))
                                    FileOutputStream(cached).use { it.write(fileBytes) }
                                    val contentUri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        cached
                                    )
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(contentUri, mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    if (intent.resolveActivity(context.packageManager) != null) {
                                        context.startActivity(intent)
                                    } else {
                                        onShowMessage("Viewed inside Connect Chat (no external app for $mimeType)")
                                    }
                                } catch (_: Exception) {
                                    onShowMessage("Viewed inside Connect Chat")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Externally")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun InAppFolderViewerDialog(
    message: ChatMessage,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(message.attachmentTitle.ifBlank { "Shared Folder" }) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = message.attachmentSub,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                HorizontalDivider()
                Text(
                    text = message.attachmentPayload.ifBlank { "(Empty folder)" },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun InAppVideoViewerDialog(
    message: ChatMessage,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val uriString = message.textContent
    val canPlayLocal = remember(uriString) { MediaUtils.canReadContentUri(context, uriString) }
    val thumb = remember(message.attachmentPayload) { MediaUtils.decodeBase64Bitmap(message.attachmentPayload) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(message.attachmentTitle.ifBlank { "Shared Video" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = message.attachmentSub,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (canPlayLocal) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.parse(uriString))
                                setOnPreparedListener { start() }
                                setOnErrorListener { _, _, _ ->
                                    onShowMessage("Unable to decode this video stream")
                                    true
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(MaterialTheme.shapes.small)
                    )
                } else {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = "Video preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                    }
                    Text(
                        text = "Video clip preview (${message.attachmentSub}). Full local playback is available on the sender's device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun InAppCreateFileDialog(
    onDismiss: () -> Unit,
    onPickFromDevice: (() -> Unit)?,
    onSendFile: (name: String, mime: String, content: String) -> Unit
) {
    var fileName by remember { mutableStateOf("notes.txt") }
    var content by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share File") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onPickFromDevice != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onPickFromDevice()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pick File from Device / PC")
                    }
                    HorizontalDivider()
                }
                Text("Or create & send a file directly:", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it.take(80) },
                    label = { Text("File Name (e.g., data.json, notes.txt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it.take(15000) },
                    label = { Text("File Content") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = fileName.trim().ifBlank { "shared.txt" }
                    onSendFile(cleanName, MediaUtils.guessMimeFromName(cleanName), content)
                },
                enabled = content.isNotBlank()
            ) {
                Text("Send File")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun InAppCreateFolderDialog(
    onDismiss: () -> Unit,
    onPickFromDevice: (() -> Unit)?,
    onSendFolder: (folderName: String, itemsText: String) -> Unit
) {
    var folderName by remember { mutableStateOf("Project_Assets") }
    var itemsText by remember { mutableStateOf("📄 README.md • 2.4 KB\n📄 main.py • 4.1 KB\n📁 textures • [DIR]") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onPickFromDevice != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onPickFromDevice()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pick Folder from Device / PC")
                    }
                    HorizontalDivider()
                }
                Text("Or share a folder structure directly:", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it.take(80) },
                    label = { Text("Folder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = itemsText,
                    onValueChange = { itemsText = it.take(4000) },
                    label = { Text("Folder Entries (one per line)") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSendFolder(folderName.trim().ifBlank { "Shared_Folder" }, itemsText) },
                enabled = folderName.isNotBlank()
            ) {
                Text("Send Folder")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

