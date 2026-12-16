package com.aegis.shield.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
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
