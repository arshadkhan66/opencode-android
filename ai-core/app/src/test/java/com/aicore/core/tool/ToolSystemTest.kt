package com.aicore.core.tool

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolSystemTest {

    @Test
    fun calculatorTool_evaluatesExpression() = runTest {
        val registry = ToolRegistry(listOf(CalculatorTool()))
        val executor = ToolExecutor(registry)
        val result = executor.execute(ToolRequest("calculator", mapOf("expression" to "(2+3)*4")))
        assertTrue(result.success)
        assertEquals("20.0", result.output)
    }

    @Test
    fun toolExecutor_rejectsMissingArgs() = runTest {
        val registry = ToolRegistry(listOf(CalculatorTool()))
        val executor = ToolExecutor(registry)
        val result = executor.execute(ToolRequest("calculator"))
        assertFalse(result.success)
        assertTrue(result.error!!.contains("Missing required arguments"))
    }

    @Test
    fun toolExecutor_requiresApproval() = runTest {
        val tool = object : AiTool {
            override val manifest = ToolManifest(
                id = "danger",
                name = "Danger",
                description = "test",
                risk = ToolRisk.HIGH,
                requiresUserApproval = true
            )
            override suspend fun execute(arguments: Map<String, String>): ToolResult = ToolResult("danger", true, "ok")
        }
        val registry = ToolRegistry(listOf(tool))
        val executor = ToolExecutor(registry)
        val denied = executor.execute(ToolRequest("danger", approvedByUser = false))
        assertFalse(denied.success)
        val allowed = executor.execute(ToolRequest("danger", approvedByUser = true))
        assertTrue(allowed.success)
    }

    @Test
    fun registry_registersNewToolWithoutCoreChange() = runTest {
        val registry = ToolRegistry(listOf(CalculatorTool()))
        registry.register(CurrentTimeTool())
        val ids = registry.list().map { it.id }
        assertTrue(ids.contains("calculator"))
        assertTrue(ids.contains("current_time"))
    }
}
