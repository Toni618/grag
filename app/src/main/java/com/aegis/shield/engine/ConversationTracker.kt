package com.aegis.shield.engine

/**
 * Remembers, in memory only, which warning signs showed up in the same chat during the last half hour.
 * One odd sentence is not proof; secrecy + photo request + gift in one chat is a pattern.
 */
object ConversationTracker {
    private const val WINDOW = 30 * 60_000L
    private val seen = HashMap<String, HashMap<String, Long>>()

    @Synchronized
    fun mark(app: String, cat: Category, stage: String) {
        val key = app + "|" + cat.name
        val m = seen.getOrPut(key) { HashMap() }
        m[stage] = System.currentTimeMillis()
        if (seen.size > 200) prune()
    }

    @Synchronized
    fun count(app: String, cat: Category): Int {
        val m = seen[app + "|" + cat.name] ?: return 0
        val now = System.currentTimeMillis()
        val it = m.entries.iterator()
        while (it.hasNext()) if (now - it.next().value > WINDOW) it.remove()
        return m.size
    }

    private fun prune() {
        val now = System.currentTimeMillis()
        val keys = ArrayList(seen.keys)
        for (k in keys) {
            val m = seen[k] ?: continue
            val it = m.entries.iterator()
            while (it.hasNext()) if (now - it.next().value > WINDOW) it.remove()
            if (m.isEmpty()) seen.remove(k)
        }
    }
}
