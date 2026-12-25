package com.example.data

import com.example.network.InferenceResult

/** Capabilities are evidence-backed runtime facts, not curated catalog hints. */
enum class ModelCapability(val displayName: String) {
    CHAT("Text chat"),
    VISION("Image input"),
    STREAMING("Streaming"),
    TOOL_CALLING("Tool calling"),
    STRUCTURED_OUTPUT("Structured JSON"),
    EMBEDDINGS("Embeddings")
}

enum class CapabilityState {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN,
    NOT_TESTED
}

/** Identity prevents evidence from leaking across endpoints or model selections. */
data class ModelIdentity(
    val endpointId: Long,
    val provider: String,
    val baseUrl: String,
    val model: String
) {
    companion object {
        fun from(endpoint: ApiEndpointEntity, model: String): ModelIdentity = ModelIdentity(
            endpointId = endpoint.id,
            provider = endpoint.provider.trim().lowercase(),
            baseUrl = endpoint.baseUrl.trim().trimEnd('/'),
            model = model.trim()
        )
    }
}

data class CapabilityEvidence(
    val capability: ModelCapability,
    val state: CapabilityState,
    val testedAt: Long,
    /** Safe, concise evidence summary. Never contains API keys, prompts, or model output. */
    val summary: String
)

data class CapabilitySnapshot(
    val identity: ModelIdentity,
    val evidence: Map<ModelCapability, CapabilityEvidence>
)

object CapabilityEvidencePolicy {
    fun empty(identity: ModelIdentity): CapabilitySnapshot {
        val evidence = ModelCapability.values().associateWith { capability ->
            CapabilityEvidence(
                capability = capability,
                state = CapabilityState.NOT_TESTED,
                testedAt = 0L,
                summary = "No capability-specific test has been run."
            )
        }
        return CapabilitySnapshot(identity, evidence)
    }

    /** A normal chat request proves only text chat, never vision/tools/streaming/etc. */
    fun afterChatTest(
        identity: ModelIdentity,
        result: InferenceResult,
        testedAt: Long
    ): CapabilitySnapshot {
        val snapshot = empty(identity)
        val chatState = when {
            result.success -> CapabilityState.SUPPORTED
            result.capabilityState == "UNSUPPORTED" && result.errorCode == "UNSUPPORTED" ->
                CapabilityState.UNSUPPORTED
            result.capabilityState == "NOT_TESTED" -> CapabilityState.NOT_TESTED
            else -> CapabilityState.UNKNOWN
        }
        val summary = when (chatState) {
            CapabilityState.SUPPORTED -> "A valid, non-empty model response was received."
            CapabilityState.UNSUPPORTED -> "The provider explicitly reported this operation as unsupported."
            CapabilityState.NOT_TESTED -> "The request was not sent; no capability evidence was collected."
            CapabilityState.UNKNOWN -> "The request did not provide capability-specific evidence."
        }
        return snapshot.copy(
            evidence = snapshot.evidence + (
                ModelCapability.CHAT to CapabilityEvidence(
                    capability = ModelCapability.CHAT,
                    state = chatState,
                    testedAt = if (chatState == CapabilityState.NOT_TESTED) 0L else testedAt,
                    summary = summary
                )
            )
        )
    }
}
