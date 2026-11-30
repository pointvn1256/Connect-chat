package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.media.MediaUtils
import com.example.media.Vec3
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Obj3DViewer(
    modelName: String,
    objSource: String,
    height: Dp = 190.dp,
    autoSpin: Boolean = true,
    showZoomSlider: Boolean = false,
    modifier: Modifier = Modifier
) {
    val mesh = remember(modelName, objSource) {
        MediaUtils.parseObjMesh(modelName, objSource)
    }

    var yaw by remember { mutableFloatStateOf(0.5f) }
    var pitch by remember { mutableFloatStateOf(0.35f) }
    var zoom by remember { mutableFloatStateOf(1.0f) }

    LaunchedEffect(autoSpin) {
        if (autoSpin) {
            while (true) {
                delay(32L)
                yaw += 0.018f
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val bgColor = MaterialTheme.colorScheme.background

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(MaterialTheme.shapes.medium)
                .background(bgColor)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        yaw += dragAmount.x * 0.01f
                        pitch = (pitch + dragAmount.y * 0.01f).coerceIn(-1.4f, 1.4f)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val scale = (minOf(size.width, size.height) * 0.34f) * zoom

                val cosY = cos(yaw)
                val sinY = sin(yaw)
                val cosX = cos(pitch)
                val sinX = sin(pitch)

                val transformed = mesh.vertices.map { v ->
                    val x1 = v.x * cosY - v.z * sinY
                    val z1 = v.x * sinY + v.z * cosY
                    val y2 = v.y * cosX - z1 * sinX
                    val z2 = v.y * sinX + z1 * cosX
                    Vec3(x1, y2, z2)
                }

                val projected = transformed.map { v ->
                    val perspective = 2.8f / (2.8f - v.z.coerceIn(-1.8f, 1.8f))
                    Offset(cx + v.x * scale * perspective, cy - v.y * scale * perspective)
                }

                // Draw depth-sorted shaded faces
                val sortedFaces = mesh.faces.map { face ->
                    val avgZ = face.map { transformed[it].z }.average().toFloat()
                    face to avgZ
                }.sortedBy { it.second }

                for ((face, avgZ) in sortedFaces) {
                    if (face.size >= 3) {
                        val path = Path().apply {
                            val first = projected[face.first()]
                            moveTo(first.x, first.y)
                            for (i in 1 until face.size) {
                                val pt = projected[face[i]]
                                lineTo(pt.x, pt.y)
                            }
                            close()
                        }
                        val shade = ((avgZ + 1f) / 2f).coerceIn(0.15f, 0.9f)
                        drawPath(
                            path = path,
                            color = primaryColor.copy(alpha = 0.14f + shade * 0.22f),
                            style = Fill
                        )
                    }
                }

                // Draw wireframe edges
                for ((a, b) in mesh.edges) {
                    if (a in projected.indices && b in projected.indices) {
                        drawLine(
                            color = primaryColor.copy(alpha = 0.85f),
                            start = projected[a],
                            end = projected[b],
                            strokeWidth = 2.2f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Highlight vertices
                for (pt in projected) {
                    drawCircle(
                        color = secondaryColor,
                        radius = 3.2f,
                        center = pt
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.45f), MaterialTheme.shapes.small)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${mesh.vertices.size}v • ${mesh.faces.size}f • Drag to rotate",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }

        if (showZoomSlider) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Zoom", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 0.6f..1.8f,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
