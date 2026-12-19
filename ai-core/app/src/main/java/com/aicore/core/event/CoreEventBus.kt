package com.aicore.core.event

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Typed core events for diagnostics and observability. */
sealed interface CoreEvent {
    data class ProviderRegistered(val providerId: String) : CoreEvent
    data class ProviderSelected(val providerId: String, val policy: String) : CoreEvent
    data class ToolRegistered(val toolId: String) : CoreEvent
    data class ToolExecuted(val toolId: String, val success: Boolean, val message: String? = null) : CoreEvent
    data class Error(val source: String, val message: String) : CoreEvent
}

class CoreEventBus {
    private val _events = MutableSharedFlow<CoreEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<CoreEvent> = _events.asSharedFlow()

    fun publish(event: CoreEvent) {
        _events.tryEmit(event)
    }
}
