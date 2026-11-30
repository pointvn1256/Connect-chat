package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.media.MediaUtils

data class LogoPreset(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val gradient: List<Color>
)

val PROFILE_LOGO_PRESETS = listOf(
    LogoPreset("emblem:pulse:cyan", "Pulse Bolt", Icons.Default.Bolt, listOf(Color(0xFF06B6D4), Color(0xFF3B82F6))),
    LogoPreset("emblem:knight:coral", "Signal Shield", Icons.Default.Shield, listOf(Color(0xFFFB7185), Color(0xFFF59E0B))),
    LogoPreset("emblem:code:emerald", "Code Core", Icons.Default.Code, listOf(Color(0xFF10B981), Color(0xFF06B6D4))),
    LogoPreset("emblem:rocket:violet", "Orbit Rocket", Icons.Default.RocketLaunch, listOf(Color(0xFF8B5CF6), Color(0xFFEC4899))),
    LogoPreset("emblem:star:gold", "Solar Star", Icons.Default.Star, listOf(Color(0xFFF59E0B), Color(0xFFEF4444))),
    LogoPreset("emblem:dice:indigo", "Ludo Dice", Icons.Default.Casino, listOf(Color(0xFF6366F1), Color(0xFF22D3EE))),
    LogoPreset("emblem:heart:rose", "Family Heart", Icons.Default.Favorite, listOf(Color(0xFFF43F5E), Color(0xFFA855F7))),
    LogoPreset("emblem:compass:teal", "Navigator", Icons.Default.Explore, listOf(Color(0xFF14B8A6), Color(0xFF0EA5E9)))
)

@Composable
fun ProfileAvatar(
    profileLogo: String,
    displayName: String,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val decodedBitmap = remember(profileLogo) {
        if (profileLogo.startsWith("data:image")) {
            MediaUtils.decodeBase64Bitmap(profileLogo)
        } else null
    }

    val preset = remember(profileLogo) {
        PROFILE_LOGO_PRESETS.firstOrNull { it.key == profileLogo } ?: PROFILE_LOGO_PRESETS.first()
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (decodedBitmap != null) {
            Image(
                bitmap = decodedBitmap.asImageBitmap(),
                contentDescription = "$displayName profile logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Brush.linearGradient(preset.gradient)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = preset.icon,
                    contentDescription = "$displayName logo",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.54f)
                )
            }
        }
    }
}
