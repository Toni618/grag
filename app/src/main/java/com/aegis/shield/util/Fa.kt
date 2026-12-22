package com.aegis.shield.util

import java.util.Calendar

/** Persian digits and the Solar Hijri (Jalali) calendar. */
object Fa {
    private val MONTHS = arrayOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    fun digits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(if (c in '0'..'9') '۰' + (c - '0') else c)
        return sb.toString()
    }

    /** Persian and Arabic digits to ASCII. */
    fun latin(s: String): String = buildString {
        for (c in s) append(when (c) { in '۰'..'۹' -> '0' + (c - '۰'); in '٠'..'٩' -> '0' + (c - '٠'); else -> c })
    }

    fun num(n: Int): String = digits(n.toString())
    fun num(n: Long): String = digits(n.toString())

    private fun two(n: Int): String = if (n < 10) "0$n" else n.toString()

    /** Returns year, month, day in the Jalali calendar. */
    fun toJalali(gy: Int, gm: Int, gd: Int): IntArray {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + days / 31
            jd = 1 + days % 31
        } else {
            jm = 7 + (days - 186) / 30
            jd = 1 + (days - 186) % 30
        }
        return intArrayOf(jy, jm, jd)
    }

    fun time(ms: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        return digits(two(c.get(Calendar.HOUR_OF_DAY)) + ":" + two(c.get(Calendar.MINUTE)))
    }

    /** Example: ۲۹ آذر، ۲۰:۱۴ */
    fun dateTime(ms: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        val j = toJalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        return digits(j[2].toString()) + " " + MONTHS[j[1] - 1] + "، " + time(ms)
    }

    /** Example: ۱۴۰۵/۰۹/۲۹ */
    fun date(ms: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        val j = toJalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        return digits(j[0].toString() + "/" + two(j[1]) + "/" + two(j[2]))
    }

    fun toman(n: Long): String {
        val s = n.toString()
        val sb = StringBuilder()
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append('٬')
            sb.append(s[i])
        }
        return digits(sb.toString())
    }
}
