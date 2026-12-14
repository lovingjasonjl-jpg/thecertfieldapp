package com.example.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight process-wide tracker coordinating foreground UI state vs. background
 * ActiveOperationService execution so live GPS pushes and alerts don't duplicate
 * while the app is open, and pausing from the ongoing notification updates the UI toggle.
 */
object ActiveAppTracker {
    private val _isAppForeground = MutableStateFlow(true)
    val isAppForeground: StateFlow<Boolean> = _isAppForeground.asStateFlow()

    private val _stopRequestedFromNotification = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val stopRequestedFromNotification: SharedFlow<Unit> = _stopRequestedFromNotification.asSharedFlow()

    fun setForeground(foreground: Boolean) {
        _isAppForeground.value = foreground
    }

    fun notifyStopRequestedFromNotification() {
        _stopRequestedFromNotification.tryEmit(Unit)
    }
}
