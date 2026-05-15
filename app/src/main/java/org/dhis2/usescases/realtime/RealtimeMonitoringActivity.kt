package org.dhis2.usescases.realtime

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import org.dhis2.mobile.realtime.ui.RealtimeMonitoringScreen
import org.dhis2.mobile.realtime.ui.RealtimeMonitoringViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

class RealtimeMonitoringActivity : ComponentActivity() {

    private val viewModel: RealtimeMonitoringViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                RealtimeMonitoringScreen(viewModel)
            }
        }
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, RealtimeMonitoringActivity::class.java)
    }
}
