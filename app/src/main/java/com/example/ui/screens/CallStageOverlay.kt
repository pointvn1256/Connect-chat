package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.media.ScreenShareService
import com.example.model.CallSession
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.ui.components.ProfileAvatar
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun CallStageOverlay(
    call: CallSession,
    currentUserId: String,
    myName: String,
    onToggleMute: (Boolean) -> Unit,
    onToggleVideo: (Boolean) -> Unit,
    onToggleScreenShare: (Boolean) -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isCaller = call.callerId == currentUserId
    val partnerName = if (isCaller) call.calleeName else call.callerName
    val isMuted = if (isCaller) call.callerMuted else call.calleeMuted
    val isVideoOn = if (isCaller) call.callerVideoOn else call.calleeVideoOn
    val isSharingScreen = call.screenSharingBy == currentUserId
    val callStatus = CallStatus.fromRaw(call.status)

    var speakerOn by remember { mutableStateOf(call.callType != CallType.AUDIO.name) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasCameraPerm = perms[Manifest.permission.CAMERA] ?: hasCameraPerm
        hasAudioPerm = perms[Manifest.permission.RECORD_AUDIO] ?: hasAudioPerm
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenShareService.start(context)
            onToggleScreenShare(true)
        }
    }

    LaunchedEffect(Unit) {
        val needed = buildList {
            if (!hasAudioPerm) add(Manifest.permission.RECORD_AUDIO)
            if (isVideoOn && !hasCameraPerm) add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) {
            permLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(callStatus) {
        if (callStatus == CallStatus.ACTIVE) {
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    DisposableEffect(speakerOn) {
        val audioMgr = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioMgr?.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION")
        audioMgr?.isSpeakerphoneOn = speakerOn
        onDispose {
            audioMgr?.mode = AudioManager.MODE_NORMAL
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isSharingScreen) {
                ScreenShareService.stop(context)
            }
        }
    }

    BackHandler {
        if (isSharingScreen) ScreenShareService.stop(context)
        onEndCall()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF060B17), Color(0xFF0E1B34), Color(0xFF060B17))
                )
            )
            .safeDrawingPadding()
    ) {
        // Real Live CameraX preview when Video is enabled and Camera permission granted
        if (isVideoOn && hasCameraPerm && !isSharingScreen) {
            CameraPreviewStage(
                useFrontCamera = useFrontCamera,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top Call Info Header
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = partnerName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )
                    val timeLabel = String.format("%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                    Text(
                        text = when {
                            isSharingScreen -> "Screen Sharing Live • $timeLabel"
                            callStatus == CallStatus.RINGING -> "Ringing..."
                            else -> "${call.callType.replace('_', ' ')} • $timeLabel"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF22D3EE)
                    )
                }
            }
        }

        // Center Stage when Voice Only or Screen Sharing
        if (!isVideoOn || !hasCameraPerm || isSharingScreen) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isSharingScreen) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.ScreenShare,
                                contentDescription = "Screen sharing active",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Text(
                                text = "Screen Share Active",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "MediaProjection stream is live with $partnerName",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    ProfileAvatar(
                        profileLogo = "emblem:pulse:cyan",
                        displayName = partnerName,
                        size = 112.dp
                    )
                    Text(
                        text = if (call.liveCaption.isNotBlank()) call.liveCaption else "Voice connection ready",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // Bottom Controls Bar
        Surface(
            color = Color.Black.copy(alpha = 0.72f),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledIconButton(
                    onClick = { onToggleMute(!isMuted) },
                    modifier = Modifier.size(52.dp).testTag("call_mute_button"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isMuted) Color(0xFFEF4444) else Color(0xFF1E293B),
                        contentColor = Color.White
                    )
                ) {
                    Icon(if (isMuted) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = "Toggle Mic")
                }

                FilledIconButton(
                    onClick = {
                        if (!hasCameraPerm) {
                            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        }
                        onToggleVideo(!isVideoOn)
                    },
                    modifier = Modifier.size(52.dp).testTag("call_video_button"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isVideoOn) Color(0xFF0891B2) else Color(0xFF1E293B),
                        contentColor = Color.White
                    )
                ) {
                    Icon(if (isVideoOn) Icons.Default.Videocam else Icons.Default.VideocamOff, contentDescription = "Toggle Video")
                }

                if (isVideoOn && hasCameraPerm) {
                    FilledIconButton(
                        onClick = { useFrontCamera = !useFrontCamera },
                        modifier = Modifier.size(52.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color(0xFF1E293B),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = "Flip Camera")
                    }
                }

                FilledIconButton(
                    onClick = {
                        if (isSharingScreen) {
                            ScreenShareService.stop(context)
                            onToggleScreenShare(false)
                        } else {
                            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
                        }
                    },
                    modifier = Modifier.size(52.dp).testTag("call_screen_share_button"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isSharingScreen) Color(0xFF10B981) else Color(0xFF1E293B),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        if (isSharingScreen) Icons.Default.StopScreenShare else Icons.Default.ScreenShare,
                        contentDescription = "Screen Share"
                    )
                }

                FilledIconButton(
                    onClick = { speakerOn = !speakerOn },
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (speakerOn) Color(0xFF3B82F6) else Color(0xFF1E293B),
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = "Speaker")
                }

                FilledIconButton(
                    onClick = {
                        if (isSharingScreen) ScreenShareService.stop(context)
                        onEndCall()
                    },
                    modifier = Modifier.size(56.dp).testTag("call_end_button"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Color(0xFFEF4444),
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = "End Call")
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewStage(
    useFrontCamera: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }

    LaunchedEffect(useFrontCamera, lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(context))
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}
