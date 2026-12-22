package com.aegis.shield.billing

/**
 * Fill RSA_KEY from the Myket developer panel (Services and APIs), then run ./setup_myket.sh.
 * Create two in-app products (consumable) in the Myket panel:
 *   grag_month   : 60,000 toman  (one month)
 *   grag_3month  : 150,000 toman (three months)
 * The prices are set in the Myket panel; the numbers below are only shown until Myket answers.
 */
object LicenseConfig {
    const val RSA_KEY = "REPLACE_WITH_MYKET_RSA_KEY"
    const val SKU_MONTH = "grag_month"
    const val SKU_3MONTH = "grag_3month"
    const val TRIAL_DAYS = 30
    const val DAYS_MONTH = 30
    const val DAYS_3MONTH = 90
    const val FALLBACK_MONTH = 60_000L
    const val FALLBACK_3MONTH = 150_000L

    fun daysFor(sku: String): Int = when (sku) {
        SKU_MONTH -> DAYS_MONTH
        SKU_3MONTH -> DAYS_3MONTH
        else -> 0
    }
}
