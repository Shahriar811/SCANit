package com.example.scanit.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.scanit.util.DocumentFormattingOptions
import com.example.scanit.util.ExportPageSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ExportSessionState(
    val text: String = "",
    val fileName: String = "SCANit_${System.currentTimeMillis()}",
    val formatting: DocumentFormattingOptions = DocumentFormattingOptions(),
    val documentImageUris: List<Uri> = emptyList()
)

/**
 * Holds potentially large scanned article text and image URI lists outside Compose Navigation URLs.
 */
class ExportViewModel : ViewModel() {
    private val _state = MutableStateFlow(ExportSessionState())
    val state: StateFlow<ExportSessionState> = _state.asStateFlow()

    fun setTextExport(
        text: String,
        defaultTitle: String = "",
        defaultPageSize: String = "A4"
    ) {
        _state.value = ExportSessionState(
            text = text,
            fileName = "SCANit_${System.currentTimeMillis()}",
            formatting = DocumentFormattingOptions(
                pageSize = ExportPageSize.fromName(defaultPageSize),
                title = defaultTitle
            )
        )
    }

    fun setDocumentExport(uris: List<Uri>, defaultPageSize: String = "A4") {
        _state.value = ExportSessionState(
            documentImageUris = uris,
            fileName = "SCANit_Document_${System.currentTimeMillis()}",
            formatting = DocumentFormattingOptions(
                pageSize = ExportPageSize.fromName(defaultPageSize)
            )
        )
    }

    fun updateText(text: String) {
        _state.update { it.copy(text = text) }
    }

    fun updateFileName(fileName: String) {
        _state.update { it.copy(fileName = fileName) }
    }

    fun updateFormatting(formatting: DocumentFormattingOptions) {
        _state.update { it.copy(formatting = formatting) }
    }
}
