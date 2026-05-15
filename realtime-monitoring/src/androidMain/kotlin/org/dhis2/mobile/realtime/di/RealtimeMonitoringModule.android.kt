package org.dhis2.mobile.realtime.di

import org.dhis2.mobile.realtime.data.InMemoryRealtimeRepository
import org.dhis2.mobile.realtime.data.RealtimeClient
import org.dhis2.mobile.realtime.data.RealtimeRepository
import org.dhis2.mobile.realtime.data.SocketIORealtimeClient
import org.dhis2.mobile.realtime.domain.AlertEngine
import org.dhis2.mobile.realtime.domain.AndroidAlertNotifier
import org.dhis2.mobile.realtime.domain.AndroidDhisEventBridge
import org.dhis2.mobile.realtime.domain.AuthenticationHandler
import org.dhis2.mobile.realtime.domain.DhisAuthenticationHandler
import org.dhis2.mobile.realtime.domain.DhisEventBridge
import org.dhis2.mobile.realtime.domain.MetricsCollector
import org.dhis2.mobile.realtime.domain.RealtimeMonitoringController
import org.dhis2.mobile.realtime.ui.RealtimeMonitoringViewModel
import org.koin.androidx.viewmodel.dsl.viewModelOf
import org.koin.dsl.module

actual val realtimeMonitoringModule =
    module {
        single<RealtimeRepository> { InMemoryRealtimeRepository() }

        single<RealtimeClient> { SocketIORealtimeClient() }

        single<DhisEventBridge> { AndroidDhisEventBridge(d2 = get()) }

        single<AuthenticationHandler> {
            DhisAuthenticationHandler(d2 = get(), config = get())
        }

        single { AlertEngine() }
        single { MetricsCollector() }
        single { AndroidAlertNotifier(context = get()) }

        single {
            val notifier = get<AndroidAlertNotifier>()
            RealtimeMonitoringController(
                client = get(),
                bridge = get(),
                repository = get(),
                alerts = get(),
                metrics = get(),
                auth = get(),
                onAlertTriggered = { triggered -> notifier.notify(triggered) },
            )
        }

        viewModelOf(::RealtimeMonitoringViewModel)
    }
