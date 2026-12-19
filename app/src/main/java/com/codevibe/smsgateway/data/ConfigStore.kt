package com.codevibe.smsgateway.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Pairing details and settings. The whole file is encrypted with a key held in the Android Keystore. */
class ConfigStore(context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "gateway_config",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    var serverUrl: String?
        get() = prefs.getString("serverUrl", null)
        set(v) = prefs.edit().putString("serverUrl", v).apply()

    var deviceId: String?
        get() = prefs.getString("deviceId", null)
        set(v) = prefs.edit().putString("deviceId", v).apply()

    var deviceSecret: String?
        get() = prefs.getString("deviceSecret", null)
        set(v) = prefs.edit().putString("deviceSecret", v).apply()

    /** Subscription id of the SIM that sends, or -1 for the phone's default SIM. */
    var simSubscriptionId: Int
        get() = prefs.getInt("simSubscriptionId", -1)
        set(v) = prefs.edit().putInt("simSubscriptionId", v).apply()

    var heartbeatSeconds: Int
        get() = prefs.getInt("heartbeatSeconds", 60)
        set(v) = prefs.edit().putInt("heartbeatSeconds", v.coerceIn(15, 600)).apply()

    /** Maximum messages sent per [SEND_CAP_WINDOW_MS]. */
    var sendCap: Int
        get() = prefs.getInt("sendCap", 20)
        set(v) = prefs.edit().putInt("sendCap", v.coerceIn(1, 500)).apply()

    var tokenRegistered: Boolean
        get() = prefs.getBoolean("tokenRegistered", false)
        set(v) = prefs.edit().putBoolean("tokenRegistered", v).apply()

    val isPaired: Boolean
        get() = !serverUrl.isNullOrBlank() && !deviceId.isNullOrBlank() && !deviceSecret.isNullOrBlank()

    fun clear() = prefs.edit().clear().apply()

    companion object {
        const val SEND_CAP_WINDOW_MS = 30L * 60 * 1000
    }
}
