package com.aicore.core.capability

/** Stable capability identifiers for routing and discovery. */
enum class CapabilityId {
    TEXT_GENERATION,
    TEXT_REASONING,
    VISION_INPUT,
    AUDIO_INPUT,
    AUDIO_OUTPUT,
    EMBEDDINGS,
    IMAGE_GENERATION,
    VIDEO_GENERATION,
    MODEL_DISCOVERY,
    TOOL_EXECUTION
}

data class CapabilityDeclaration(
    val id: CapabilityId,
    val supported: Boolean = true,
    val note: String? = null
)
