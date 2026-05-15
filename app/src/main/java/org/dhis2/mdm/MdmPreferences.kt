package org.dhis2.mdm

import android.content.Context
import android.content.SharedPreferences

class MdmPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var mdmUrl: String?
        get() = prefs.getString(KEY_MDM_URL, null)
        set(value) = prefs.edit().putString(KEY_MDM_URL, value).apply()

    var accessToken: String?
        get() = prefs.getString(KEY_ACCESS_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_ACCESS_TOKEN, value).apply()

    var deviceId: String?
        get() = prefs.getString(KEY_DEVICE_ID, null)
        set(value) = prefs.edit().putString(KEY_DEVICE_ID, value).apply()

    var enrollmentToken: String?
        get() = prefs.getString(KEY_ENROLLMENT_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_ENROLLMENT_TOKEN, value).apply()

    var kioskEnabled: Boolean
        get() = prefs.getBoolean(KEY_KIOSK_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_KIOSK_ENABLED, value).apply()

    var dhis2ServerUrl: String?
        get() = prefs.getString(KEY_DHIS2_URL, null)
        set(value) = prefs.edit().putString(KEY_DHIS2_URL, value).apply()

    var syncIntervalMinutes: Int
        get() = prefs.getInt(KEY_SYNC_INTERVAL, 15)
        set(value) = prefs.edit().putInt(KEY_SYNC_INTERVAL, value).apply()

    var lastHeartbeatAt: Long
        get() = prefs.getLong(KEY_LAST_HEARTBEAT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_HEARTBEAT, value).apply()

    var lastHeartbeatStatus: String?
        get() = prefs.getString(KEY_LAST_HEARTBEAT_STATUS, null)
        set(value) = prefs.edit().putString(KEY_LAST_HEARTBEAT_STATUS, value).apply()

    var lastCommandsHandled: Int
        get() = prefs.getInt(KEY_LAST_CMDS_HANDLED, 0)
        set(value) = prefs.edit().putInt(KEY_LAST_CMDS_HANDLED, value).apply()

    val isEnrolled: Boolean
        get() = !accessToken.isNullOrBlank() && !mdmUrl.isNullOrBlank()

    fun clearEnrollment() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_ENROLLMENT_TOKEN)
            .remove(KEY_KIOSK_ENABLED)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "dhis2_mdm_prefs"
        private const val KEY_MDM_URL = "mdm_url"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_ENROLLMENT_TOKEN = "enrollment_token"
        private const val KEY_KIOSK_ENABLED = "kiosk_enabled"
        private const val KEY_DHIS2_URL = "dhis2_url"
        private const val KEY_SYNC_INTERVAL = "sync_interval_min"
        private const val KEY_LAST_HEARTBEAT = "last_heartbeat_at"
        private const val KEY_LAST_HEARTBEAT_STATUS = "last_heartbeat_status"
        private const val KEY_LAST_CMDS_HANDLED = "last_cmds_handled"
    }
}
