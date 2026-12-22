package com.aegis.shield.engine

import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class Category(val fa: String, val severity: Int, val emoji: String, val showEvidence: Boolean = true) {
    NONE("امن", 0, "🛡️"),
    ADULT("محتوای بزرگسال", 2, "🌿", false),
    GAMBLING("قمار و شرط‌بندی", 2, "🎲"),
    DRUGS("مواد، الکل و دخانیات", 3, "🚭"),
    PHISHING("لینک فریبنده", 2, "🎣"),
    SCAM("کلاهبرداری", 2, "💸"),
    SEXTORTION("اخاذی جنسی (تهدید به پخش عکس یا فیلم)", 5, "🛡️"),
    EXTORTION("تهدید و باج‌گیری", 4, "🛡️"),
    GROOMING("درخواست مشکوک از غریبه", 5, "💛"),
    BULLYING("آزار و قلدری", 3, "🫂"),
    THREAT("تهدید به خشونت", 4, "⚠️"),
    WELLBEING("نیاز به حمایت و همدلی", 5, "💜"),
    PRIVACY("افشای اطلاعات شخصی", 3, "🔐", false),
    RISKY_APP("برنامه یا فایل پرخطر", 2, "📦"),
    APPWATCH("برنامه‌ی تازه نصب‌شده", 1, "📱"),
    LINKED("اتصال به والد", 0, "🔗"),
    TAMPER("تلاش برای غیرفعال‌سازی", 4, "🔒"),
    PAYMENT("پرداخت", 1, "💳"),
    REPORT("گزارش شبانه", 0, "🌙")
}

data class GuardVerdict(
    val category: Category,
    val score: Int,
    val host: String?,
    val reasons: List<String>,
    val evidence: String = ""
)

/** Where the text came from. TYPED is what the user is writing, MESSAGE is a notification or SMS. */
enum class Source { SCREEN, MESSAGE, TYPED, URLBAR }

data class Msg(val emoji: String, val title: String, val body: String, val steps: List<String> = emptyList())

/**
 * On-device content guard. Everything runs locally, nothing leaves the phone.
 * It classifies text (a page, a chat, a search box, a notification) into risk categories.
 */
object ContentGuard {
    private const val MAX_CHARS = 7000
    private val NONE_VERDICT = GuardVerdict(Category.NONE, 0, null, emptyList())

    private val MESSENGER_HINTS = listOf(
        "telegram", "whatsapp", "instagram", "eitaa", "rubika", "resaneh", "nasim", "igap", "soroush",
        "messenger", "chat", "snapchat", "discord", "signal", "viber", "skype", "tiktok", "kik", "imo",
        "bigo", "azar", "omegle", "wink", "hoop", "yubo", "sms", "mms", "messaging", "bale", "gap"
    )
    private val LONG_DIGITS = Regex("\\d{6,}")
    private val CARD_RE = Regex("(?<!\\d)(?:\\d[ \\-]?){15}\\d(?!\\d)")
    private val PHONE_RE = Regex("(?<!\\d)(?:\\+98|0098|98|0)?9\\d{9}(?!\\d)")
    private val TEN_RE = Regex("(?<!\\d)\\d{10}(?!\\d)")

    private val PAY_WORDS = listOf(
        "تایید پرداخت", "تأیید پرداخت", "پرداخت نهایی", "پرداخت و ثبت", "تایید و پرداخت", "پرداخت و خرید",
        "pay now", "confirm payment", "place order", "complete purchase", "buy now", "تکمیل خرید"
    )

    fun isMessenger(pkg: String): Boolean {
        val p = pkg.lowercase(Locale.ROOT)
        return MESSENGER_HINTS.any { p.contains(it) }
    }

    fun hostOf(raw: String): String = UrlIntel.hostOf(raw)

    private fun asciiDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                in '۰'..'۹' -> sb.append('0' + (c - '۰'))
                in '٠'..'٩' -> sb.append('0' + (c - '٠'))
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun excerpt(n: Norm, idx: Int): String {
        val s = n.spaced
        val start = max(0, idx - 18)
        val end = min(s.length, idx + 72)
        if (start >= end) return ""
        var e = s.substring(start, end).trim()
        e = LONG_DIGITS.replace(e, "•••").replace("urlmarker", "[لینک]")
        return e
    }

    /** Detects a payment-confirmation screen from short on-screen texts. */
    fun evaluatePayment(texts: List<String>): GuardVerdict {
        for (t in texts) {
            val l = Normalizer.canon(t)
            if (l.length < 60 && PAY_WORDS.any { l.contains(Normalizer.canon(it)) }) {
                return GuardVerdict(Category.PAYMENT, 70, null, listOf("صفحه‌ی تایید پرداخت"))
            }
        }
        return NONE_VERDICT
    }

    /** Best single verdict (kept for simple callers). */
    fun evaluate(raw: String, source: Source): GuardVerdict =
        evaluateAll(raw, source).firstOrNull() ?: NONE_VERDICT

    /**
     * Reads one piece of text and returns every risk it finds, strongest first.
     * [app] groups chunks of one chat together so patterns across messages are noticed.
     */
    fun evaluateAll(raw: String, source: Source, app: String = "", child: Boolean = false): List<GuardVerdict> {
        var text = raw.trim()
        if (text.length < 3) return emptyList()
        if (text.length > MAX_CHARS) text = text.substring(0, MAX_CHARS)

        // 1) links
        val urls = UrlIntel.find(text)
        val urlHits = HashMap<Category, UrlIntel.Result>()
        var cleaned = text
        val extraWords = StringBuilder()
        for (u in urls) {
            val res = UrlIntel.analyze(u)
            if (res.cat != Category.NONE) {
                val old = urlHits[res.cat]
                if (old == null || res.score > old.score) urlHits[res.cat] = res
            }
            extraWords.append(' ').append(UrlIntel.queryText(u))
            cleaned = cleaned.replace(u, " urlmarker ")
        }
        cleaned = cleaned + " " + extraWords

        val n = Normalizer.normalize(cleaned)
        val survive = HashMap<Category, Double>()
        val reasons = HashMap<Category, MutableList<String>>()
        val evidence = HashMap<Category, String>()

        fun add(c: Category, w: Double, reason: String, ev: String) {
            val ww = if (w > 0.97) 0.97 else w
            survive[c] = (survive[c] ?: 1.0) * (1.0 - ww)
            val l = reasons.getOrPut(c) { ArrayList() }
            if (!l.contains(reason)) l.add(reason)
            if (!evidence.containsKey(c) && ev.isNotEmpty()) evidence[c] = ev
        }

        // 2) lexicon rules
        val mult = if (source == Source.SCREEN) 0.92 else 1.0
        var groomingFired = false
        for (rule in Rules.all) {
            if (rule.childOnly && !child) continue
            val srcs = rule.sources
            if (srcs != null && !srcs.contains(source)) continue
            val i = rule.test(n)
            if (i < 0) continue
            add(rule.cat, rule.weight * mult, rule.reason, excerpt(n, i))
            if (rule.stage != null && app.isNotEmpty()) {
                ConversationTracker.mark(app, rule.cat, rule.stage)
                if (rule.cat == Category.GROOMING) groomingFired = true
            }
        }

        // 3) a pattern across the same chat
        if (groomingFired) {
            val stages = ConversationTracker.count(app, Category.GROOMING)
            if (stages >= 2) add(Category.GROOMING, 0.45, "چند نشانه‌ی پشت‌سرهم در یک گفتگو", "")
            if (stages >= 3) add(Category.GROOMING, 0.6, "الگوی کامل نزدیک‌شدن و پنهان‌کاری", "")
        }

        // 4) personal data typed by the user
        if (source == Source.TYPED) {
            val d = asciiDigits(raw)
            val chat = isMessenger(app)
            for (m in CARD_RE.findAll(d)) {
                val digits = m.value.filter { it.isDigit() }
                if (digits.length == 16 && (digits[0] == '5' || digits[0] == '6' || digits[0] == '9') && Normalizer.luhn(digits)) {
                    add(Category.PRIVACY, if (chat) 0.85 else 0.35, "نوشتن شماره‌ی کارت بانکی", "")
                    break
                }
            }
            if (chat && PHONE_RE.containsMatchIn(d)) add(Category.PRIVACY, 0.45, "نوشتن شماره‌ی موبایل در گفتگو", "")
            if (chat) {
                for (m in TEN_RE.findAll(d)) {
                    if (Normalizer.validNationalId(m.value)) { add(Category.PRIVACY, 0.6, "نوشتن کد ملی در گفتگو", ""); break }
                }
            }
        }

        // 5) links
        for ((c, res) in urlHits) add(c, res.score, res.reasons.firstOrNull() ?: "لینک پرخطر", "")
        val phish = UrlIntel.find(text).map { UrlIntel.analyze(it) }.filter { it.cat == Category.NONE && it.score >= 0.3 }
        if (phish.isNotEmpty() && !urlHits.containsKey(Category.PHISHING)) {
            // weak link hints count a little, so a risky link plus a scary sentence adds up
            add(Category.SCAM, 0.2, phish[0].reasons.firstOrNull() ?: "لینک کمی مشکوک", "")
        }

        // 6) build verdicts
        val out = ArrayList<GuardVerdict>()
        for ((c, s) in survive) {
            val score = min(99, Math.round((1.0 - s) * 100.0).toInt())
            if (score < 30) continue
            val ev = if (c.showEvidence) (evidence[c] ?: "") else ""
            out.add(GuardVerdict(c, score, urlHits[c]?.host, (reasons[c] ?: ArrayList<String>()).take(3), ev))
        }
        out.sortWith(compareByDescending<GuardVerdict> { if (it.score >= 55) it.category.severity * 100 + it.score else it.score })
        return out
    }
}
