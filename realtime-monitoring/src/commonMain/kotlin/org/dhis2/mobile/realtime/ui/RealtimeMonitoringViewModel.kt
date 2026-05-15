package org.dhis2.mobile.realtime.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import org.dhis2.mobile.realtime.domain.RealtimeMonitoringController
import org.dhis2.mobile.realtime.model.MonitoringSnapshot
import org.dhis2.mobile.realtime.model.RealtimeEvent
import org.dhis2.mobile.realtime.model.TriggeredAlert

class RealtimeMonitoringViewModel(
    private val controller: RealtimeMonitoringController,
) : ViewModel() {

    val snapshot: StateFlow<MonitoringSnapshot> = controller.snapshot

    val recentEvents: StateFlow<List<RealtimeEvent>> = controller.recentEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val activeAlerts: StateFlow<List<TriggeredAlert>> = controller.activeAlerts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    init {
        controller.start()
    }

    override fun onCleared() {
        controller.stop()
        super.onCleared()
    }
}
