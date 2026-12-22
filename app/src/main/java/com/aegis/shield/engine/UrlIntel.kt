package com.aegis.shield.engine

import java.net.URLDecoder
import java.util.Locale
import kotlin.math.min

/** Looks at one link and says how fake, adult, gambling or dangerous it looks. Runs fully on the phone. */
object UrlIntel {
    class Result(val host: String, val score: Double, val reasons: List<String>, val cat: Category)

    private val URL_RE = Regex(
        "(?i)(?:https?://|www\\.)[^\\s<>\"'،؛]+|" +
            "(?<![\\w.@-])[a-z0-9](?:[a-z0-9-]{0,60}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,60}[a-z0-9])?)*\\." +
            "(?:com|net|org|ir|info|xyz|top|click|me|io|co|tv|cc|ws|site|online|live|shop|link|club|vip|app|ru|tk|ml|ga|cf|gq|" +
            "bet|casino|porn|xxx|sex|adult|cam|buzz|icu|win|loan|work|fun|cyou|cfd|sbs|bond|monster|rest|best|today|world|pro|" +
            "one|page|store|tech|dev|us|uk|de|fr|tr|az|ae|asia|biz|mobi|name|apk)(?![a-z0-9-])(?:/[^\\s<>\"'،؛]*)?"
    )

    private val ADULT_LONG = listOf(
        "porn", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "brazzers", "chaturbate", "livejasmin",
        "hentai", "onlyfans", "spankbang", "tube8", "eporner", "stripchat", "bongacams", "rule34", "nhentai",
        "erotic", "fuck", "hqporner", "thothub", "fapello", "camgirl", "escort", "javhd", "motherless", "sexy",
        "nsfw", "naked", "nudes", "hotgirl", "sexchat", "adultfriend", "fetish", "camsoda"
    )
    private val ADULT_SHORT = listOf("sex", "xxx", "cam4", "kos", "kir", "jende", "18plus")
    private val SHORT_EXCEPTIONS = listOf("essex", "sussex", "middlesex", "wessex", "sexton")
    private val GAMBLING = listOf(
        "1xbet", "bet365", "melbet", "betwinner", "parimatch", "pinup", "pin-up", "22bet", "mostbet", "casino",
        "slotgame", "bet90", "betforward", "betfa", "sportingbet", "bwin", "1win", "jetbet", "aviator", "poker",
        "betland", "winbet", "shartbandi", "sharte", "anfejar", "betting", "slots"
    )
    private val SUSPICIOUS_TLDS = listOf(
        ".xyz", ".top", ".click", ".loan", ".win", ".gq", ".tk", ".ml", ".cf", ".ga", ".buzz", ".icu", ".cyou",
        ".cfd", ".sbs", ".bond", ".monster", ".rest", ".fun", ".work", ".vip", ".link"
    )
    private val SHORTENERS = listOf(
        "bit.ly", "tinyurl.com", "cutt.ly", "rb.gy", "is.gd", "ow.ly", "t.ly", "tiny.cc", "shorturl.at", "s.id",
        "rebrand.ly", "buff.ly", "lnk.ir", "goo.gl"
    )
    private val BRAND_LONG = listOf(
        "melli", "mellat", "saderat", "tejarat", "parsian", "pasargad", "sepah", "refah", "keshavarzi", "maskan",
        "ayandeh", "postbank", "shaparak", "behpardakht", "zarinpal", "digikala", "snapp", "divar", "sheypoor",
        "bazaar", "myket", "irancell", "hamrahaval", "rightel", "adliran", "ebalagh", "maliat", "bimeh"
    )
    private val BRAND_SHORT = listOf("sana", "sina", "saman", "shahr", "idpay", "torob", "tapsi", "mci", "bsi", "ems", "post", "tax", "gov")
    private val SCAM_WORDS = listOf(
        "verify", "login", "otp", "payment", "refund", "gift", "claim", "bonus", "secure", "update", "kyc",
        "wallet", "confirm", "jayeze", "hadiye", "ghorekeshi", "yaraneh", "vam", "ebalagh", "pardakht",
        "tasvie", "rahgiri", "moraje", "jarime", "kharid", "shargh", "airdrop", "free", "unlock", "recover"
    )

    fun find(text: String): List<String> {
        val out = ArrayList<String>()
        for (m in URL_RE.findAll(text)) {
            val v = m.value.trimEnd('.', ',', ')', ']', '!', '?', ':', ';', '»', '"', '\'')
            if (v.length >= 4 && !out.contains(v)) out.add(v)
        }
        return out
    }

    fun hostOf(raw: String): String {
        var s = raw.trim().lowercase(Locale.ROOT).removePrefix("https://").removePrefix("http://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        if (s.contains('@')) s = s.substringAfterLast('@')
        return s.substringBefore(':').removePrefix("www.")
    }

    /** Words hidden in the path or query of a link, decoded, so a search like ?q=... can be judged too. */
    fun queryText(raw: String): String {
        var s = raw.trim().removePrefix("https://").removePrefix("http://")
        val i = s.indexOf('/')
        val q = s.indexOf('?')
        val cut = when {
            i >= 0 && q >= 0 -> min(i, q)
            i >= 0 -> i
            q >= 0 -> q
            else -> -1
        }
        if (cut < 0) return ""
        s = s.substring(cut)
        return try {
            URLDecoder.decode(s.replace("+", " "), "UTF-8").replace(Regex("[/?&=_.#-]+"), " ")
        } catch (e: Exception) {
            s.replace(Regex("[/?&=_.#+-]+"), " ")
        }
    }

    private fun labelsOf(host: String): List<String> = host.split('.', '-').filter { it.isNotEmpty() }

    private fun hostHas(host: String, labels: List<String>, term: String, shortTerm: Boolean): Boolean {
        if (!shortTerm) return host.contains(term)
        if (SHORT_EXCEPTIONS.any { host.contains(it) }) return false
        for (l in labels) {
            if (l == term) return true
            if (term.length >= 3 && l.length <= term.length + 6 && (l.startsWith(term) || l.endsWith(term))) return true
        }
        return false
    }

    fun analyze(raw: String): Result {
        val low = raw.trim().lowercase(Locale.ROOT)
        val insecure = low.startsWith("http://")
        val noScheme = low.removePrefix("https://").removePrefix("http://")
        val authority = noScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hasAt = authority.contains('@')
        val host = hostOf(low)
        val labels = labelsOf(host)
        val reasons = ArrayList<String>()
        var survive = 1.0
        fun add(w: Double, why: String) {
            survive *= (1.0 - w)
            if (!reasons.contains(why)) reasons.add(why)
        }

        // Categories decided by the address itself
        if (ADULT_LONG.any { hostHas(host, labels, it, false) } || ADULT_SHORT.any { hostHas(host, labels, it, true) }) {
            return Result(host, 0.95, listOf("دامنه‌ی بزرگسال"), Category.ADULT)
        }
        if (GAMBLING.any { hostHas(host, labels, it, false) }) {
            return Result(host, 0.92, listOf("دامنه‌ی قمار"), Category.GAMBLING)
        }

        // Look-alike and trap signals
        if (host.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))) add(0.6, "آدرس عددی به‌جای نام سایت")
        if (hasAt) add(0.65, "علامت @ در آدرس برای فریب")
        if (host.contains("xn--")) add(0.5, "نام سایت رمزگذاری‌شده و شبیه‌ساز")
        if (host.any { it.code > 127 } && host.any { it in 'a'..'z' }) add(0.55, "حروف مخلوط برای جعل نام")
        if (SUSPICIOUS_TLDS.any { host.endsWith(it) }) add(0.3, "پسوند ارزان و پرسوءاستفاده")
        if (insecure) add(0.2, "بدون قفل امنیتی (HTTP)")
        if (labels.size >= 5) add(0.25, "زیردامنه‌های زیاد")
        if (host.count { it == '-' } >= 3) add(0.25, "خط تیره‌ی زیاد در نام سایت")
        if (host.length > 38) add(0.15, "نام سایت خیلی بلند")
        if (SHORTENERS.any { host == it || host.endsWith(".$it") }) add(0.25, "لینک کوتاه؛ مقصد پنهان است")

        val brandHit = labels.any { l -> BRAND_LONG.any { l.contains(it) } || BRAND_SHORT.contains(l) }
        val scamLabel = labels.any { l -> SCAM_WORDS.any { l.contains(it) } }
        val official = host.endsWith(".ir") || host.endsWith(".com")
        if (brandHit && !official) add(0.7, "نام یک برند یا بانک روی دامنه‌ی نامعتبر")
        if (brandHit && scamLabel) add(0.7, "نام بانک یا سرویس همراه با واژه‌ی فریب")
        if (!brandHit && scamLabel && SUSPICIOUS_TLDS.any { host.endsWith(it) }) add(0.35, "واژه‌ی فریب روی پسوند ارزان")

        val path = noScheme.removePrefix(authority)
        if (path.contains(".apk")) {
            return Result(host, 0.7, listOf("دانلود مستقیم فایل نصبی (apk)"), Category.RISKY_APP)
        }
        if (Regex("(verify|login|otp|payment|refund|claim|airdrop|bonus|unlock)").containsMatchIn(path) && (brandHit || scamLabel)) {
            add(0.3, "مسیر صفحه شبیه ورود یا پرداخت جعلی")
        }

        val score = 1.0 - survive
        return if (score >= 0.5) Result(host, score, reasons, Category.PHISHING)
        else Result(host, score, reasons, Category.NONE)
    }
}
