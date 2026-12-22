package com.omniai.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.omniai.app.media.ImageStudio
import com.omniai.app.media.VideoApiClient
import com.omniai.app.media.VideoStudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ImageStudioPage(modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val studio = remember { ImageStudio() }
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var current by remember { mutableStateOf<Bitmap?>(null) }
    var undoStack by remember { mutableStateOf(listOf<Bitmap>()) }
    var redoStack by remember { mutableStateOf(listOf<Bitmap>()) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    var prompt by remember { mutableStateOf("") }
    var textOverlay by remember { mutableStateOf("") }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var progress by remember { mutableStateOf("") }
    var showConfirm by remember { mutableStateOf(false) }

    fun commit(next: Bitmap?) {
        if (next != null) {
            current?.let { undoStack = undoStack + it }
            redoStack = emptyList()
            current = next
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) withContext(Dispatchers.Main) {
                    val display = Bitmap.createScaledBitmap(
                        bitmap,
                        minOf(bitmap.width, 1600),
                        (bitmap.height * minOf(bitmap.width, 1600).toFloat() / bitmap.width).toInt(),
                        true
                    )
                    original = display
                    current = display.copy(display.config ?: Bitmap.Config.ARGB_8888, true)
                    undoStack = emptyList()
                    redoStack = emptyList()
                }
            }
        }
    }
    val saveImage = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) {
            val bitmap = current
            if (bitmap != null) {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
            }
        }
    }

    Column(modifier.padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickImage.launch(arrayOf("image/*")) }) { Text("Chọn ảnh") }
            IconButton(enabled = undoStack.isNotEmpty(), onClick = {
                val previous = undoStack.lastOrNull()
                if (previous != null) {
                    current?.let { redoStack = redoStack + it }
                    undoStack = undoStack.dropLast(1)
                    current = previous.copy(previous.config ?: Bitmap.Config.ARGB_8888, true)
                }
            }) { Icon(Icons.Default.Undo, contentDescription = "Hoàn tác") }
            IconButton(enabled = redoStack.isNotEmpty(), onClick = {
                val next = redoStack.lastOrNull()
                if (next != null) {
                    current?.let { undoStack = undoStack + it }
                    redoStack = redoStack.dropLast(1)
                    current = next.copy(next.config ?: Bitmap.Config.ARGB_8888, true)
                }
            }) { Icon(Icons.Default.Redo, contentDescription = "Làm lại") }
            IconButton(enabled = original != null, onClick = {
                original?.let {
                    undoStack = undoStack + (current ?: it)
                    current = it.copy(it.config ?: Bitmap.Config.ARGB_8888, true)
                }
            }) { Text("Gốc") }
            Spacer(Modifier.weight(1f))
            IconButton(enabled = current != null, onClick = { saveImage.launch("omniai-edit.png") }) {
                Icon(Icons.Default.Download, contentDescription = "Lưu ảnh")
            }
        }

        if (current == null) {
            Text("Chọn ảnh để xóa vật thể, tách nền, chỉnh sáng/màu hoặc viết lệnh sửa.")
        } else {
            val bitmap = current!!
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Ảnh đang chỉnh",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .pointerInput(bitmap) {
                        detectDragGestures(
                            onDragStart = { dragStart = it },
                            onDrag = { change, _ -> dragEnd = change.position },
                            onDragEnd = {
                                val start = dragStart
                                val end = dragEnd
                                if (start != null && end != null) {
                                    val xScale = bitmap.width / size.width.toFloat()
                                    val yScale = bitmap.height / size.height.toFloat()
                                    val rect = Rect(
                                        ((minOf(start.x, end.x)) * xScale).toInt(),
                                        ((minOf(start.y, end.y)) * yScale).toInt(),
                                        ((maxOf(start.x, end.x)) * xScale).toInt(),
                                        ((maxOf(start.y, end.y)) * yScale).toInt()
                                    )
                                    commit(studio.removeRegion(bitmap, rect))
                                }
                                dragStart = null
                                dragEnd = null
                            }
                        )
                    },
                contentScale = ContentScale.Fit
            )
        }

        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("Lệnh sửa ảnh") },
            placeholder = { Text("Ví dụ: xóa vật thể trong vùng tô, đổi nền thành biển") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = current != null && prompt.isNotBlank(),
                onClick = {
                    val source = current!!
                    val normalized = prompt.lowercase()
                    scope.launch(Dispatchers.IO) {
                        val next = when {
                            normalized.contains("tách nền") -> segmentSubject(source)
                            normalized.contains("biển") || normalized.contains("bãi biển") -> changeSeaBackground(source)
                            normalized.contains("phục hồi") || normalized.contains("ảnh cũ") -> studio.restoreOldPhoto(source)
                            normalized.contains("làm nét") -> studio.contrast(source, 1.18f)
                            normalized.contains("xóa") && dragStart == null && dragEnd == null ->
                                studio.restoreOldPhoto(source)
                            else -> studio.restoreOldPhoto(source)
                        }
                        withContext(Dispatchers.Main) { commit(next) }
                    }
                }
            ) { Text("Áp dụng") }
        }

        Text("Độ sáng")
        Slider(
            value = brightness,
            onValueChange = { brightness = it },
            valueRange = -100f..100f
        )
        Text("Tương phản")
        Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.5f..2f)
        Text("Độ bão hòa")
        Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..2f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = current != null, onClick = {
                commit(studio.brightness(current!!, brightness))
            }) { Text("Sáng") }
            OutlinedButton(enabled = current != null, onClick = {
                commit(studio.contrast(current!!, contrast))
            }) { Text("Tương phản") }
            OutlinedButton(enabled = current != null, onClick = {
                commit(studio.saturation(current!!, saturation))
            }) { Text("Màu") }
            OutlinedButton(enabled = current != null, onClick = {
                commit(studio.rotate(current!!, 90f))
            }) { Icon(Icons.Default.RotateLeft, contentDescription = null); Text(" Xoay") }
            OutlinedButton(enabled = current != null, onClick = {
                commit(studio.flip(current!!, true))
            }) { Icon(Icons.Default.Flip, contentDescription = null); Text(" Lật") }
        }

        OutlinedTextField(
            value = textOverlay,
            onValueChange = { textOverlay = it },
            label = { Text("Chữ trên ảnh") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(enabled = current != null && textOverlay.isNotBlank(), onClick = {
            commit(studio.addText(current!!, textOverlay))
        }) { Text("Chèn chữ") }

        if (progress.isNotBlank()) Text(progress)
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Xác nhận") },
            text = { Text("Thay đổi sẽ áp dụng lên ảnh đang mở.") },
            confirmButton = { TextButton(onClick = { showConfirm = false }) { Text("Đồng ý") } },
            dismissButton = { TextButton(onClick = { showConfirm = false }) { Text("Hủy") } }
        )
    }
}

private fun segmentSubject(source: Bitmap): Bitmap {
    val options = SelfieSegmenterOptions.Builder()
        .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
        .build()
    val segmenter = Segmentation.getClient(options)
    val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(source, 0)))
    val buffer = mask.buffer
    val floatBuffer = buffer.asFloatBuffer()
    val width = mask.width
    val height = mask.height
    val outPixels = IntArray(source.width * source.height)
    source.getPixels(outPixels, 0, source.width, 0, 0, source.width, source.height)
    for (y in 0 until source.height) {
        for (x in 0 until source.width) {
            val mx = x * width / source.width
            val my = y * height / source.height
            val confidence = floatBuffer.get(my * width + mx)
            if (confidence < 0.5f) outPixels[y * source.width + x] = Color.TRANSPARENT
        }
    }
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    out.setPixels(outPixels, 0, source.width, 0, 0, source.width, source.height)
    segmenter.close()
    return out
}

private fun changeSeaBackground(source: Bitmap): Bitmap {
    val subjectOptions = SelfieSegmenterOptions.Builder()
        .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
        .build()
    val segmenter = Segmentation.getClient(subjectOptions)
    val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(source, 0)))
    val buffer = mask.buffer
    val floatBuffer = buffer.asFloatBuffer()
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(Color.rgb(120, 190, 230))
    val sky = Paint()
    sky.color = Color.rgb(225, 245, 255)
    canvas.drawRect(0f, 0f, source.width.toFloat(), source.height * 0.45f, sky)
    val water = Paint()
    water.color = Color.rgb(35, 150, 210)
    canvas.drawRect(0f, source.height * 0.45f, source.width.toFloat(), source.height.toFloat(), water)
    val subject = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    subject.setPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    val subjectPixels = IntArray(source.width * source.height)
    for (y in 0 until source.height) {
        for (x in 0 until source.width) {
            val mx = x * mask.width / source.width
            val my = y * mask.height / source.height
            val confidence = floatBuffer.get(my * mask.width + mx)
            subjectPixels[y * source.width + x] =
                if (confidence >= 0.5f) pixels[y * source.width + x] else Color.TRANSPARENT
        }
    }
    subject.setPixels(subjectPixels, 0, source.width, 0, 0, source.width, source.height)
    canvas.drawBitmap(subject, 0f, 0f, null)
    segmenter.close()
    return out
}

@Composable
fun VideoStudioPage(modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var images by remember { mutableStateOf(listOf<Uri>()) }
    var description by remember { mutableStateOf("") }
    var duration by remember { mutableFloatStateOf(5f) }
    var ratio by remember { mutableStateOf("9:16") }
    var style by remember { mutableStateOf("Điện ảnh") }
    var subtitle by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var status by remember { mutableStateOf("") }
    var modeOnline by remember { mutableStateOf(false) }
    var showCostConfirm by remember { mutableStateOf(false) }
    var videoKey by remember { mutableStateOf("") }
    var videoEndpoint by remember { mutableStateOf("") }
    var videoModel by remember { mutableStateOf("") }
    val cancelled = remember { AtomicBoolean(false) }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        images = uris
    }
    val saveVideo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
        val source = outputFile
        if (uri != null && source != null) {
            context.contentResolver.openOutputStream(uri)?.use { target ->
                source.inputStream().use { input -> input.copyTo(target) }
            }
        }
    }

    Column(modifier.padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { pickImages.launch(arrayOf("image/*")) }) {
            Text(if (images.isEmpty()) "Chọn ảnh" else "Chọn lại ${images.size} ảnh")
        }
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Mô tả video") },
            modifier = Modifier.fillMaxWidth()
        )
        Text("Thời lượng: ${duration.toInt()} giây")
        Slider(value = duration, onValueChange = { duration = it }, valueRange = 2f..60f)
        Text("Tỉ lệ")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("9:16", "16:9", "1:1").forEach { item ->
                OutlinedButton(onClick = { ratio = item }) {
                    Text(item, color = if (ratio == item) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        OutlinedTextField(
            value = style,
            onValueChange = { style = it },
            label = { Text("Phong cách") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = subtitle,
            onValueChange = { subtitle = it },
            label = { Text("Phụ đề") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Online API")
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.Switch(checked = modeOnline, onCheckedChange = { modeOnline = it })
        }
        if (modeOnline) {
            OutlinedTextField(videoKey, { videoKey = it }, label = { Text("Video API key") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(videoEndpoint, { videoEndpoint = it }, label = { Text("HTTPS video endpoint") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(videoModel, { videoModel = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
        }
        val estimate = if (modeOnline) "${(duration.toInt() * 0.05).format(2)} USD (ước tính)" else "Miễn phí, xử lý trên thiết bị"
        Text("Chi phí: $estimate")
        if (busy) {
            LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            Row {
                Text("Đang tạo: ${(progress * 100).toInt()}%")
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = {
                    cancelled.set(true)
                    status = "Đã yêu cầu hủy."
                }) { Text("Hủy") }
            }
        } else {
            Button(
                enabled = description.isNotBlank() && (!modeOnline || (videoKey.isNotBlank() && videoEndpoint.isNotBlank())),
                onClick = { showCostConfirm = true }
            ) { Text(if (modeOnline) "Tạo bằng API" else "Tạo video offline") }
        }

        if (status.isNotBlank()) Text(status)
        if (outputFile != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val file = outputFile!!
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "video/mp4")
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    })
                }) { Text("Xem trước") }
                OutlinedButton(onClick = { saveVideo.launch("omniai-video.mp4") }) {
                    Icon(Icons.Default.Download, contentDescription = null); Text(" Lưu MP4")
                }
                OutlinedButton(onClick = {
                    val file = outputFile!!
                    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    context.startActivity(android.content.Intent.createChooser(
                        android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                        "Chia sẻ video"
                    ))
                }) { Icon(Icons.Default.Share, contentDescription = null); Text(" Chia sẻ") }
            }
        }
    }

    if (showCostConfirm) {
        AlertDialog(
            onDismissRequest = { showCostConfirm = false },
            title = { Text("Xác nhận tạo video") },
            text = { Text("Chi phí ước tính: $estimate\nThời lượng: ${duration.toInt()} giây, tỉ lệ $ratio.") },
            confirmButton = {
                TextButton(onClick = {
                    showCostConfirm = false
                    busy = true
                    progress = 0f
                    cancelled.set(false)
                    status = ""
                    scope.launch {
                        try {
                            if (modeOnline) {
                                val url = withContext(Dispatchers.IO) {
                                    VideoApiClient().create(
                                        videoEndpoint,
                                        videoKey,
                                        videoModel.ifBlank { "video-model" },
                                        description,
                                        duration.toInt(),
                                        ratio,
                                        style
                                    )
                                }
                                status = "API đã trả về video: $url"
                            } else {
                                val (width, height) = when (ratio) {
                                    "16:9" -> 1280 to 720
                                    "1:1" -> 720 to 720
                                    else -> 720 to 1280
                                }
                                val file = File(context.cacheDir, "omniai-${System.currentTimeMillis()}.mp4")
                                withContext(Dispatchers.IO) {
                                    VideoStudio().createOfflineMontage(
                                        context,
                                        images,
                                        file,
                                        width,
                                        height,
                                        duration.toInt(),
                                        subtitle.ifBlank { description },
                                        { progress = it },
                                        cancelled
                                    )
                                }
                                outputFile = file
                                status = "Đã tạo MP4 offline."
                            }
                        } catch (e: Exception) {
                            status = e.message ?: "Không thể tạo video."
                        } finally {
                            busy = false
                            progress = 1f
                        }
                    }
                }) { Text("Tạo") }
            },
            dismissButton = { TextButton(onClick = { showCostConfirm = false }) { Text("Hủy") } }
        )
    }
}

private fun Double.format(digits: Int): String = "%.${digits}f".format(java.util.Locale.US, this)
