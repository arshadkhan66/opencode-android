package com.aicore.core.tool

class ToolRegistry(tools: List<AiTool> = emptyList()) {
    private val byId = linkedMapOf<String, AiTool>().also { map ->
        tools.forEach { map[it.manifest.id] = it }
    }

    @Synchronized
    fun register(tool: AiTool) {
        require(tool.manifest.id.isNotBlank()) { "Tool id cannot be blank" }
        byId[tool.manifest.id] = tool
    }

    @Synchronized
    fun get(id: String): AiTool? = byId[id]

    @Synchronized
    fun list(): List<ToolManifest> = byId.values.map { it.manifest }
}
