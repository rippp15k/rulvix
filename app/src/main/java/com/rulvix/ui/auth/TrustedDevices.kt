package com.rulvix.ui.auth

import android.content.Context

/**
 * Remembers which accounts already passed the second step (2FA) on THIS phone.
 *
 * 2FA is only asked on a device it has not seen for that account. On a known device the password
 * (and the profile PIN) is enough. The list lives in this app's private storage only, so a new
 * install, cleared app data or another phone is always treated as a new device.
 */
object TrustedDevices {
    private const val PREFS = "trusted_devices"
    private const val KEY_ACCOUNTS = "accounts"

    private fun norm(email: String) = email.trim().lowercase()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isTrusted(context: Context, email: String): Boolean =
        norm(email) in (prefs(context).getStringSet(KEY_ACCOUNTS, emptySet()) ?: emptySet())

    fun trust(context: Context, email: String) {
        if (email.isBlank()) return
        val p = prefs(context)
        val updated = (p.getStringSet(KEY_ACCOUNTS, emptySet()) ?: emptySet()) + norm(email)
        p.edit().putStringSet(KEY_ACCOUNTS, updated.toSet()).apply()
    }

    fun forget(context: Context, email: String) {
        val p = prefs(context)
        val updated = (p.getStringSet(KEY_ACCOUNTS, emptySet()) ?: emptySet()) - norm(email)
        p.edit().putStringSet(KEY_ACCOUNTS, updated.toSet()).apply()
    }
}
