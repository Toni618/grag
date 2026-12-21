package com.aegis.shield.billing

import com.aegis.shield.BuildConfig

/**
 * Myket one-month renewable in-app item. Set its price to 250,000 Toman in the
 * Myket developer panel. The app reads the actual localized price from Myket;
 * the amount cannot be configured remotely from this source code.
 * This is a user-renewed 30-day purchase (inapp/consumable), not auto-renewing billing.
 */
object LicenseConfig {
    val RSA_KEY: String = BuildConfig.MYKET_RSA_KEY
    const val SKU = "grag_month"
    const val TRIAL_DAYS = 30
    const val PERIOD_DAYS = 30
}
