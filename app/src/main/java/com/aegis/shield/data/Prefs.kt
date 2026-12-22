package com.aegis.shield.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom

object Role {
    const val NONE = "none"
    const val CITIZEN = "citizen"
    const val PARENT = "parent"
    const val CHILD = "child"
}

/** Tiny in-process signal so the UI refreshes when a service logs a new event. */
object Bus {
    var tick by mutableIntStateOf(0)
}

data class GuardEvent(
    val time: Long,
    val who: String,
    val category: String,
    val detail: String,
    val app: String,
    val blocked: Boolean
) {
    fun encode(): String = listOf(
        time.toString(), who, category, detail, app, if (blocked) "1" else "0"
    ).joinToString(SEP) { it.replace(SEP, " ").replace("\n", " ") }

    companion object {
        const val SEP = "\u001F"
        fun decode(line: String): GuardEvent? {
            val p = line.split(SEP)
            if (p.size < 6) return null
            val t = p[0].toLongOrNull() ?: return null
            return GuardEvent(t, p[1], p[2], p[3], p[4], p[5] == "1")
        }
    }
}

class Prefs private constructor(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("vero_prefs", Context.MODE_PRIVATE)

    var role: String
        get() = sp.getString("role", Role.NONE) ?: Role.NONE
        set(v) { sp.edit().putString("role", v).apply() }

    var childName: String
        get() = sp.getString("childName", "") ?: ""
        set(v) { sp.edit().putString("childName", v).apply() }

    var parentPhone: String
        get() = sp.getString("parentPhone", "") ?: ""
        set(v) { sp.edit().putString("parentPhone", v).apply() }

    /** Child side: the one shared secret. */
    var pairSecret: String
        get() = sp.getString("pairSecret", "") ?: ""
        set(v) { sp.edit().putString("pairSecret", v).apply() }

    var childActive: Boolean
        get() = sp.getBoolean("childActive", false)
        set(v) { sp.edit().putBoolean("childActive", v).apply() }

    /** Child side: parent-code unlock window for settings (epoch millis). */
    var unlockUntil: Long
        get() = sp.getLong("unlockUntil", 0L)
        set(v) { sp.edit().putLong("unlockUntil", v).apply() }

    /** Parent side: one secret per child. */
    var secrets: Set<String>
        get() = sp.getStringSet("secrets", emptySet()) ?: emptySet()
        set(v) { sp.edit().putStringSet("secrets", HashSet(v)).apply() }

    // ---------------------------------------------------------------- parent PIN (child phone)

    val hasPin: Boolean get() = (sp.getString("pinHash", "") ?: "").isNotEmpty()

    private fun hashPin(pin: String, salt: String): String {
        var h = (salt + ":" + pin).toByteArray(Charsets.UTF_8)
        val md = MessageDigest.getInstance("SHA-256")
        repeat(4000) { h = md.digest(h) }
        return h.joinToString("") { "%02x".format(it) }
    }

    fun setPin(pin: String) {
        val salt = newSecret() + newSecret()
        sp.edit().putString("pinSalt", salt).putString("pinHash", hashPin(pin, salt))
            .putInt("pinFails", 0).putLong("pinLockUntil", 0L).apply()
    }

    /** 0 = wrong, 1 = right, 2 = locked for a while after too many wrong tries. */
    fun checkPin(pin: String): Int {
        val now = System.currentTimeMillis()
        if (now < sp.getLong("pinLockUntil", 0L)) return 2
        val salt = sp.getString("pinSalt", "") ?: ""
        val ok = hasPin && hashPin(pin.trim(), salt) == sp.getString("pinHash", "")
        if (ok) {
            sp.edit().putInt("pinFails", 0).apply()
            return 1
        }
        val fails = sp.getInt("pinFails", 0) + 1
        val e = sp.edit().putInt("pinFails", fails)
        if (fails >= 5) { e.putInt("pinFails", 0).putLong("pinLockUntil", now + 10 * 60_000L) }
        e.apply()
        return if (fails >= 5) 2 else 0
    }

    val pinLockedLeftMin: Int
        get() = (((sp.getLong("pinLockUntil", 0L) - System.currentTimeMillis()) / 60_000L) + 1).toInt().coerceAtLeast(0)

    // ---------------------------------------------------------------- SMS outbox (retry when there is no signal)

    fun enqueueSms(phone: String, text: String) {
        synchronized(this) {
            val cur = sp.getString("outbox", "") ?: ""
            val items = if (cur.isEmpty()) mutableListOf() else cur.split("\u001E").toMutableList()
            items.add(phone + "\u001F" + text)
            while (items.size > 40) items.removeAt(0)
            sp.edit().putString("outbox", items.joinToString("\u001E")).apply()
        }
    }

    fun takeOutbox(): List<Pair<String, String>> {
        synchronized(this) {
            val cur = sp.getString("outbox", "") ?: ""
            sp.edit().remove("outbox").apply()
            if (cur.isEmpty()) return emptyList()
            return cur.split("\u001E").mapNotNull {
                val i = it.indexOf('\u001F')
                if (i < 0) null else Pair(it.substring(0, i), it.substring(i + 1))
            }
        }
    }

    // ---------------------------------------------------------------- misc state

    var knownPkgs: Set<String>
        get() = sp.getStringSet("knownPkgs", emptySet()) ?: emptySet()
        set(v) { sp.edit().putStringSet("knownPkgs", HashSet(v)).apply() }

    var lastGuardOkAt: Long
        get() = sp.getLong("lastGuardOkAt", 0L)
        set(v) { sp.edit().putLong("lastGuardOkAt", v).apply() }

    var lastNagAt: Long
        get() = sp.getLong("lastNagAt", 0L)
        set(v) { sp.edit().putLong("lastNagAt", v).apply() }

    /** Parent side: last time any signed message arrived, per child name. */
    fun lastSeen(child: String): Long = sp.getLong("seen_" + child, 0L)
    fun markSeen(child: String, t: Long) { sp.edit().putLong("seen_" + child, t).apply() }

    fun addEvent(e: GuardEvent) {
        synchronized(this) {
            val cur = sp.getString("events", "") ?: ""
            val lines = if (cur.isEmpty()) mutableListOf() else cur.split("\n").toMutableList()
            lines.add(e.encode())
            while (lines.size > 300) lines.removeAt(0)
            sp.edit().putString("events", lines.joinToString("\n")).apply()
        }
        Bus.tick = Bus.tick + 1
    }

    fun events(): List<GuardEvent> {
        val cur = sp.getString("events", "") ?: ""
        if (cur.isEmpty()) return emptyList()
        return cur.split("\n").mapNotNull { GuardEvent.decode(it) }.reversed()
    }

    fun clearEvents() {
        sp.edit().remove("events").apply()
        Bus.tick = Bus.tick + 1
    }

    companion object {
        @Volatile private var inst: Prefs? = null

        fun get(ctx: Context): Prefs =
            inst ?: synchronized(this) { inst ?: Prefs(ctx).also { inst = it } }

        fun newSecret(): String {
            val chars = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
            val r = SecureRandom()
            return (1..8).map { chars[r.nextInt(chars.length)] }.joinToString("")
        }

        fun pretty(secret: String): String = secret.chunked(4).joinToString("-")

        fun normalizeCode(s: String): String = s.uppercase().filter { it.isLetterOrDigit() }
    }
}
