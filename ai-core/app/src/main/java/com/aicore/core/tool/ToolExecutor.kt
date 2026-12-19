package com.aicore.core.tool

import com.aicore.core.event.CoreEvent
import com.aicore.core.event.CoreEventBus

class ToolExecutor(
    private val registry: ToolRegistry,
    private val eventBus: CoreEventBus? = null
) {
    suspend fun execute(request: ToolRequest): ToolResult {
        val tool = registry.get(request.toolId)
            ?: return ToolResult(request.toolId, false, "", "Tool not found: ${request.toolId}")

        val manifest = tool.manifest
        val missing = manifest.inputSchema.keys.filter { key -> request.arguments[key].isNullOrBlank() }
        if (missing.isNotEmpty()) {
            return ToolResult(request.toolId, false, "", "Missing required arguments: ${missing.joinToString(", ")}")
        }

        if (manifest.requiresUserApproval && !request.approvedByUser) {
            return ToolResult(request.toolId, false, "", "User approval required for ${manifest.name}.")
        }

        return try {
            val result = tool.execute(request.arguments)
            eventBus?.publish(CoreEvent.ToolExecuted(request.toolId, result.success, result.error ?: result.output.take(80)))
            result
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val result = ToolResult(request.toolId, false, "", e.message ?: "Tool execution failed.")
            eventBus?.publish(CoreEvent.ToolExecuted(request.toolId, false, result.error))
            result
        }
    }
}
