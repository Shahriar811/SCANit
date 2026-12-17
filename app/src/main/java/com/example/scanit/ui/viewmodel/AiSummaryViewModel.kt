package com.example.scanit.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.scanit.ui.common.ScannedImage
import com.example.scanit.util.GroqSummaryService
import com.example.scanit.util.ImageProcessor
import com.example.scanit.util.OcrHelper
import com.example.scanit.util.SummaryStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AiSummaryUiState(
    val stagedImages: List<ScannedImage> = emptyList(),
    val sourceLabel: String? = null,
    val extractedText: String = "",
    val summaryText: String = "",
    val selectedStyle: SummaryStyle = SummaryStyle.CONCISE,
    val isExtractingText: Boolean = false,
    val isSummarizing: Boolean = false,
    val errorMessage: String? = null,
    val activeModel: String = SettingsViewModel.GROQ_MODEL,
    val hasProcessedInput: Boolean = false
)

class AiSummaryViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(AiSummaryUiState())
    val uiState: StateFlow<AiSummaryUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun resetSession() {
        activeJob?.cancel()
        _uiState.value = AiSummaryUiState()
    }

    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                stagedImages = state.stagedImages + uris.map { ScannedImage(it) },
                errorMessage = null
            )
        }
    }

    fun insertImage(index: Int, image: ScannedImage) {
        _uiState.update { state ->
            val next = state.stagedImages.toMutableList()
            next.add(index.coerceIn(0, next.size), image)
            state.copy(stagedImages = next)
        }
    }

    fun updateStagedImage(index: Int, updated: ScannedImage) {
        _uiState.update { state ->
            if (index !in state.stagedImages.indices) return@update state
            val next = state.stagedImages.toMutableList()
            next[index] = updated
            state.copy(stagedImages = next)
        }
    }

    fun moveStagedImage(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            if (fromIndex !in state.stagedImages.indices || toIndex !in state.stagedImages.indices) {
                return@update state
            }
            val next = state.stagedImages.toMutableList()
            val item = next.removeAt(fromIndex)
            next.add(toIndex, item)
            state.copy(stagedImages = next)
        }
    }

    fun removeStagedImage(index: Int): ScannedImage? {
        val current = _uiState.value.stagedImages
        if (index !in current.indices) return null
        val removed = current[index]
        _uiState.update { state ->
            val next = state.stagedImages.toMutableList()
            if (index in next.indices) next.removeAt(index)
            state.copy(stagedImages = next)
        }
        return removed
    }

    fun setStyle(style: SummaryStyle) {
        _uiState.update { it.copy(selectedStyle = style) }
    }

    fun updateExtractedText(text: String) {
        _uiState.update { it.copy(extractedText = text) }
    }

    fun startWithText(
        text: String,
        apiKey: String,
        model: String,
        sourceLabel: String = "Scanned Text",
        style: SummaryStyle = _uiState.value.selectedStyle
    ) {
        activeJob?.cancel()
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    stagedImages = emptyList(),
                    sourceLabel = sourceLabel,
                    extractedText = "",
                    summaryText = "",
                    selectedStyle = style,
                    isExtractingText = false,
                    isSummarizing = false,
                    hasProcessedInput = true,
                    errorMessage = "No text was found to summarize."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                stagedImages = emptyList(),
                sourceLabel = sourceLabel,
                extractedText = trimmed,
                summaryText = "",
                selectedStyle = style,
                isExtractingText = false,
                isSummarizing = true,
                errorMessage = null,
                activeModel = model,
                hasProcessedInput = true
            )
        }

        activeJob = viewModelScope.launch {
            runSummary(trimmed, apiKey, model, style)
        }
    }

    fun startWithImageUri(
        context: Context,
        uri: Uri,
        sourceLabel: String,
        apiKey: String,
        model: String,
        ignoreNumbers: Boolean,
        style: SummaryStyle = _uiState.value.selectedStyle
    ) {
        startWithImages(
            context = context,
            uris = listOf(uri),
            sourceLabel = sourceLabel,
            apiKey = apiKey,
            model = model,
            ignoreNumbers = ignoreNumbers,
            style = style
        )
    }

    fun startWithImages(
        context: Context,
        uris: List<Uri>,
        sourceLabel: String,
        apiKey: String,
        model: String,
        ignoreNumbers: Boolean,
        style: SummaryStyle = _uiState.value.selectedStyle
    ) {
        _uiState.update {
            it.copy(
                stagedImages = uris.map { uri -> ScannedImage(uri) },
                sourceLabel = sourceLabel,
                selectedStyle = style,
                summaryText = "",
                errorMessage = null
            )
        }
        extractAndSummarize(
            context = context,
            apiKey = apiKey,
            model = model,
            ignoreNumbers = ignoreNumbers,
            style = style
        )
    }

    fun extractAndSummarize(
        context: Context,
        apiKey: String,
        model: String,
        ignoreNumbers: Boolean,
        style: SummaryStyle = _uiState.value.selectedStyle
    ) {
        val imagesSnapshot = _uiState.value.stagedImages
        if (imagesSnapshot.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Please capture or select at least one image first.")
            }
            return
        }

        activeJob?.cancel()
        _uiState.update {
            it.copy(
                isExtractingText = true,
                isSummarizing = false,
                selectedStyle = style,
                errorMessage = null,
                activeModel = model
            )
        }

        activeJob = viewModelScope.launch {
            try {
                val processedUris = withContext(Dispatchers.IO) {
                    imagesSnapshot.map { scannedImage ->
                        if (scannedImage.adjustment.hasChanges()) {
                            val adjusted = ImageProcessor.getAdjustedBitmap(
                                context,
                                scannedImage.uri,
                                scannedImage.adjustment
                            )
                            if (adjusted != null) {
                                val outUri = ImageProcessor.saveAdjustedBitmap(context, adjusted, "summary_ocr")
                                adjusted.recycle()
                                outUri
                            } else {
                                scannedImage.uri
                            }
                        } else {
                            scannedImage.uri
                        }
                    }
                }

                val recognizedText = OcrHelper.extractTextFromImages(
                    context = context,
                    uris = processedUris,
                    ignoreNumbers = ignoreNumbers
                )

                if (recognizedText.isBlank()) {
                    _uiState.update {
                        it.copy(
                            isExtractingText = false,
                            isSummarizing = false,
                            errorMessage = "No readable text detected in the scanned page(s). Try Auto Crop or B&W Crisp filter."
                        )
                    }
                    return@launch
                }

                _uiState.update {
                    it.copy(
                        extractedText = recognizedText,
                        summaryText = "",
                        isExtractingText = false,
                        isSummarizing = true,
                        hasProcessedInput = true,
                        sourceLabel = it.sourceLabel ?: "${imagesSnapshot.size} scanned page${if (imagesSnapshot.size > 1) "s" else ""}"
                    )
                }

                runSummary(recognizedText, apiKey, model, style)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExtractingText = false,
                        isSummarizing = false,
                        errorMessage = "Failed to extract text: ${e.message ?: "Unknown OCR error"}"
                    )
                }
            }
        }
    }

    fun regenerateSummary(
        apiKey: String,
        model: String,
        style: SummaryStyle = _uiState.value.selectedStyle
    ) {
        val text = _uiState.value.extractedText.trim()
        if (text.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "No scanned text available to summarize.")
            }
            return
        }

        activeJob?.cancel()
        _uiState.update {
            it.copy(
                selectedStyle = style,
                isSummarizing = true,
                errorMessage = null,
                activeModel = model
            )
        }

        activeJob = viewModelScope.launch {
            runSummary(text, apiKey, model, style)
        }
    }

    private suspend fun runSummary(
        text: String,
        apiKey: String,
        model: String,
        style: SummaryStyle
    ) {
        val result = GroqSummaryService.summarizeArticle(
            articleText = text,
            apiKey = apiKey,
            model = model,
            style = style
        )
        result.fold(
            onSuccess = { summary ->
                _uiState.update {
                    it.copy(
                        summaryText = summary,
                        isSummarizing = false,
                        errorMessage = null,
                        activeModel = model
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        isSummarizing = false,
                        errorMessage = error.message ?: "Failed to generate AI summary."
                    )
                }
            }
        )
    }
}
