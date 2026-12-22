package com.aegis.shield.billing

import android.content.Context
import android.provider.Settings
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max

enum class LicenseKind { TRIAL, PAID, EXPIRED }

data class LicenseStatus(val kind: LicenseKind, val daysLeft: Int)

/**
 * One free month for everyone, then a paid month or three months at a time (bought through Myket).
 * Stored locally with an HMAC; the clock cannot be turned back; purchase tokens cannot be replayed.
 */
object License {
    private const val SALT = "grag-lic-v1-7Qm2xVd9"
    private val DAY = TimeUnit.DAYS.toMillis(1)

    private data class St(val trialStart: Long, val paidUntil: Long, val lastSeen: Long, val valid: Boolean)

    @Volatile private var cache: LicenseStatus? = null
    @Volatile private var cacheAt = 0L

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("grag_lic", Context.MODE_PRIVATE)

    private fun mac(ctx: Context, a: Long, b: Long, c: Long): String {
        val id = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "x"
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec((SALT + id + ctx.packageName).toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return m.doFinal("$a|$b|$c".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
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
        if (mac(ctx, ts, pu, ls) != m) return St(1L, 0L, ls, false)   // tampered: counts as expired
        return St(ts, pu, ls, true)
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

    /** Adds a paid period of the given number of days, counted after whatever time is left. */
    fun extend(ctx: Context, days: Int) {
        val st = load(ctx)
        val now = nowOf(st)
        val trialEnd = st.trialStart + LicenseConfig.TRIAL_DAYS * DAY
        val base = max(max(st.paidUntil, trialEnd), now)
        save(ctx, St(st.trialStart, base + days * DAY, now, true))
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
