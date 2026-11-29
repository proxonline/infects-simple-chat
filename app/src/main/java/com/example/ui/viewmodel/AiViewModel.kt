package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.AiModelChoice
import com.example.data.repository.AiRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class AiTurn(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val generatedBitmap: Bitmap? = null,
    val modelLabel: String? = null,
)

sealed interface AiRunState {
    data object Idle : AiRunState
    data object Loading : AiRunState
    data class Streaming(val partialText: String) : AiRunState
    data class Error(val message: String) : AiRunState
}

class AiViewModel(
    private val aiRepo: AiRepository,
) : ViewModel() {

    private val _selectedModel = MutableStateFlow(AiModelChoice.FAST_DRAFT)
    val selectedModel: StateFlow<AiModelChoice> = _selectedModel.asStateFlow()

    private val _turns = MutableStateFlow<List<AiTurn>>(emptyList())
    val turns: StateFlow<List<AiTurn>> = _turns.asStateFlow()

    private val _runState = MutableStateFlow<AiRunState>(AiRunState.Idle)
    val runState: StateFlow<AiRunState> = _runState.asStateFlow()

    private val _attachedBitmap = MutableStateFlow<Bitmap?>(null)
    val attachedBitmap: StateFlow<Bitmap?> = _attachedBitmap.asStateFlow()

    private val _lastPrompt = MutableStateFlow<String?>(null)
    val lastPrompt: StateFlow<String?> = _lastPrompt.asStateFlow()

    fun selectModel(choice: AiModelChoice) {
        _selectedModel.value = choice
    }

    fun attachBitmap(bitmap: Bitmap?) {
        _attachedBitmap.value = bitmap
    }

    fun clearHistory() {
        _turns.value = emptyList()
        _runState.value = AiRunState.Idle
        _lastPrompt.value = null
    }

    fun retryWithFastDraft() {
        val prompt = _lastPrompt.value?.takeIf { it.isNotBlank() } ?: return
        _selectedModel.value = AiModelChoice.FAST_DRAFT
        submitPrompt(prompt)
    }

    fun submitPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return
        _lastPrompt.value = prompt
        val modelChoice = _selectedModel.value
        val image = _attachedBitmap.value
        _attachedBitmap.value = null
        val priorHistory = _turns.value

        _turns.value = priorHistory + AiTurn(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = prompt,
        )

        if (modelChoice == AiModelChoice.IMAGE_STUDIO) {
            generateStudioImage(prompt)
            return
        }

        viewModelScope.launch {
            _runState.value = AiRunState.Loading
            var usedChoice = modelChoice
            val sb = StringBuilder()
            try {
                withTimeout(45_000L) {
                    aiRepo.streamPrompt(modelChoice, prompt, image, priorHistory).collect { chunk ->
                        sb.append(chunk)
                        _runState.value = AiRunState.Streaming(sb.toString())
                    }
                }
                finalizeTextResult(sb.toString().trim(), usedChoice.displayName)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI stream timed out on ${modelChoice.modelId}", e)
                if (modelChoice != AiModelChoice.FAST_DRAFT && sb.isEmpty()) {
                    fallbackStreamToFastDraft(prompt, image, priorHistory)
                } else {
                    _runState.value = AiRunState.Error("Request timed out. Please try again with Fast Draft.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI call failed on ${modelChoice.modelId}", e)
                if (modelChoice != AiModelChoice.FAST_DRAFT && sb.isEmpty()) {
                    fallbackStreamToFastDraft(prompt, image, priorHistory)
                } else {
                    _runState.value = AiRunState.Error(e.localizedMessage ?: "AI generation failed.")
                }
            }
        }
    }

    private suspend fun fallbackStreamToFastDraft(
        prompt: String,
        image: Bitmap?,
        priorHistory: List<AiTurn>,
    ) {
        val sb = StringBuilder()
        try {
            withTimeout(40_000L) {
                aiRepo.streamPrompt(AiModelChoice.FAST_DRAFT, prompt, image, priorHistory).collect { chunk ->
                    sb.append(chunk)
                    _runState.value = AiRunState.Streaming(sb.toString())
                }
            }
            finalizeTextResult(sb.toString().trim(), "${AiModelChoice.FAST_DRAFT.displayName} (Fallback)")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Fallback AI stream timed out", e)
            _runState.value = AiRunState.Error("Request timed out after 40 seconds. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Fallback AI call failed", e)
            _runState.value = AiRunState.Error(e.localizedMessage ?: "AI generation failed.")
        }
    }

    private fun finalizeTextResult(finalOut: String, label: String) {
        if (finalOut.isNotEmpty()) {
            _turns.value = _turns.value + AiTurn(
                id = "m_${System.currentTimeMillis()}",
                isUser = false,
                text = finalOut,
                modelLabel = label,
            )
            _runState.value = AiRunState.Idle
        } else {
            _runState.value = AiRunState.Error("Model returned an empty response.")
        }
    }

    private fun generateStudioImage(prompt: String) {
        viewModelScope.launch {
            _runState.value = AiRunState.Loading
            try {
                val bmp = aiRepo.generateImage(prompt)
                if (bmp != null) {
                    _turns.value = _turns.value + AiTurn(
                        id = "img_${System.currentTimeMillis()}",
                        isUser = false,
                        text = "Generated artwork for: \"$prompt\"",
                        generatedBitmap = bmp,
                        modelLabel = AiModelChoice.IMAGE_STUDIO.displayName,
                    )
                    _runState.value = AiRunState.Idle
                } else {
                    _runState.value = AiRunState.Error("No image was returned by Nano Banana 2.1.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _runState.value = AiRunState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _runState.value = AiRunState.Error(e.localizedMessage ?: "Image generation failed.")
            }
        }
    }

    fun analyzePhotoAndOpen(bitmap: Bitmap, question: String) {
        _selectedModel.value = AiModelChoice.FAST_DRAFT
        _attachedBitmap.value = bitmap
        submitPrompt(question.ifBlank { "Analyze this image and highlight key details." })
    }

    suspend fun polishDraftQuick(draft: String, instruction: String): Result<String> {
        return try {
            val out = aiRepo.polishDraft(draft, instruction)
            if (out.isBlank()) Result.failure(IllegalStateException("Empty AI output"))
            else Result.success(out)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Draft polish failed", e)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "AiViewModel"

        fun provideFactory(): ViewModelProvider.Factory = viewModelFactory {
            initializer { AiViewModel(AiRepository()) }
        }
    }
}
