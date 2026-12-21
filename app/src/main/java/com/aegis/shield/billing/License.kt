package com.aegis.shield.billing

import android.content.Context
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max

enum class LicenseKind { TRIAL, PAID, EXPIRED }

data class LicenseStatus(val kind: LicenseKind, val daysLeft: Int)

/**
 * One free month, then a paid month at a time (bought through Myket).
 * Stored locally with an HMAC; the clock cannot be turned back; purchase tokens cannot be replayed.
 */
object License {
    private const val SALT = "grag-lic-v1-7Qm2xVd9" // legacy signature key; retained for migration only
    private const val KEY_ALIAS = "grag_license_hmac_v2"
    private val DAY = TimeUnit.DAYS.toMillis(1)

    private data class St(val trialStart: Long, val paidUntil: Long, val lastSeen: Long, val valid: Boolean)

    @Volatile private var cache: LicenseStatus? = null
    @Volatile private var cacheAt = 0L

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("grag_lic", Context.MODE_PRIVATE)

    private fun legacyMac(ctx: Context, a: Long, b: Long, c: Long): String {
        val id = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "x"
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec((SALT + id + ctx.packageName).toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return m.doFinal("$a|$b|$c".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    /** The v2 integrity key is generated and retained by Android Keystore, not stored in app code. */
    private fun deviceSecret(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            ).setDigests(KeyProperties.DIGEST_SHA256).build()
        )
        return generator.generateKey()
    }

    private fun mac(ctx: Context, a: Long, b: Long, c: Long): String {
        return try {
            val m = Mac.getInstance("HmacSHA256")
            m.init(deviceSecret())
            m.doFinal("$a|$b|$c".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            // Compatibility fallback for devices where Android Keystore HMAC is unavailable.
            legacyMac(ctx, a, b, c)
        }
    }

    private fun load(ctx: Context): St {
        val s = sp(ctx)
        val m = s.getString("m", null)
        if (m == null) {
            val now = System.currentTimeMillis()
            save(ctx, St(now, 0L, now, true))
            return St(now, 0L, now, true)
        }
        val ts = s.getLong("ts", 0L)
        val pu = s.getLong("pu", 0L)
        val ls = s.getLong("ls", 0L)
        val current = St(ts, pu, ls, true)
        if (mac(ctx, ts, pu, ls) == m) return current
        // Migrate legitimate v1 installations without resetting their trial or paid time.
        if (legacyMac(ctx, ts, pu, ls) == m) {
            save(ctx, current)
            return current
        }
        return St(1L, 0L, ls, false) // signature mismatch: treat as expired
    }

    private fun save(ctx: Context, st: St) {
        sp(ctx).edit()
            .putLong("ts", st.trialStart).putLong("pu", st.paidUntil).putLong("ls", st.lastSeen)
            .putString("m", mac(ctx, st.trialStart, st.paidUntil, st.lastSeen))
            .apply()
    }

    private fun nowOf(st: St): Long = max(System.currentTimeMillis(), st.lastSeen)

    fun status(ctx: Context): LicenseStatus {
        val t = System.currentTimeMillis()
        val c = cache
        if (c != null && t - cacheAt < 30_000L) return c
        val st = load(ctx)
        val now = nowOf(st)
        if (st.valid && now != st.lastSeen) save(ctx, st.copy(lastSeen = now))
        val trialEnd = st.trialStart + LicenseConfig.TRIAL_DAYS * DAY
        val r = when {
            st.paidUntil > now -> LicenseStatus(LicenseKind.PAID, days(st.paidUntil - now))
            trialEnd > now -> LicenseStatus(LicenseKind.TRIAL, days(trialEnd - now))
            else -> LicenseStatus(LicenseKind.EXPIRED, 0)
        }
        cache = r
        cacheAt = t
        return r
    }

    private fun days(ms: Long): Int = ((ms + DAY - 1) / DAY).toInt()

    fun active(ctx: Context): Boolean = status(ctx).kind != LicenseKind.EXPIRED

    /** Adds one paid period, counted after whatever time is left. */
    fun extend(ctx: Context) {
        val st = load(ctx)
        val now = nowOf(st)
        val trialEnd = st.trialStart + LicenseConfig.TRIAL_DAYS * DAY
        val base = max(max(st.paidUntil, trialEnd), now)
        save(ctx, St(st.trialStart, base + LicenseConfig.PERIOD_DAYS * DAY, now, true))
        cache = null
    }

    /** True the first time a purchase token is seen. */
    fun claimToken(ctx: Context, token: String): Boolean {
        val s = sp(ctx)
        val set = HashSet(s.getStringSet("tokens", emptySet()) ?: emptySet())
        if (!set.add(token)) return false
        s.edit().putStringSet("tokens", set).apply()
        return true
    }
}
