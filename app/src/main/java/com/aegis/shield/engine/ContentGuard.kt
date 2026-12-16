package com.aegis.shield.engine

import java.util.Locale
import kotlin.math.min

enum class Category(val fa: String) {
    NONE("امن"),
    ADULT("محتوای بزرگسال"),
    GAMBLING("قمار و شرط‌بندی"),
    PHISHING("لینک فریبنده"),
    SCAM("کلاهبرداری مالی"),
    SEXTORTION("اخاذی جنسی"),
    GROOMING("درخواست مشکوک غریبه"),
    LINKED("اتصال به والد"),
    TAMPER("تلاش برای غیرفعال‌سازی"),
    WELLBEING("نیاز به حمایت"),
    PAYMENT("پرداخت"),
    REPORT("گزارش شبانه")
}

data class GuardVerdict(
    val category: Category,
    val score: Int,
    val host: String?,
    val reasons: List<String>
)

enum class Source { SCREEN, MESSAGE }

data class Msg(val emoji: String, val title: String, val body: String)

/**
 * On-device content guard. Everything runs locally, no network.
 * It classifies a piece of text (a URL bar, a search box, a notification).
 */
object ContentGuard {
    private val NONE_VERDICT = GuardVerdict(Category.NONE, 0, null, emptyList())

    private val URL_REGEX = Regex("""(https?://\S+|[a-zA-Z0-9-]+\.[a-zA-Z]{2,}\S*)""")

    private val ADULT_HOSTS = listOf(
        "porn", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "brazzers",
        "chaturbate", "livejasmin", "hentai", "onlyfans", "spankbang", "xxx"
    )
    private val GAMBLING_HOSTS = listOf(
        "1xbet", "bet365", "melbet", "betwinner", "parimatch", "pin-up", "pinup",
        "22bet", "mostbet", "casino", "slotgame", "bet90", "betforward"
    )
    private val ADULT_QUERY = listOf("porn", "xxx", "nude", "hentai", "سکس", "پورن", "فیلم سوپر", "عکس برهنه")
    private val GAMBLING_QUERY = listOf("شرط بندی", "کازینو", "سایت بت", "بازی انفجار", "casino", "betting")

    private val WELLBEING_TERMS = listOf(
        "خودکشی", "خودزنی", "میخوام بمیرم", "می خوام بمیرم", "نمیخوام زنده باشم",
        "kill myself", "suicide", "want to die", "self harm"
    )
    private val PAY_WORDS = listOf(
        "تایید پرداخت", "تأیید پرداخت", "پرداخت نهایی", "پرداخت و ثبت", "تایید و پرداخت",
        "pay now", "confirm payment", "place order", "complete purchase"
    )

    private val SEXTORTION_STRONG = listOf(
        "عکس هات رو منتشر", "عکس هات رو پخش", "عکستو پخش", "عکستو منتشر", "فیلمتو پخش",
        "فیلمت رو پخش", "اگه پول ندی", "اگر پول ندی", "اگه پول نفرستی", "فیلم خصوصیت",
        "send nudes", "i will leak", "ill leak", "leak your", "expose your", "your nudes",
        "your private video"
    )
    private val SEXTORTION_WEAK = listOf("پخش میکنم", "پخش می کنم", "منتشر میکنم", "منتشر می کنم")
    private val MEDIA_WORDS = listOf("عکس", "فیلم", "ویدیو", "ویدئو", "photo", "video", "pic")

    private val GROOM_STRONG = listOf(
        "به کسی نگو", "کسی نفهمه", "به بابات نگو", "به مامانت نگو", "عکس خصوصی",
        "dont tell your parents", "don't tell your parents", "our secret", "delete this chat"
    )
    private val GROOM_WEAK = listOf(
        "عکس بفرست", "عکستو بفرست", "عکس بده", "send me a pic", "send pics", "send a pic",
        "how old are you", "کجا زندگی می کنی", "آدرستو بده", "بیا ببینمت"
    )

    private fun norm(s: String): String = s.lowercase(Locale.ROOT)
        .replace('\u200c', ' ')
        .replace('ي', 'ی')
        .replace('ك', 'ک')
        .replace(Regex("\\s+"), " ")

    fun hostOf(raw: String): String {
        var s = raw.lowercase(Locale.ROOT).removePrefix("https://").removePrefix("http://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        return s.removePrefix("www.")
    }

    /** Detects a payment-confirmation screen from short on-screen texts. */
    fun evaluatePayment(texts: List<String>): GuardVerdict {
        for (t in texts) {
            val l = norm(t)
            if (l.length < 60 && PAY_WORDS.any { l.contains(it) }) {
                return GuardVerdict(Category.PAYMENT, 70, null, listOf("صفحه تایید پرداخت"))
            }
        }
        return NONE_VERDICT
    }

    fun evaluate(raw: String, source: Source): GuardVerdict {
        val text = raw.trim().take(600)
        if (text.length < 4) return NONE_VERDICT
        val lower = norm(text)
        var best = NONE_VERDICT

        fun consider(c: Category, score: Int, host: String?, reason: String) {
            if (score > best.score) best = GuardVerdict(c, min(score, 99), host, listOf(reason))
        }

        val urls = URL_REGEX.findAll(text).map { it.value }.toList()
        val hosts = urls.map { hostOf(it) }

        for (h in hosts) {
            if (ADULT_HOSTS.any { h.contains(it) }) consider(Category.ADULT, 95, h, "دامنه بزرگسال")
            if (GAMBLING_HOSTS.any { h.contains(it) }) consider(Category.GAMBLING, 90, h, "دامنه قمار")
        }

        if (source == Source.SCREEN) {
            if (ADULT_QUERY.any { lower.contains(it) }) {
                consider(Category.ADULT, 80, hosts.firstOrNull(), "جستجوی محتوای بزرگسال")
            }
            if (GAMBLING_QUERY.any { lower.contains(it) }) {
                consider(Category.GAMBLING, 78, hosts.firstOrNull(), "جستجوی قمار")
            }
        }

        if (source == Source.SCREEN && WELLBEING_TERMS.any { lower.contains(it) }) {
            consider(Category.WELLBEING, 85, null, "نشانه‌ی ناراحتی عمیق در جستجو")
        }

        if (urls.isNotEmpty() || source == Source.MESSAGE) {
            val r = PreActionEngine.inspect(text, null, emptyList())
            if (r.riskScore >= 60) {
                consider(
                    if (urls.isNotEmpty()) Category.PHISHING else Category.SCAM,
                    r.riskScore, hosts.firstOrNull(), r.findings.firstOrNull()?.title ?: "الگوی فریب"
                )
            }
        }

        if (source == Source.MESSAGE) {
            val strong = SEXTORTION_STRONG.count { lower.contains(it) }
            val weak = SEXTORTION_WEAK.any { lower.contains(it) } && MEDIA_WORDS.any { lower.contains(it) }
            if (strong > 0 || weak) {
                consider(Category.SEXTORTION, 75 + 8 * min(strong, 3), null, "الگوی اخاذی با عکس یا فیلم")
            }
            val gs = GROOM_STRONG.count { lower.contains(it) }
            val gw = GROOM_WEAK.count { lower.contains(it) }
            val gScore = gs * 65 + gw * 35
            if (gScore >= 60) consider(Category.GROOMING, gScore, null, "الگوی درخواست مشکوک از غریبه")
        }
        return best
    }
}

/** Gentle, honest copy. Never shaming. */
object Copy {
    fun forRole(isChild: Boolean, c: Category): Msg = if (isChild) child(c) else citizen(c)

    private fun child(c: Category): Msg = when (c) {
        Category.ADULT -> Msg(
            "🌿", "این صفحه برای تو نیست",
            "grag جلوی این صفحه را گرفت چون برای سن تو مناسب نیست. اگر فکر می‌کنی اشتباه شده، راحت با پدر یا مادرت حرف بزن؛ آن‌ها هم باخبر شدند تا کنارت باشند."
        )
        Category.GAMBLING -> Msg(
            "🎲", "این‌جا قمار است",
            "قمار و شرط‌بندی برای همه خطرناک است، مخصوصاً برای سن تو. grag راهش را بست و به والدینت خبر داد."
        )
        Category.PHISHING -> Msg(
            "🎣", "این لینک تله است",
            "به نظر می‌رسد این لینک می‌خواهد فریبت بدهد. چیزی واردش نکن و اگر مطمئن نیستی، از پدر یا مادرت بپرس."
        )
        Category.SCAM -> Msg(
            "💸", "مراقب پولت باش",
            "این پیام شبیه کلاهبرداری است. پولی نفرست و کدی نده؛ اول با والدینت چک کن."
        )
        Category.SEXTORTION -> Msg(
            "🛡️", "تو مقصر نیستی",
            "پیام‌های تهدیدآمیز کار آدم‌های خلافکار است، نه تو. جواب نده، پولی نفرست و همین حالا به پدر یا مادرت نشانش بده. آن‌ها هم باخبر شدند."
        )
        Category.GROOMING -> Msg(
            "💛", "این آدم مشکوک است",
            "کسی که می‌گوید «به کسی نگو» یا عکس خصوصی می‌خواهد، امن نیست. جواب نده و به والدینت بگو. آن‌ها هم باخبر شدند."
        )
        Category.TAMPER -> Msg(
            "🔒", "این بخش قفل است",
            "برای تغییر این تنظیمات کد والد لازم است. اگر کاری داری، از پدر یا مادرت بخواه."
        )
        Category.WELLBEING -> Msg(
            "💜", "حواسم به تو هست",
            "اگر حالت خوب نیست، با یک نفر که بهش اعتماد داری حرف بزن. در ایران اورژانس اجتماعی ۱۲۳ است. تنها نیستی؛ والدینت هم باخبر شدند تا کنارت باشند."
        )
        Category.PAYMENT -> Msg(
            "💸", "یک لحظه صبر کن",
            "قبل از پرداخت، با پدر یا مادرت هماهنگ کن. آن‌ها هم باخبر شدند."
        )
        else -> Msg("🛡️", "grag مراقب است", "همه‌چیز در جریان است.")
    }

    private fun citizen(c: Category): Msg = when (c) {
        Category.PHISHING -> Msg(
            "🎣", "این لینک مشکوک است",
            "نشانه‌های فیشینگ دیده شد. رمز، کد پیامکی یا اطلاعات کارتتان را واردش نکنید."
        )
        Category.SCAM -> Msg(
            "💸", "احتیاط مالی",
            "این پیام الگوی کلاهبرداری دارد. قبل از هر پرداخت، از راه رسمی راستی‌آزمایی کنید."
        )
        Category.SEXTORTION -> Msg(
            "🛡️", "این اخاذی است؛ شما مقصر نیستید",
            "پاسخ ندهید و پولی نپردازید. از پیام اسکرین‌شات بگیرید، حساب را مسدود کنید و به پلیس فتا گزارش دهید."
        )
        Category.GROOMING -> Msg(
            "💛", "درخواست مشکوک",
            "این پیام الگوی فریب یا سوءاستفاده دارد. جواب ندهید و اگر کودکی در میان است، به والدینش خبر بدهید."
        )
        Category.ADULT -> Msg(
            "🌿", "یک لحظه صبر کن",
            "انتخاب با خودت است، ولی از خودت بپرس: این کار الان واقعاً به نفعم است؟ اگر عادت شده، یک نفس عمیق بکش و سراغ یک کار دیگر برو."
        )
        Category.GAMBLING -> Msg(
            "🎲", "قمار؟ بگذار نصیحتت کنم",
            "بیشتر آدم‌ها در قمار می‌بازند و بردهای کوچک آدم را می‌کشاند. قبل از هر پرداخت، یک ساعت صبر کن."
        )
        Category.WELLBEING -> Msg(
            "💜", "حواسم به تو هست",
            "اگر حالت خوب نیست، با یک نفر که بهش اعتماد داری حرف بزن. در ایران اورژانس اجتماعی ۱۲۳ است. تنها نیستی."
        )
        Category.PAYMENT -> Msg(
            "💸", "قبل از پرداخت، یک نفس",
            "مبلغ و فروشنده درست است؟ اگر کسی عجله‌ات می‌دهد یا رمز دوم می‌خواهد، پرداخت نکن."
        )
        else -> Msg("🛡️", "grag مراقب است", "همه‌چیز در جریان است.")
    }
}
