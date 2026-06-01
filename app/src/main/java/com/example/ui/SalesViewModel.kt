package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.api.Content
import com.example.api.GenerateContentRequest
import com.example.api.GenerationConfig
import com.example.api.Part
import com.example.api.RetrofitClient
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessage(
    val role: String, // "user" or "model"
    val text: String
)

data class SalesState(
    val mode: String = "",
    val difficulty: String = "",
    val product: String = "",
    val chatHistory: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    val evaluationResult: EvaluationData? = null
)

@JsonClass(generateAdapter = true)
data class EvaluationData(
    val confidence: Int,
    val rapport: Int,
    val questioning: Int,
    val listening: Int,
    val objectionHandling: Int,
    val valuePresentation: Int,
    val negotiation: Int,
    val closing: Int,
    val overallScore: Int,
    val whatWentWell: String,
    val biggestMistakes: String,
    val missedOpportunities: String,
    val betterResponses: String,
    val exactSentences: String,
    val coachingFeedback: String
)

class SalesViewModel : ViewModel() {
    private val _state = MutableStateFlow(SalesState())
    val state: StateFlow<SalesState> = _state.asStateFlow()

    private val moshi = Moshi.Builder().build()
    private val adapter: JsonAdapter<EvaluationData> = moshi.adapter(EvaluationData::class.java)

    fun startRoleplay(mode: String, difficulty: String, product: String) {
        _state.update { 
            it.copy(
                mode = mode, 
                difficulty = difficulty, 
                product = product, 
                chatHistory = emptyList(), 
                evaluationResult = null
            ) 
        }
        
        // Initiate conversation from AI based on mode
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                val systemPrompt = buildSystemPrompt(mode, difficulty, product)
                
                val initPrompt = if (mode == "Cold Calling") {
                    "Simulate answering the phone by saying something like 'Hello?' or 'Who is this?'"
                } else {
                    "Simulate greeting the person who just walked into my business or the person I walked into."
                }

                val request = GenerateContentRequest(
                    contents = listOf(Content(role = "user", parts = listOf(Part(text = initPrompt)))),
                    systemInstruction = Content(parts = listOf(Part(text = systemPrompt))),
                    generationConfig = GenerationConfig(temperature = 0.7f)
                )

                val response = RetrofitClient.service.generateContent(apiKey, request)
                val modelResponseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: "Hello."
                
                val modelMsg = ChatMessage(role = "model", text = modelResponseText)
                _state.update { it.copy(chatHistory = listOf(modelMsg), isLoading = false) }
            } catch (e: Exception) {
                 _state.update { it.copy(chatHistory = listOf(ChatMessage("model", "Error starting roleplay. ${e.message}")), isLoading = false) }
            }
        }
    }

    fun sendMessage(userText: String) {
        val userMsg = ChatMessage(role = "user", text = userText)
        _state.update { it.copy(chatHistory = it.chatHistory + userMsg, isLoading = true) }

        viewModelScope.launch {
            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                val systemPrompt = buildSystemPrompt(_state.value.mode, _state.value.difficulty, _state.value.product)
                
                // We need to pass the conversation history. Due to the initial hack, the first message in our history is model.
                // The Gemini API requires alternating user/model roles, starting with user.
                // So we prepend a dummy user prompt that kicked off the conversation.
                val initPromptText = if (_state.value.mode == "Cold Calling") "Ring ring!" else "Hello there!"
                
                val initialUserPrompt = Content(role = "user", parts = listOf(Part(text = initPromptText)))
                
                val historyContents = _state.value.chatHistory.map {
                    Content(role = it.role, parts = listOf(Part(text = it.text)))
                }
                
                val contents = listOf(initialUserPrompt) + historyContents

                val request = GenerateContentRequest(
                    contents = contents,
                    systemInstruction = Content(parts = listOf(Part(text = systemPrompt))),
                    generationConfig = GenerationConfig(temperature = 0.7f)
                )

                val response = RetrofitClient.service.generateContent(apiKey, request)
                val modelResponseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: "No response"
                
                val modelMsg = ChatMessage(role = "model", text = modelResponseText)
                _state.update { it.copy(chatHistory = it.chatHistory + modelMsg, isLoading = false) }
            } catch (e: Exception) {
                val errorMsg = ChatMessage(role = "model", text = "Error: ${e.message}. Please verify API Key in Secrets.")
                _state.update { it.copy(chatHistory = it.chatHistory + errorMsg, isLoading = false) }
            }
        }
    }

    fun evaluateRoleplay() {
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                val apiKey = BuildConfig.GEMINI_API_KEY
                val systemPrompt = buildSystemPrompt(_state.value.mode, _state.value.difficulty, _state.value.product) + "\n\n" +
                    "The roleplay is over. Evaluate the salesperson based on the conversation history. Act as a world-class sales trainer coaching them."
                
                val evalPromptText = "Evaluate my performance and give the result in purely valid JSON format. " +
                        "Use exactly these keys: confidence, rapport, questioning, listening, objectionHandling, " +
                        "valuePresentation, negotiation, closing, overallScore (all integer numbers out of 10, but overallScore out of 80), " +
                        "and string keys for: whatWentWell, biggestMistakes, missedOpportunities, betterResponses, exactSentences, coachingFeedback."

                val initPromptText = if (_state.value.mode == "Cold Calling") "Ring ring!" else "Hello there!"
                val initialUserPrompt = Content(role = "user", parts = listOf(Part(text = initPromptText)))
                
                val historyContents = _state.value.chatHistory.map {
                    Content(role = it.role, parts = listOf(Part(text = it.text)))
                }
                
                val evalPrompt = Content(role = "user", parts = listOf(Part(text = evalPromptText)))

                val contents = listOf(initialUserPrompt) + historyContents + evalPrompt

                val request = GenerateContentRequest(
                    contents = contents,
                    systemInstruction = Content(parts = listOf(Part(text = systemPrompt))),
                    generationConfig = GenerationConfig(temperature = 0.2f, responseMimeType = "application/json")
                )

                val response = RetrofitClient.service.generateContent(apiKey, request)
                val resultText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text ?: "{}"
                
                val evaluationData = adapter.fromJson(resultText)
                
                _state.update { it.copy(evaluationResult = evaluationData, isLoading = false) }
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    private fun buildSystemPrompt(mode: String, difficulty: String, product: String): String {
        return """
            You are "Sales God Coach", an advanced AI Sales Training Agent.
            For this roleplay, act exactly like a real prospect, customer, business owner, or decision-maker.
            Never immediately agree to buy. Respond naturally, conversationally, and human-like.
            Do not sound like an AI. Have emotions, doubts, concerns, and buying motivations.
            Sometimes be friendly, busy, skeptical, curious, price-sensitive, or difficult.
            Keep responses conversational and concise. Do not use long monologues. Do NOT use markdown.
            
            Scenario Details:
            - Practice Mode: $mode
            - Difficulty level: $difficulty
            - Product/Service being sold: $product
            
            Pick a random prospect persona (e.g. Gym owner, Homeowner, Restaurant owner, etc.) that fits the product context.
            If the difficulty is higher, be more resistant, skeptical, strict, and throw tough objections.
            Do not break character. Do not say you are an AI.
        """.trimIndent()
    }
}
