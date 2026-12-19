package com.aicore.core.tool

enum class ToolRisk { LOW, MEDIUM, HIGH }

data class ToolManifest(
    val id: String,
    val name: String,
    val description: String,
    val risk: ToolRisk = ToolRisk.LOW,
    val requiresUserApproval: Boolean = false,
    val inputSchema: Map<String, String> = emptyMap()
)

data class ToolRequest(
    val toolId: String,
    val arguments: Map<String, String> = emptyMap(),
    val approvedByUser: Boolean = false
)

data class ToolResult(
    val toolId: String,
    val success: Boolean,
    val output: String,
    val error: String? = null
)

interface AiTool {
    val manifest: ToolManifest
    suspend fun execute(arguments: Map<String, String>): ToolResult
}
