package com.omniai.app

import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.omniai.app.ui.OmniScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : androidx.activity.ComponentActivity() {
    private var textToSpeech: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech?.language = Locale.forLanguageTag("vi-VN")
            }
        }
        setContent {
            var importedDocument by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<String?>(null)
            }
            var speechText by androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<String?>(null)
            }
            val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    lifecycleScope.launch {
                        runCatching { withContext(Dispatchers.IO) { readDocument(uri) } }
                            .onSuccess { content ->
                                importedDocument = content
                            }
                            .onFailure { error ->
                                android.widget.Toast.makeText(
                                    this@MainActivity,
                                    error.message ?: "Không thể đọc tệp.",
                                    android.widget.Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                }
            }
            val speechLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val spoken = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                if (!spoken.isNullOrBlank()) speechText = spoken
            }
            OmniScreen(
                onImport = { importLauncher.launch(arrayOf("text/*", "application/pdf", "image/*")) },
                onVoiceInput = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Hãy nói nội dung bạn muốn hỏi")
                    }
                    runCatching { speechLauncher.launch(intent) }.onFailure {
                        android.widget.Toast.makeText(this, "Thiết bị chưa hỗ trợ nhận dạng giọng nói.", android.widget.Toast.LENGTH_LONG).show()
                    }
                },
                onSpeak = { text ->
                    textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "omniai-answer")
                },
                importedContent = importedDocument,
                onImportedContentConsumed = { importedDocument = null },
                speechText = speechText,
                onSpeechConsumed = { speechText = null }
            )
        }
    }

    private suspend fun readDocument(uri: android.net.Uri): String {
        val mime = contentResolver.getType(uri).orEmpty()
        val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }.orEmpty()
        return when {
            mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true) -> {
                val input = contentResolver.openInputStream(uri) ?: error("Không mở được tệp PDF.")
                input.use { stream ->
                    val document = com.tom_roush.pdfbox.pdmodel.PDDocument.load(stream)
                    document.use {
                        require(it.numberOfPages <= 100) { "PDF vượt quá giới hạn 100 trang." }
                        com.tom_roush.pdfbox.text.PDFTextStripper().getText(it).take(100_000)
                    }
                }
            }
            mime.startsWith("image/") -> {
                val image = com.google.mlkit.vision.common.InputImage.fromFilePath(this, uri)
                val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
                    com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
                )
                try {
                    com.google.android.gms.tasks.Tasks.await(recognizer.process(image)).text.take(100_000)
                } finally {
                    recognizer.close()
                }
            }
            else -> {
                val input = contentResolver.openInputStream(uri) ?: error("Không mở được tệp.")
                input.use {
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = it.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= 512 * 1024) { "Tệp văn bản lớn hơn giới hạn 512 KB." }
                        output.write(buffer, 0, read)
                    }
                    val bytes = output.toByteArray()
                    bytes.toString(Charsets.UTF_8)
                }
            }
        }.ifBlank { "Không tìm thấy văn bản có thể đọc trong tệp này." }
    }

    override fun onDestroy() {
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        super.onDestroy()
    }

}
