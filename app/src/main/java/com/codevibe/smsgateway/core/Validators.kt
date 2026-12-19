package com.codevibe.smsgateway.core

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object Validators {
    private val E164 = Regex("^\\+[1-9]\\d{6,14}$")

    fun isE164(number: String) = E164.matches(number)

    /** Last 4 digits only; padded with '-' when there are fewer. */
    fun last4(number: String) = number.filter { it.isDigit() }.takeLast(4).padStart(4, '-')

    fun mask(last4: String) = "•••• $last4"

    /** Returns the server address with a trailing slash, or null unless it is a valid https:// URL. */
    fun normalizeServerUrl(raw: String): String? {
        val t = raw.trim()
        if (!t.startsWith("https://", ignoreCase = true)) return null
        t.toHttpUrlOrNull() ?: return null
        return if (t.endsWith("/")) t else "$t/"
    }
}
