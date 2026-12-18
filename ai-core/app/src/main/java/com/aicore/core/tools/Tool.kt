package com.aicore.core.tools

/**
 * Tool contract for actions the AI orchestrator can invoke.
 *
 * Designed to support future tool integrations (image generation, BRIA background removal,
 * voice isolation, 3D generation, etc.) behind a stable interface.
 */
interface Tool {
    val id: String
    val name: String
    val description: String
    val category: ToolCategory
    val requiresExplicitApproval: Boolean
}

enum class ToolCategory {
    SYSTEM,
    MEDIA_IMAGE,
    MEDIA_VIDEO,
    MEDIA_AUDIO,
    MEDIA_3D,
    NETWORK,
    STORAGE,
    CUSTOM
}
