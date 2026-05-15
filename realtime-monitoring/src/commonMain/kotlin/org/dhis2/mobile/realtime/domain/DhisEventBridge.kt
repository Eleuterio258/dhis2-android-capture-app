package org.dhis2.mobile.realtime.domain

import kotlinx.coroutines.flow.Flow
import org.dhis2.mobile.realtime.model.RealtimeEvent

interface DhisEventBridge {
    fun start()
    fun stop()
    fun emissions(): Flow<RealtimeEvent>
}
