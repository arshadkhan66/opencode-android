package com.aicore.core.permissions

/**
 * Central permission/approval gate for sensitive operations.
 *
 * Sensitive tool actions must be explicitly checked before execution.
 * Real policy storage and UI prompts are added in later phases.
 */
interface PermissionManager {
    fun evaluate(request: PermissionRequest): PermissionDecision
}

data class PermissionRequest(
    val actionId: String,
    val reason: String,
    val sensitivity: Sensitivity = Sensitivity.NORMAL
)

enum class Sensitivity {
    NORMAL,
    SENSITIVE,
    CRITICAL
}

enum class PermissionDecision {
    ALLOW,
    DENY,
    REQUIRE_APPROVAL
}
