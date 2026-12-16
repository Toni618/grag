package com.aegis.shield.billing

/**
 * Fill these two values from the Myket developer panel, then run ./setup_myket.sh
 *  - RSA_KEY: the application's RSA public key (base64, from "Services and APIs")
 *  - SKU: the id of the monthly in-app product (consumable) you created
 */
object LicenseConfig {
    const val RSA_KEY = "REPLACE_WITH_MYKET_RSA_KEY"
    const val SKU = "grag_month"
    const val TRIAL_DAYS = 30
    const val PERIOD_DAYS = 30
}
