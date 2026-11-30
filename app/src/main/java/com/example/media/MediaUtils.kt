package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class PickedFileMeta(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val previewText: String
)

data class PickedFolderMeta(
    val folderName: String,
    val itemCount: Int,
    val totalBytes: Long,
    val manifestText: String
)

data class PickedVideoMeta(
    val title: String,
    val durationLabel: String,
    val sizeLabel: String,
    val thumbnailBase64: String,
    val localUri: String
)

data class Vec3(val x: Float, val y: Float, val z: Float)

data class Mesh3D(
    val name: String,
    val vertices: List<Vec3>,
    val edges: List<Pair<Int, Int>>,
    val faces: List<List<Int>>
)

object MediaUtils {

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.1f MB", mb)
    }

    suspend fun compressImageToBase64(
        context: Context,
        uri: Uri,
        maxDim: Int = 512,
        maxBase64Chars: Int = 220_000,
        dataUrlPrefix: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
            var sample = 1
            while (opts.outWidth / sample > maxDim * 2 || opts.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return@withContext null

            val scale = min(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height).coerceAtMost(1f)
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (targetW != decoded.width || targetH != decoded.height) {
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else decoded

            var quality = 82
            var encoded = ""
            while (quality >= 25) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= maxBase64Chars) break
                quality -= 15
            }
            if (encoded.length > maxBase64Chars) {
                encoded = encoded.take(maxBase64Chars)
            }
            if (dataUrlPrefix) "data:image/jpeg;base64,$encoded" else encoded
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Bitmap(raw: String): Bitmap? {
        return try {
            val clean = raw.substringAfter("base64,", raw)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun extractVideoMeta(context: Context, uri: Uri): PickedVideoMeta = withContext(Dispatchers.IO) {
        val (name, size) = queryDisplayNameAndSize(context, uri)
        val retriever = MediaMetadataRetriever()
        var durationLabel = "0:00"
        var thumbBase64 = ""
        try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val secs = (durMs / 1000).coerceAtLeast(0)
            durationLabel = String.format("%d:%02d", secs / 60, secs % 60)
            val frame = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (frame != null) {
                val scale = min(320f / frame.width, 320f / frame.height).coerceAtMost(1f)
                val scaled = Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * scale).toInt().coerceAtLeast(1),
                    (frame.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                thumbBase64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }
        } catch (_: Exception) {
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
        PickedVideoMeta(
            title = name,
            durationLabel = durationLabel,
            sizeLabel = formatBytes(size),
            thumbnailBase64 = thumbBase64,
            localUri = uri.toString()
        )
    }

    suspend fun readFileMeta(context: Context, uri: Uri): PickedFileMeta = withContext(Dispatchers.IO) {
        val (name, size) = queryDisplayNameAndSize(context, uri)
        val mime = context.contentResolver.getType(uri) ?: guessMimeFromName(name)
        val isTextLike = mime.startsWith("text/") ||
            mime.contains("json") || mime.contains("xml") || mime.contains("javascript") ||
            name.endsWith(".kt", true) || name.endsWith(".py", true) ||
            name.endsWith(".js", true) || name.endsWith(".ts", true) ||
            name.endsWith(".json", true) || name.endsWith(".md", true) ||
            name.endsWith(".obj", true) || name.endsWith(".txt", true) ||
            name.endsWith(".csv", true) || name.endsWith(".html", true) ||
            name.endsWith(".xml", true) || name.endsWith(".yaml", true) ||
            name.endsWith(".yml", true) || name.endsWith(".java", true)

        val preview = try {
            if (isTextLike) {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val buf = CharArray(24_000)
                    val read = reader.read(buf)
                    if (read > 0) String(buf, 0, read) else ""
                } ?: ""
            } else {
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = stream.read(chunk)
                        if (n <= 0) break
                        total += n
                        if (total > 220_000) {
                            return@use null
                        }
                        buffer.write(chunk, 0, n)
                    }
                    buffer.toByteArray()
                }
                if (raw != null && raw.isNotEmpty()) {
                    "B64:" + Base64.encodeToString(raw, Base64.NO_WRAP)
                } else {
                    ""
                }
            }
        } catch (_: Exception) {
            ""
        }
        PickedFileMeta(name = name, mimeType = mime, sizeBytes = size, previewText = preview)
    }

    fun guessMimeFromName(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".txt") || lower.endsWith(".md") -> "text/plain"
            lower.endsWith(".json") -> "application/json"
            lower.endsWith(".csv") -> "text/csv"
            lower.endsWith(".py") -> "text/x-python"
            lower.endsWith(".kt") -> "text/x-kotlin"
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".obj") -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    fun canReadContentUri(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun decodeFileBytes(payload: String): ByteArray? {
        return try {
            if (payload.startsWith("B64:")) {
                Base64.decode(payload.removePrefix("B64:"), Base64.DEFAULT)
            } else {
                payload.toByteArray(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun readFolderTree(context: Context, treeUri: Uri): PickedFolderMeta = withContext(Dispatchers.IO) {
        try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val treeDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            var folderName = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Shared Folder" }
            context.contentResolver.query(
                treeDocUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    folderName = c.getString(0) ?: folderName
                }
            }

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val entries = mutableListOf<String>()
            var totalBytes = 0L
            var count = 0
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext() && count < 100) {
                    val childName = cursor.getString(0) ?: "item"
                    val childMime = cursor.getString(1) ?: ""
                    val childSize = cursor.getLong(2)
                    val isDir = childMime == DocumentsContract.Document.MIME_TYPE_DIR
                    totalBytes += childSize
                    count++
                    val badge = if (isDir) "[DIR]" else formatBytes(childSize)
                    entries.add("${if (isDir) "📁" else "📄"} $childName • $badge")
                }
            }
            PickedFolderMeta(
                folderName = folderName,
                itemCount = count,
                totalBytes = totalBytes,
                manifestText = if (entries.isEmpty()) "(Empty folder)" else entries.joinToString("\n")
            )
        } catch (_: Exception) {
            PickedFolderMeta("Shared Folder", 0, 0L, "Unable to read directory entries")
        }
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
        var size = 0L
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) {
        }
        return name to size
    }

    // --- 3D Wavefront OBJ Parser & Built-in Parametric 3D Models ---

    fun parseObjMesh(name: String, objText: String): Mesh3D {
        val verts = mutableListOf<Vec3>()
        val faces = mutableListOf<List<Int>>()
        val edgeSet = LinkedHashSet<Pair<Int, Int>>()

        for (rawLine in objText.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("v ")) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 4) {
                    val x = parts[1].toFloatOrNull() ?: 0f
                    val y = parts[2].toFloatOrNull() ?: 0f
                    val z = parts[3].toFloatOrNull() ?: 0f
                    verts.add(Vec3(x, y, z))
                }
            } else if (line.startsWith("f ")) {
                val parts = line.split(Regex("\\s+")).drop(1)
                val indices = parts.mapNotNull { token ->
                    val idx = token.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                    if (idx > 0) idx - 1 else verts.size + idx
                }.filter { it in verts.indices }
                if (indices.size >= 2) {
                    faces.add(indices)
                    for (i in indices.indices) {
                        val a = indices[i]
                        val b = indices[(i + 1) % indices.size]
                        val edge = if (a < b) a to b else b to a
                        edgeSet.add(edge)
                    }
                }
            }
        }

        if (verts.isEmpty()) {
            return presetCubeObj(name)
        }
        // Normalize vertices to [-1, 1]
        val maxAbs = verts.maxOf { maxOf(kotlin.math.abs(it.x), kotlin.math.abs(it.y), kotlin.math.abs(it.z)) }
            .coerceAtLeast(0.001f)
        val norm = verts.map { Vec3(it.x / maxAbs, it.y / maxAbs, it.z / maxAbs) }
        return Mesh3D(name = name, vertices = norm, edges = edgeSet.toList(), faces = faces)
    }

    fun presetModelObj(preset: String): Pair<String, String> {
        return when (preset) {
            "Crystal Octahedron" -> "Crystal_Octahedron.obj" to """
                v 0 1 0
                v 1 0 0
                v 0 0 1
                v -1 0 0
                v 0 0 -1
                v 0 -1 0
                f 1 2 3
                f 1 3 4
                f 1 4 5
                f 1 5 2
                f 6 3 2
                f 6 4 3
                f 6 5 4
                f 6 2 5
            """.trimIndent()
            "Toroidal Ring" -> {
                val sb = StringBuilder()
                val majorSteps = 12
                val minorSteps = 6
                val R = 0.72f
                val r = 0.28f
                for (i in 0 until majorSteps) {
                    val u = (i * 2.0 * Math.PI / majorSteps)
                    for (j in 0 until minorSteps) {
                        val v = (j * 2.0 * Math.PI / minorSteps)
                        val x = ((R + r * cos(v)) * cos(u)).toFloat()
                        val y = (r * sin(v)).toFloat()
                        val z = ((R + r * cos(v)) * sin(u)).toFloat()
                        sb.append("v $x $y $z\n")
                    }
                }
                for (i in 0 until majorSteps) {
                    val nextI = (i + 1) % majorSteps
                    for (j in 0 until minorSteps) {
                        val nextJ = (j + 1) % minorSteps
                        val a = i * minorSteps + j + 1
                        val b = nextI * minorSteps + j + 1
                        val c = nextI * minorSteps + nextJ + 1
                        val d = i * minorSteps + nextJ + 1
                        sb.append("f $a $b $c $d\n")
                    }
                }
                "Toroidal_Ring.obj" to sb.toString()
            }
            else -> "Cyber_Cube.obj" to """
                v -1 -1 -1
                v 1 -1 -1
                v 1 1 -1
                v -1 1 -1
                v -1 -1 1
                v 1 -1 1
                v 1 1 1
                v -1 1 1
                f 1 2 3 4
                f 5 6 7 8
                f 1 2 6 5
                f 2 3 7 6
                f 3 4 8 7
                f 4 1 5 8
            """.trimIndent()
        }
    }

    private fun presetCubeObj(name: String): Mesh3D =
        parseObjMesh(name, presetModelObj("Cyber Cube").second)
}

class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    fun start(): Boolean {
        return try {
            val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(24_000)
            r.setAudioSamplingRate(16_000)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            outputFile = file
            startTimeMs = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            cleanup()
            false
        }
    }

    fun pollAmplitude(): Float {
        return try {
            val amp = recorder?.maxAmplitude ?: 0
            (amp / 32767f).coerceIn(0.05f, 1f)
        } catch (_: Exception) {
            0.1f
        }
    }

    fun stopAndEncodeBase64(): Pair<String, Long>? {
        return try {
            val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(500L)
            recorder?.apply {
                stop()
                release()
            }
            recorder = null
            val bytes = outputFile?.readBytes() ?: return null
            outputFile?.delete()
            outputFile = null
            // Keep under Firestore message payload cap
            if (bytes.size > 320_000) return null
            Base64.encodeToString(bytes, Base64.NO_WRAP) to elapsed
        } catch (_: Exception) {
            cleanup()
            null
        }
    }

    fun cancel() {
        cleanup()
    }

    private fun cleanup() {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

class VoiceNotePlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private var currentKey: String? = null

    fun playBase64(key: String, base64Audio: String, onFinished: () -> Unit): Boolean {
        stop()
        return try {
            val bytes = Base64.decode(base64Audio, Base64.DEFAULT)
            val tmp = File(context.cacheDir, "play_${key.hashCode()}.m4a")
            FileOutputStream(tmp).use { it.write(bytes) }
            val mp = MediaPlayer().apply {
                setDataSource(tmp.absolutePath)
                setOnCompletionListener {
                    stop()
                    onFinished()
                }
                prepare()
                start()
            }
            player = mp
            currentKey = key
            true
        } catch (_: Exception) {
            stop()
            onFinished()
            false
        }
    }

    fun stop() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        currentKey = null
    }
}
