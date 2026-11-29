package com.example.data.repository

import android.graphics.Bitmap
import com.example.data.model.AiModelChoice
import com.example.ui.viewmodel.AiTurn
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout
import kotlin.math.max
import kotlin.math.roundToInt

class AiRepository {
    private val systemPrompt = content {
        text(
            "You are Simple Chat Intelligence, a concise, refined, helpful luxury concierge and writing assistant built into Simple Chat. " +
                "Respond clearly and warmly without unnecessary filler."
        )
    }

    private val standardModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelChoice.STANDARD.modelId,
            systemInstruction = systemPrompt,
        )
    }

    private val deepThinkModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelChoice.DEEP_THINK.modelId,
            systemInstruction = systemPrompt,
        )
    }

    private val fastDraftModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelChoice.FAST_DRAFT.modelId,
            systemInstruction = systemPrompt,
        )
    }

    private val imageModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelChoice.IMAGE_STUDIO.modelId,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            },
        )
    }

    private fun selectTextModel(choice: AiModelChoice): GenerativeModel = when (choice) {
        AiModelChoice.DEEP_THINK -> deepThinkModel
        AiModelChoice.FAST_DRAFT -> fastDraftModel
        else -> standardModel
    }

    fun streamPrompt(
        choice: AiModelChoice,
        prompt: String,
        attachedImage: Bitmap? = null,
        history: List<AiTurn> = emptyList(),
    ): Flow<String> {
        val model = selectTextModel(choice)
        val scaledImage = attachedImage?.let { scaleDownBitmap(it, 768) }
        val input = content("user") {
            if (scaledImage != null) image(scaledImage)
            text(prompt)
        }
        val chatHistory = buildChatHistory(history)
        val stream = if (chatHistory.isNotEmpty() && scaledImage == null) {
            model.startChat(history = chatHistory).sendMessageStream(input)
        } else {
            model.generateContentStream(input)
        }
        return stream.map { chunk -> chunk.text.orEmpty() }
    }

    suspend fun polishDraft(draft: String, instruction: String): String {
        val prompt = "Rewrite the following draft message ($instruction). Return ONLY the rewritten message text:\n\n$draft"
        return withTimeout(25_000L) {
            fastDraftModel.generateContent(prompt).text?.trim().orEmpty()
        }
    }

    suspend fun analyzeImage(bitmap: Bitmap, question: String): String {
        val scaled = scaleDownBitmap(bitmap, 768)
        return withTimeout(35_000L) {
            standardModel.generateContent(
                content {
                    image(scaled)
                    text(question.ifBlank { "Describe what is in this image concisely." })
                }
            ).text?.trim().orEmpty()
        }
    }

    suspend fun generateImage(prompt: String): Bitmap? {
        return withTimeout(60_000L) {
            val response = imageModel.generateContent(prompt)
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
        }
    }

    private fun buildChatHistory(turns: List<AiTurn>): List<Content> {
        val cleaned = turns
            .filter { it.text.isNotBlank() && it.generatedBitmap == null }
            .takeLast(12)
        if (cleaned.isEmpty()) return emptyList()
        val result = mutableListOf<Content>()
        for (turn in cleaned) {
            val role = if (turn.isUser) "user" else "model"
            // Ensure history begins with user role cleanly
            if (result.isEmpty() && role != "user") continue
            result += content(role = role) { text(turn.text) }
        }
        // startChat expects alternating history ending on model before sending next user turn
        if (result.isNotEmpty() && result.last().role == "user") {
            result.removeAt(result.lastIndex)
        }
        return result
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxEdge || longest <= 0) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
