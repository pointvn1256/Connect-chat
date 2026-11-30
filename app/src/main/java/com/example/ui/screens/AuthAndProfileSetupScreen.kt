package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GoogleSignInButton
import com.example.media.MediaUtils
import com.example.model.UserProfile
import com.example.model.generateDefaultPhoneCode
import com.example.model.normalizePhoneCode
import com.example.ui.components.PROFILE_LOGO_PRESETS
import com.example.ui.components.ProfileAvatar
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLow
                    )
                )
            )
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.pulsecode_hero_banner_1795893502429),
                contentDescription = "Connect Chat multi-device communication and multiplayer games banner",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(MaterialTheme.shapes.large)
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Connect Chat",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Connect across phone & computer with your custom Phone Code",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Sign in with Google Gmail, pick your custom name, profile logo, and phone code (save up to 150 contacts). Chat with voice notes, HD calls, screen sharing, code/3D/files, payments, and multiplayer Chess & Ludo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Icons.Default.Devices to "Phone & PC",
                    Icons.Default.Mic to "Voice Notes",
                    Icons.Default.PhoneInTalk to "Voice & Video",
                    Icons.Default.ScreenShare to "Screen Share",
                    Icons.Default.Code to "Code & Files",
                    Icons.Default.ViewInAr to "3D Models",
                    Icons.Default.Casino to "Chess & Ludo"
                ).forEach { (icon, label) ->
                    AssistChip(
                        onClick = {},
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            GoogleSignInButton(
                onAuthSuccess = {
                    errorMessage = null
                    onAuthSuccess()
                },
                onAuthError = { msg -> errorMessage = msg }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSetupScreen(
    uid: String,
    email: String,
    initialDisplayName: String,
    existingProfile: UserProfile?,
    isSaving: Boolean,
    onSave: (name: String, logo: String, phoneCode: String, status: String) -> Unit,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember(existingProfile, initialDisplayName) {
        mutableStateOf(existingProfile?.displayName?.ifBlank { initialDisplayName } ?: initialDisplayName.ifBlank { "Player" })
    }
    var selectedLogo by remember(existingProfile) {
        mutableStateOf(existingProfile?.profileLogo ?: PROFILE_LOGO_PRESETS.first().key)
    }
    var phoneCode by remember(existingProfile, uid) {
        mutableStateOf(existingProfile?.phoneCode?.ifBlank { generateDefaultPhoneCode(uid) } ?: generateDefaultPhoneCode(uid))
    }
    var statusText by remember(existingProfile) {
        mutableStateOf(existingProfile?.statusText ?: "Available on Phone & PC")
    }
    var localError by remember { mutableStateOf<String?>(null) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val compressed = MediaUtils.compressImageToBase64(
                    context = context,
                    uri = uri,
                    maxDim = 160,
                    maxBase64Chars = 48_000,
                    dataUrlPrefix = true
                )
                if (compressed != null) {
                    selectedLogo = compressed
                    localError = null
                } else {
                    localError = "Could not load selected image"
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 580.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ProfileAvatar(
                    profileLogo = selectedLogo,
                    displayName = displayName,
                    size = 72.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (existingProfile == null) "Set Up Your Identity" else "Edit Identity",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = email.ifBlank { "Signed in with Google" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(40) },
                label = { Text("Custom Display Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_name_input")
            )

            OutlinedTextField(
                value = phoneCode,
                onValueChange = { phoneCode = normalizePhoneCode(it).take(24) },
                label = { Text("Your Unique Phone Code (e.g. PC-884210)") },
                supportingText = { Text("4–24 uppercase letters, numbers, + or -. Friends add you using this code.") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_phone_code_input")
            )

            OutlinedTextField(
                value = statusText,
                onValueChange = { statusText = it.take(80) },
                label = { Text("Status Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Choose Profile Logo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PROFILE_LOGO_PRESETS.forEach { preset ->
                    val isSelected = selectedLogo == preset.key
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable { selectedLogo = preset.key }
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                shape = MaterialTheme.shapes.small
                            )
                            .padding(8.dp)
                    ) {
                        ProfileAvatar(
                            profileLogo = preset.key,
                            displayName = preset.label,
                            size = 44.dp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(preset.label, style = MaterialTheme.typography.labelSmall)
                    }
                }

                OutlinedButton(
                    onClick = {
                        logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .height(64.dp)
                        .testTag("pick_custom_logo_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Custom Photo")
                }
            }

            if (localError != null) {
                Text(
                    text = localError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val cleanCode = normalizePhoneCode(phoneCode)
                    if (displayName.trim().length < 2) {
                        localError = "Name must be at least 2 characters"
                        return@Button
                    }
                    if (cleanCode.length < 4) {
                        localError = "Phone code must be at least 4 characters"
                        return@Button
                    }
                    localError = null
                    onSave(displayName.trim(), selectedLogo, cleanCode, statusText.trim())
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_profile_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (existingProfile == null) "Enter Connect Chat" else "Save Profile Changes")
                }
            }

            if (onSignOut != null) {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Text("Sign Out")
                }
            }
        }
    }
}
