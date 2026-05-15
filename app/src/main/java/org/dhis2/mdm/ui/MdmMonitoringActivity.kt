package org.dhis2.mdm.ui

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import org.dhis2.mdm.MdmDeviceAdminReceiver

/**
 * Tela de monitoramento/controle MDM acessível dentro do app.
 *
 * Para acessar de qualquer lugar do app:
 *   startActivity(MdmMonitoringActivity.getIntent(context))
 *
 * Para acessar via deep link interno:
 *   Intent("org.dhis2.mdm.action.MONITORING")
 */
class MdmMonitoringActivity : ComponentActivity() {

    private val viewModel: MdmMonitoringViewModel by viewModels()

    private val qrLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val payload = res.data?.getStringExtra(EXTRA_QR_PAYLOAD)
                ?: res.data?.getStringExtra("SCAN_RESULT") // fallback genérico
            if (!payload.isNullOrBlank()) viewModel.enrollFromQrJson(payload)
        }
    }

    private val adminLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface {
                    MdmMonitoringScreen(
                        viewModel = viewModel,
                        onBack = { finish() },
                        onScanQr = { launchQrScanner() },
                        onRequestDeviceAdmin = { requestDeviceAdmin() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun launchQrScanner() {
        // Tenta primeiro o ScanActivity do próprio app; cai pra Intent genérica
        // de QR (qualquer scanner instalado pode responder).
        val internalIntent = Intent().apply {
            setClassName(this@MdmMonitoringActivity, "org.dhis2.usescases.qrScanner.ScanActivity")
        }
        if (packageManager.resolveActivity(internalIntent, 0) != null) {
            qrLauncher.launch(internalIntent)
            return
        }
        val zxing = Intent("com.google.zxing.client.android.SCAN")
        if (packageManager.resolveActivity(zxing, 0) != null) {
            qrLauncher.launch(zxing)
        }
    }

    private fun requestDeviceAdmin() {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                MdmDeviceAdminReceiver.componentName(this@MdmMonitoringActivity)
            )
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Necessário para permitir bloqueio remoto, wipe e gestão de políticas pelo painel MDM."
            )
        }
        adminLauncher.launch(intent)
    }

    companion object {
        const val ACTION_OPEN = "org.dhis2.mdm.action.MONITORING"
        const val EXTRA_QR_PAYLOAD = "qr_payload"

        fun getIntent(context: Context): Intent =
            Intent(context, MdmMonitoringActivity::class.java)
    }
}
