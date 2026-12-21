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
    MALWARE("نصب یا دسترسی مشکوک"),
    INVESTMENT("سرمایه‌گذاری پرریسک"),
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
 * Local explainable safety rules. This is a heuristic engine, not an AI model and
 * not a guarantee. Input may come from accessibility text, notifications or OCR.
 */
object ContentGuard {
    private val NONE_VERDICT = GuardVerdict(Category.NONE, 0, null, emptyList())
    private val URL_REGEX = Regex("""(?i)(https?://[^\s<>"']+|www\.[^\s<>"']+|(?:[a-z0-9-]+\.)+[a-z]{2,}(?:/[^\s<>"']*)?)""")

    private val ADULT_HOSTS = listOf("porn", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "brazzers", "chaturbate", "livejasmin", "hentai", "onlyfans", "spankbang", "xxx")
    private val GAMBLING_HOSTS = listOf("1xbet", "bet365", "melbet", "betwinner", "parimatch", "pin-up", "pinup", "22bet", "mostbet", "casino", "slotgame", "bet90", "betforward")
    private val ADULT_QUERY = listOf("porn", "xxx", "nude", "hentai", "سکس", "پورن", "فیلم سوپر", "عکس برهنه")
    private val GAMBLING_QUERY = listOf("شرط بندی", "شرط بندی آنلاین", "کازینو", "سایت بت", "بازی انفجار", "casino", "betting", "bet online")
    private val WELLBEING_TERMS = listOf("خودکشی", "خودزنی", "میخوام بمیرم", "می خوام بمیرم", "نمیخوام زنده باشم", "kill myself", "suicide", "want to die", "self harm")
    private val PAY_WORDS = listOf("تایید پرداخت", "تأیید پرداخت", "پرداخت نهایی", "پرداخت و ثبت", "تایید و پرداخت", "pay now", "confirm payment", "place order", "complete purchase")
    private val OTP_WORDS = listOf("رمز یکبار مصرف", "رمز یک بار مصرف", "رمز پویا", "کد ورود", "کد تایید", "کد تأیید", "کد پیامک", "کد sms", "کد اس ام اس", "otp", "one time password", "verification code", "login code")
    private val SECRET_WORDS = listOf("رمز کارت", "cvv2", "شماره کارت", "تاریخ انقضا", "اطلاعات بانکی", "seed phrase", "عبارت بازیابی", "کلید خصوصی", "private key", "wallet phrase")
    private val URGENCY = listOf("همین الان", "همین امروز", "فوری", "فورا", "تا چند دقیقه", "آخرین فرصت", "مسدود میشود", "مسدود می شود", "تعلیق می شود", "قطع خواهد شد", "مهلت محدود", "قبل از بسته شدن", "urgent", "immediately", "last chance", "account suspended", "act now")
    private val SECRECY = listOf("به کسی نگو", "به هیچکس نگو", "محرمانه نگه دار", "کسی نفهمه", "don't tell anyone", "do not tell anyone", "keep this secret")
    private val MONEY_LURES = listOf("برنده جایزه", "شما برنده شدید", "جایزه نقدی", "هدیه رایگان", "سود تضمینی", "درآمد روزانه تضمینی", "درآمد روزانه", "درآمد با گوشی", "دو برابر شدن پول", "واریز سود", "سرمایه گذاری بدون ریسک", "سیگنال تضمینی", "برد تضمینی", "وام فوری", "استخدام با درآمد بالا", "استخدام فوری", "پرداخت بیعانه", "هزینه آزادسازی", "کارمزد دریافت جایزه", "برای فعالسازی واریز", "شارژ حساب", "هزینه ارسال بسته", "بسته شما توقیف", "ابلاغیه قضایی", "سامانه ثنا", "یارانه معیشتی", "سهام عدالت", "بازگشت وجه", "refund approved", "you won", "claim your prize", "guaranteed profit", "risk free", "double your money", "free gift", "parcel delivery fee")
    private val REMOTE_ACCESS = listOf("anydesk", "any desk", "تیم ویور", "teamviewer", "rustdesk", "quick support", "دسترسی از راه دور", "کنترل گوشی", "اشتراک صفحه", "share your screen", "remote access")
    private val SEXTORTION_STRONG = listOf("عکس هات رو منتشر", "عکس هات رو پخش", "عکستو پخش", "عکستو منتشر", "فیلمتو پخش", "فیلمت رو پخش", "اگه پول ندی", "اگر پول ندی", "اگه پول نفرستی", "فیلم خصوصیت", "send nudes", "i will leak", "ill leak", "leak your", "expose your", "your nudes", "your private video")
    private val SEXTORTION_WEAK = listOf("پخش میکنم", "پخش می کنم", "منتشر میکنم", "منتشر می کنم")
    private val MEDIA_WORDS = listOf("عکس", "فیلم", "ویدیو", "ویدئو", "photo", "video", "pic")
    private val GROOM_STRONG = listOf("به کسی نگو", "کسی نفهمه", "به بابات نگو", "به مامانت نگو", "عکس خصوصی", "dont tell your parents", "don't tell your parents", "our secret", "delete this chat")
    private val GROOM_WEAK = listOf("عکس بفرست", "عکستو بفرست", "عکس بده", "send me a pic", "send pics", "send a pic", "how old are you", "کجا زندگی می کنی", "آدرستو بده", "بیا ببینمت")
    private val SHORTENERS = setOf("bit.ly", "t.co", "tinyurl.com", "is.gd", "cutt.ly", "rb.gy", "shorturl.at", "tiny.cc", "s.id")
    private val SUSPICIOUS_TLDS = setOf(".top", ".click", ".loan", ".win", ".gq", ".tk", ".ml", ".cf", ".buzz", ".icu", ".xyz")

    fun normalize(input: String): String {
        return input.lowercase(Locale.ROOT)
            .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
            .replace('ۀ', 'ه').replace('ة', 'ه')
            .replace(Regex("[ًٌٍَُِّْـ]"), "")
            .replace('\u200c', ' ')
            .replace(Regex("[٠-٩]")) { (it.value[0].code - 0x0660).toString() }
            .replace(Regex("[۰-۹]")) { (it.value[0].code - 0x06f0).toString() }
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun hostOf(raw: String): String {
        val candidate = raw.trim().lowercase(Locale.ROOT).let { if (it.startsWith("http")) it else "https://$it" }
        return try {
            java.net.URI(candidate).host.orEmpty().lowercase(Locale.ROOT).removePrefix("www.")
        } catch (_: Exception) {
            candidate.removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore('?').substringBefore(':').removePrefix("www.")
        }
    }

    fun evaluatePayment(texts: List<String>): GuardVerdict {
        val joined = normalize(texts.joinToString(" ").take(2500))
        return if (PAY_WORDS.any { joined.contains(it) }) {
            GuardVerdict(Category.PAYMENT, 70, null, listOf("صفحه یا مرحله تأیید پرداخت دیده شد؛ جزئیات فروشنده و مبلغ را جداگانه بررسی کنید"))
        } else NONE_VERDICT
    }

    fun evaluate(raw: String, source: Source): GuardVerdict {
        val text = raw.trim().take(12_000)
        if (text.length < 4) return NONE_VERDICT
        val lower = normalize(text)
        var best = NONE_VERDICT
        val reasons = LinkedHashSet<String>()
        var bestHost: String? = null
        fun consider(category: Category, score: Int, host: String? = null, reason: String) {
            if (score > best.score) {
                best = GuardVerdict(category, score.coerceIn(0, 99), host, listOf(reason))
                bestHost = host
            } else if (score == best.score && category == best.category && reason !in reasons) {
                reasons.add(reason)
                best = best.copy(reasons = (best.reasons + reasons).distinct().take(5))
            }
        }

        val urls = URL_REGEX.findAll(text).map { it.value.trimEnd('.', ',', ')', ']', '،', '؛') }.distinct().take(8).toList()
        val hosts = urls.map(::hostOf).filter { it.isNotBlank() }
        hosts.forEach { host ->
            if (ADULT_HOSTS.any { host.contains(it) }) consider(Category.ADULT, 96, host, "دامنه شناخته‌شده محتوای بزرگسال")
            if (GAMBLING_HOSTS.any { host.contains(it) }) consider(Category.GAMBLING, 95, host, "دامنه شناخته‌شده شرط‌بندی")
            if (host.startsWith("xn--") || host.contains(".xn--")) consider(Category.PHISHING, 72, host, "دامنه با نویسه‌های بین‌المللی و امکان جعل نام")
            if (SHORTENERS.any { host == it || host.endsWith(".$it") }) consider(Category.PHISHING, 66, host, "لینک کوتاه‌شده؛ مقصد واقعی پنهان است")
            if (SUSPICIOUS_TLDS.any { host.endsWith(it) }) consider(Category.PHISHING, 64, host, "پسوند دامنه پرریسک؛ به‌تنهایی اثبات کلاهبرداری نیست")
            if (host.matches(Regex("""^\d{1,3}(\.\d{1,3}){3}$"""))) consider(Category.PHISHING, 82, host, "استفاده از نشانی IP به‌جای دامنه معمول")
        }

        if (ADULT_QUERY.any { lower.contains(it) }) consider(Category.ADULT, 82, hosts.firstOrNull(), "عنوان یا متن با جستجوی محتوای بزرگسال هم‌خوان است")
        if (GAMBLING_QUERY.any { lower.contains(it) }) consider(Category.GAMBLING, 84, hosts.firstOrNull(), "عنوان یا متن مربوط به شرط‌بندی است")
        if (WELLBEING_TERMS.any { lower.contains(it) }) consider(Category.WELLBEING, 86, null, "نشانه‌ای از ناراحتی شدید یا خودآسیبی در متن دیده شد")

        val asksOtp = OTP_WORDS.any { lower.contains(it) }
        val asksSecret = SECRET_WORDS.any { lower.contains(it) }
        val asksToSend = listOf("ارسال کن", "ارسال کنید", "ارسال نمایید", "بفرست", "برای ما بفرست", "در اختیار ما قرار بده", "اعلام کن", "اعلام کنید", "وارد کن", "وارد کنید", "ثبت کن", "ثبت کنید", "کپی و ارسال", "send us", "send it", "share with me", "tell me", "submit your", "enter the code", "provide your").any { lower.contains(it) }
        val urgent = URGENCY.any { lower.contains(it) }
        val secretive = SECRECY.any { lower.contains(it) }
        val moneyLure = MONEY_LURES.any { lower.contains(it) }
        val remote = REMOTE_ACCESS.any { lower.contains(it) }
        val hasUrl = urls.isNotEmpty()

        if ((asksOtp || asksSecret) && (asksToSend || urgent || secretive || hasUrl)) {
            consider(Category.SCAM, 94, hosts.firstOrNull(), "درخواست کد یک‌بارمصرف، رمز یا اطلاعات حساس همراه با نشانه‌های فریب")
        } else if (asksOtp || asksSecret) {
            consider(Category.SCAM, 76, hosts.firstOrNull(), "محتوا درباره رمز، کد ورود یا اطلاعات محرمانه است؛ آن را به هیچ‌کس ندهید")
        }
        val sensitiveContext = listOf("بانک", "حساب", "کارت", "پرداخت", "کیف پول", "تراکنش", "پشتیبانی", "bank", "wallet", "payment", "account").any { lower.contains(it) }
        if (remote && (asksOtp || asksSecret || moneyLure || urgent || hasUrl || sensitiveContext)) {
            consider(Category.MALWARE, 95, hosts.firstOrNull(), "درخواست ابزار کنترل از راه دور یا اشتراک صفحه در زمینه مالی/حساس")
        } else if (remote) {
            consider(Category.MALWARE, 76, hosts.firstOrNull(), "درخواست نصب ابزار کنترل از راه دور یا اشتراک صفحه")
        }
        if (moneyLure && (urgent || secretive || hasUrl)) {
            consider(Category.SCAM, 91, hosts.firstOrNull(), "وعده پول/جایزه یا درخواست وجه همراه با فوریت، پنهان‌کاری یا لینک")
        } else if (moneyLure) {
            consider(Category.SCAM, 74, hosts.firstOrNull(), "عبارت رایج در پیام‌های جایزه، بسته، وام یا پرداخت مشکوک")
        }
        if (hasUrl && (urgent || secretive || asksOtp || moneyLure)) {
            consider(Category.PHISHING, 92, hosts.firstOrNull(), "لینک همراه با فشار زمانی، درخواست اطلاعات یا وعده مالی")
        }
        if (lower.contains("http://") && (asksOtp || asksSecret || moneyLure)) {
            consider(Category.PHISHING, 96, hosts.firstOrNull(), "درخواست اطلاعات حساس روی اتصال ناامن HTTP")
        }
        if ((lower.contains("سود تضمینی") || lower.contains("درآمد تضمینی") || lower.contains("بدون ریسک")) && (hasUrl || urgent || lower.contains("واریز"))) {
            consider(Category.INVESTMENT, 93, hosts.firstOrNull(), "وعده سود قطعی یا سرمایه‌گذاری بدون ریسک؛ نشانه خطر مالی")
        }

        val strongSex = SEXTORTION_STRONG.count { lower.contains(it) }
        val hasMediaOrLeak = MEDIA_WORDS.any { lower.contains(it) } ||
            listOf("منتشر", "پخش", "leak", "expose", "nudes").any { lower.contains(it) }
        val weakSex = SEXTORTION_WEAK.any { lower.contains(it) } && MEDIA_WORDS.any { lower.contains(it) }
        if ((strongSex > 0 && hasMediaOrLeak) || weakSex) {
            consider(Category.SEXTORTION, 82 + 5 * min(strongSex, 3), null, "تهدید به انتشار عکس/فیلم یا اخاذی")
        }

        val groomingStrong = GROOM_STRONG.count { lower.contains(it) }
        val groomingWeak = GROOM_WEAK.count { lower.contains(it) }
        if ((groomingStrong > 0 && groomingWeak > 0) || groomingStrong >= 2) {
            consider(Category.GROOMING, 88, null, "درخواست محتوای خصوصی همراه با پنهان‌کاری یا قطع ارتباط")
        } else if (groomingStrong > 0 && source == Source.MESSAGE) {
            consider(Category.GROOMING, 78, null, "نشانه‌های پنهان‌کاری یا درخواست خصوصی در پیام")
        }

        // Run the broader decision engine on both screen text and notifications.
        // Its score is only one signal; a suspicious URL alone is never treated as proof.
        val report = PreActionEngine.inspect(text, null, emptyList())
        if (report.riskScore >= 62 && best.score < 70) {
            val category = if (hasUrl) Category.PHISHING else Category.SCAM
            consider(category, report.riskScore, hosts.firstOrNull(), report.findings.firstOrNull()?.title ?: "ترکیب چند نشانه نیازمند بررسی")
        }
        return if (best.category == Category.NONE) NONE_VERDICT else best.copy(host = best.host ?: bestHost)
    }
}

/** Gentle, honest copy. Never shaming. */
object Copy {
    fun forRole(isChild: Boolean, c: Category): Msg = if (isChild) child(c) else citizen(c)

    private fun child(c: Category): Msg = when (c) {
        Category.ADULT -> Msg("🌿", "این صفحه برای تو نیست", "grag جلوی این صفحه را گرفت چون برای سن تو مناسب نیست. اگر فکر می‌کنی اشتباه شده، با پدر یا مادرت حرف بزن؛ آن‌ها هم باخبر شدند تا کنارت باشند.")
        Category.GAMBLING -> Msg("🎲", "این‌جا قمار است", "قمار و شرط‌بندی خطرناک است. grag جلوی ادامه را گرفت و به والدینت خبر داد.")
        Category.PHISHING -> Msg("🎣", "این لینک تله است", "نشانه‌های لینک فریبنده دیده شد. رمز، کد پیامکی یا اطلاعات کارتت را وارد نکن و از والدینت کمک بگیر.")
        Category.SCAM, Category.INVESTMENT -> Msg("💸", "مراقب پولت باش", "این محتوا نشانه‌های کلاهبرداری یا وعده مالی غیرواقعی دارد. پول، رمز یا کدی نفرست و به والدینت نشان بده.")
        Category.MALWARE -> Msg("🔒", "دسترسی خطرناک", "درخواست نصب برنامه یا کنترل از راه دور مشکوک است. چیزی نصب نکن و دسترسی نده.")
        Category.SEXTORTION -> Msg("🛡️", "تو مقصر نیستی", "پاسخ نده و پولی نفرست. پیام را نگه دار و همین حالا به یک بزرگسال مورداعتماد نشان بده.")
        Category.GROOMING -> Msg("💛", "این درخواست مشکوک است", "کسی که عکس خصوصی می‌خواهد یا می‌گوید به کسی نگو، ممکن است قصد سوءاستفاده داشته باشد. جواب نده و به والدینت بگو.")
        Category.TAMPER -> Msg("🔒", "این بخش قفل است", "برای تغییر این تنظیمات کد والد لازم است.")
        Category.WELLBEING -> Msg("💜", "حواسم به تو هست", "اگر حالت خوب نیست، با یک فرد مورداعتماد صحبت کن. تنها نیستی.")
        Category.PAYMENT -> Msg("💸", "یک لحظه صبر کن", "قبل از پرداخت، مبلغ و فروشنده را با والدینت بررسی کن.")
        else -> Msg("🛡️", "grag مراقب است", "یک مورد نیازمند بررسی دیده شد.")
    }

    private fun citizen(c: Category): Msg = when (c) {
        Category.PHISHING -> Msg("🎣", "این لینک مشکوک است", "نشانه‌های فیشینگ دیده شد. رمز، کد پیامکی یا اطلاعات کارت را وارد نکنید؛ مقصد را از مسیر رسمی بررسی کنید.")
        Category.SCAM -> Msg("💸", "احتمال کلاهبرداری", "این محتوا چند نشانه فریب دارد. پول یا کد تأیید نفرستید و از راه رسمی راستی‌آزمایی کنید.")
        Category.INVESTMENT -> Msg("📉", "وعده سود تضمینی خطرناک است", "هیچ سود سرمایه‌گذاری واقعی تضمین‌شده نیست. قبل از واریز، مجوز و هویت ارائه‌دهنده را مستقل بررسی کنید.")
        Category.MALWARE -> Msg("🔒", "درخواست دسترسی مشکوک", "نصب ابزار کنترل از راه دور یا اشتراک صفحه را متوقف کنید؛ به تماس‌گیرنده اجازه کنترل گوشی ندهید.")
        Category.SEXTORTION -> Msg("🛡️", "این اخاذی است؛ شما مقصر نیستید", "پاسخ ندهید و پولی نپردازید. شواهد را نگه دارید، حساب را مسدود و از مسیر رسمی گزارش کنید.")
        Category.GROOMING -> Msg("💛", "درخواست مشکوک", "این پیام نشانه‌های پنهان‌کاری یا سوءاستفاده دارد. اطلاعات خصوصی نفرستید.")
        Category.ADULT -> Msg("🌿", "محتوای بزرگسال", "این محتوا ممکن است با ترجیحات یا محدودیت‌های شما ناسازگار باشد.")
        Category.GAMBLING -> Msg("🎲", "خطر شرط‌بندی", "شرط‌بندی می‌تواند به زیان مالی و وابستگی منجر شود. پرداخت یا واریز را متوقف کنید.")
        Category.WELLBEING -> Msg("💜", "حواسم به شما هست", "اگر حالتان خوب نیست، با فرد مورداعتماد یا خدمات حمایتی محل زندگی‌تان صحبت کنید.")
        Category.PAYMENT -> Msg("💸", "قبل از پرداخت بررسی کنید", "مبلغ، گیرنده و نشانی را از مسیر مستقل بررسی کنید. هیچ‌کس نباید کد یک‌بارمصرف شما را بگیرد.")
        else -> Msg("🛡️", "grag هشدار می‌دهد", "یک مورد نیازمند بررسی دیده شد.")
    }
}
