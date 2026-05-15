package org.dhis2.mdm

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * DeviceAdminReceiver para o módulo MDM. Permite que o app:
 *   - bloqueie o dispositivo (lockNow)
 *   - force redefinição de senha
 *   - apague dados do dispositivo (wipeData) — só se o usuário ativou o admin
 *
 * O usuário precisa ativar manualmente em "Configurações → Segurança → Administradores
 * do dispositivo", a menos que o app seja provisionado como Device Owner via QR/NFC.
 */
class MdmDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Log.i(TAG, "MDM device admin habilitado")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return "Desativar o admin MDM impedirá o gerenciamento remoto deste dispositivo."
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Log.w(TAG, "MDM device admin desabilitado pelo usuário")
    }

    companion object {
        private const val TAG = "MdmDeviceAdmin"

        fun componentName(context: Context): ComponentName =
            ComponentName(context, MdmDeviceAdminReceiver::class.java)
    }
}
