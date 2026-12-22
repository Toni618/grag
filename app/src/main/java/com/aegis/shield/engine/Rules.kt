package com.aegis.shield.engine

/** One word or phrase. Matching ignores spacing tricks; short words must be whole words. */
class Term(raw: String) {
    private val t: String
    private val tight: String
    private val useTight: Boolean
    private val openRight: Boolean

    init {
        var r = raw.trim()
        var forceOpen = false
        var forceClosed = false
        if (r.endsWith("*")) { forceOpen = true; r = r.dropLast(1) }
        else if (r.endsWith("!")) { forceClosed = true; r = r.dropLast(1) }
        t = Normalizer.canon(r)
        tight = t.replace(" ", "")
        useTight = t.contains(' ') && tight.length >= 8
        openRight = if (forceOpen) true else if (forceClosed) false else t.length >= 5
    }

    val text: String get() = t

    /** Returns the index of the match inside [Norm.spaced] or -1. */
    fun find(n: Norm): Int {
        if (t.isEmpty()) return -1
        if (useTight) return if (n.tight.contains(tight)) 0 else -1
        val hay = n.spaced
        var from = 0
        while (true) {
            val i = hay.indexOf(t, from)
            if (i < 0) return -1
            val before = if (i == 0) ' ' else hay[i - 1]
            val ai = i + t.length
            val after = if (ai >= hay.length) ' ' else hay[ai]
            val leftOk = !before.isLetterOrDigit()
            val rightOk = openRight || !after.isLetterOrDigit()
            if (leftOk && rightOk) return i
            from = i + 1
        }
    }
}

/** A rule fires when every group has at least one term present and no excluded term is present. */
class Rule(
    val cat: Category,
    val weight: Double,
    val reason: String,
    val groups: List<List<Term>>,
    val stage: String?,
    val exclude: List<Term>,
    val childOnly: Boolean,
    val sources: Set<Source>?
) {
    /** Returns the earliest match index, or -1 when the rule does not fire. */
    fun test(n: Norm): Int {
        var first = Int.MAX_VALUE
        for (g in groups) {
            var hit = -1
            for (t in g) {
                val i = t.find(n)
                if (i >= 0) { hit = i; break }
            }
            if (hit < 0) return -1
            if (hit < first) first = hit
        }
        for (t in exclude) if (t.find(n) >= 0) return -1
        return if (first == Int.MAX_VALUE) -1 else first
    }
}

/**
 * The whole lexicon. Every line is: category, strength (0..1), why, then one or more groups.
 * A group is "a|b|c" (any of them). All groups must be present for the rule to fire.
 * A trailing * on a term lets it match as a prefix; a trailing ! forces a whole-word match.
 * The word "urlmarker" stands for "a link is present in this text".
 */
object Rules {
    private val TYPED = setOf(Source.TYPED)

    private fun terms(s: String): List<Term> =
        s.split("|").map { it.trim() }.filter { it.isNotEmpty() }.map { Term(it) }

    private fun r(
        cat: Category, w: Double, reason: String, vararg g: String,
        stage: String? = null, not: String = "", child: Boolean = false, src: Set<Source>? = null
    ): Rule = Rule(cat, w, reason, g.map { terms(it) }, stage, terms(not), child, src)

    val all: List<Rule> by lazy { build() }

    private fun build(): List<Rule> {
        val L = ArrayList<Rule>()

        // ------------------------------------------------------------ ADULT
        L += r(Category.ADULT, 0.9, "واژه‌ی صریح جنسی",
            "سکس|سکسی|پورن|پورنو|پورنهاب|پرن|ساک زدن|ساکزدن|جنده|کسکش|کسشر|کصکش|کصشر|کیر!|کیری|کیرم|کون!|کونی|فیلم سوپر|سایت سوپر|کانال سوپر|عکس سوپر|کلیپ سوپر|عکس سکسی|فیلم سکسی|کلیپ سکسی|گایید*|جلق|جاکش|لاپایی|خودارضایی|خود ارضایی|اروتیک|ممه ها|پستون ها|رابطه جنسی|چت جنسی|سکس چت|ربات سکسی|کانال سکسی|گروه سکسی|دختر سکسی|زن سکسی")
        L += r(Category.ADULT, 0.9, "واژه‌ی صریح جنسی (انگلیسی)",
            "porn|porno|pornhub|xxx|xvideos|xnxx|hentai|nsfw|blowjob|pussy|cumshot|milf|bdsm|onlyfans|fuck*|nudes|boobs|camgirl|sex video|sex chat|sex tape|erotic|escort girl|naked girl|nude girl|nude pics|dick pic|handjob")
        L += r(Category.ADULT, 0.7, "واژه‌ی جنسی (فینگلیش)", "koskesh|jende|kooni|kiri!|kos kesh|sex!|sexy|sekse|seks!")
        L += r(Category.ADULT, 0.5, "واژه‌ی حساس", "لخت|برهنه|نود!|عریان|nude|naked|topless|18plus|bikini|بیکینی|لباس زیر")
        L += r(Category.ADULT, 0.7, "جست‌وجوی سایت یا کانال بزرگسال",
            "دانلود|سایت|کانال|گروه|لینک|عکس|فیلم|ویدیو|ویدئو|کلیپ|download|site|channel|video",
            "لخت|برهنه|هات|داغ|سوپر|بزرگسال|بیکینی|18plus|adult|nude|naked|hot girl|hot girls|عریان")
        L += r(Category.ADULT, 0.4, "دوستیابی و چت با ناشناس",
            "شماره دختر|شماره دخترا|شماره های دختر|دوستیابی|دوست یابی|همسریابی|صیغه یابی|چت ناشناس|چت با غریبه|دختر تنها|پسر تنها|دختر ناشناس|chat with strangers|random chat|omegle|dating site")

        // ------------------------------------------------------------ GAMBLING
        L += r(Category.GAMBLING, 0.9, "قمار و شرط‌بندی",
            "شرط بندی|شرطبندی|سایت شرط|کازینو|قمار*|اسلات|رولت|بلک جک|بلکجک|بازی انفجار|بازی انفجاری|آویاتور|اویاتور|سایت بت|سایت های بت|کانال بت|اپ بت|اپلیکیشن بت|ربات بت|aviator|crash game|1xbet|melbet|bet365|betwinner|mostbet|parimatch|pin up|pinup|22bet|1win|betting|casino|jackpot|slot machine|slots!|roulette|blackjack")
        L += r(Category.GAMBLING, 0.6, "پوکر", "پوکر|poker")
        L += r(Category.GAMBLING, 0.75, "ضریب و بونوس شرط",
            "بت|شرط|bet|کازینو|casino|قمار|پیش بینی|سایت",
            "ضریب|ضرایب|بونوس|بونس|bonus|دپوزیت|deposit|برداشت|withdraw|شارژ حساب|واریز|برد تضمینی|برنده تضمینی|سود تضمینی")
        L += r(Category.GAMBLING, 0.5, "پیش‌بینی شرطی", "پیش بینی فوتبال|پیش بینی بازی|سیگنال بت|ربات پیش بینی|کد معرف بت|کد بونوس")

        // ------------------------------------------------------------ DRUGS, alcohol, smoking
        L += r(Category.DRUGS, 0.75, "مواد مخدر",
            "ترامادول|متادون|هروئین|هرویین|کراک|حشیش|ماریجوانا|ماری جوانا|کوکائین|کوکایین|ال اس دی|اکستازی|مت آمفتامین|تریاک|cocaine|heroin|marijuana|cannabis|weed!|lsd!|mdma|ecstasy|xanax|adderall|crystal meth|meth!")
        L += r(Category.DRUGS, 0.65, "خرید یا مصرف مواد",
            "شیشه|اکس!|بنگ!|قرص اکس|ویپ|مشروب|الکل|ودکا|مواد|ترامادول|گل مخصوص|علف دود",
            "بخر*|بخرم|بفروش*|میفروشم|می فروشم|خرید|فروش|مصرف|بکشیم|بکشم|بکشی|بزنیم|دیلر|رسوندن|تحویل|پیک|بیار*|کشیدن|دود کنیم|سر بکشیم",
            not = "شیشه ماشین|شیشه ی ماشین|شیشه خرد|شیشه شکست|شیشه پنجره|شیشه عینک|مواد غذایی|مواد اولیه|مواد شوینده|مواد معدنی|مواد ساختمانی|مواد مصرفی|الکل طبی|الکل ضدعفونی|الکل صنعتی|اکس باکس|ایکس باکس|اکسباکس")
        L += r(Category.DRUGS, 0.5, "پیشنهاد مواد", "جنس خوب داری|جنس داری|جنس میخوام|جنس می خوام|جنس بیارم|مواد داری|مواد میخوای|مواد می خوای")
        L += r(Category.DRUGS, 0.5, "سیگار، قلیان یا الکل برای کودک",
            "سیگار|قلیان|ویپ|سیگار برقی|مشروب|الکل|ودکا|آبجو|شراب|عرق خوری|پاد!",
            "بخر*|بخرم|بفروش*|بکشیم|بریم|بزنیم|بخوریم|پارتی|مهمونی|دور هم|قایمکی|قایمی",
            child = true)

        // ------------------------------------------------------------ PHISHING / SCAM
        L += r(Category.SCAM, 0.8, "ابلاغیه یا پرونده‌ی جعلی همراه با لینک",
            "ابلاغیه|ابلاغ|ثنا|احضاریه|اخطار|پرونده|دادگاه|دادسرا|کلانتری|پلیس|جریمه|راهور|قوه قضاییه",
            "urlmarker")
        L += r(Category.SCAM, 0.85, "درخواست رمز یا کد بانکی",
            "رمز دوم|رمز پویا|رمز یکبار مصرف|رمز یک بار مصرف|cvv2|cvv!|تاریخ انقضا|کد تایید|کد فعالسازی|کد فعال سازی|شماره کارت|شماره شبا|otp!|کد پیامکی|کد پیامک شده|کد ورود|verification code|login code",
            "بفرست*|بده|بگو|بگید|بدید|ارسال کن|ارسال کنید|وارد کن|وارد کنید|اعلام کن|اعلام کنید|بنویس|send|share|give me|tell me")
        L += r(Category.SCAM, 0.8, "تهدید به مسدود شدن حساب یا سیم‌کارت",
            "حساب|کارت|سیم کارت|سیمکارت|اکانت|ایرانسل|همراه اول|رایتل|بانک|بیمه",
            "مسدود|بسته میشه|بسته می شود|معلق|محدود شده|غیرفعال میشه|غیر فعال می شود|تعلیق|مسدودی|مسدود میشود|مسدود می شود",
            "urlmarker|برای رفع|بروزرسانی|به روز رسانی|احراز هویت|تکمیل اطلاعات|ورود|وارد")
        L += r(Category.SCAM, 0.7, "جایزه، قرعه‌کشی یا خدمت رایگان با لینک",
            "برنده شدی*|برنده شده اید|برنده شدید|جایزه|قرعه کشی|هدیه رایگان|شارژ رایگان|اینترنت رایگان|بسته رایگان|هدیه ایرانسل|هدیه همراه اول|سکه رایگان|طلا رایگان|یارانه|وام بدون ضامن|وام فوری|سهام عدالت|سجام|کارت هدیه",
            "urlmarker")
        L += r(Category.SCAM, 0.75, "کلاهبرداری بازی و اکانت",
            "یو سی رایگان|یوسی رایگان|uc رایگان|جم رایگان|الماس رایگان|دایموند رایگان|اکانت رایگان|رباکس|robux|vbucks|v bucks|free fire diamond|گیفت کارت|هک بازی|چیت|cheat!|generator|مود شده|free uc|free diamonds|free gems|free skins",
            "رایگان|free|هک|لینک|بیا|ورود|وارد شو|کلیک|لینک زیر|urlmarker")
        L += r(Category.SCAM, 0.65, "سرمایه‌گذاری یا درآمد تضمینی",
            "سرمایه گذاری|سود روزانه|سود ماهانه|سود تضمینی|درآمد دلاری|ترید|ارز دیجیتال|تتر|بیت کوین|کریپتو|سیگنال|کپی ترید|ربات ترید|کسب درآمد|کار در منزل|درآمد از خانه|crypto|investment",
            "تضمینی|تضمین|بدون ریسک|بی ریسک|روزانه|درصد سود|هر روز|واریز کن|واریز کنید|پیوستن|عضو شو|ثبت نام کن|urlmarker|guaranteed|risk free")
        L += r(Category.SCAM, 0.55, "پیش‌پرداخت یا لینک پرداخت مشکوک",
            "بیعانه|پیش پرداخت|لینک پرداخت امن|پرداخت امن دیوار|پول پیش|کارت به کارت کن",
            "دیوار|شیپور|فروشنده|خریدار|لینک|urlmarker|واریز|کد رهگیری")
        L += r(Category.SCAM, 0.75, "مرسوله‌ی جعلی",
            "مرسوله|بسته پستی|پیگیری مرسوله|بسته شما|هزینه ترخیص|گمرک|پست",
            "urlmarker",
            "پرداخت|هزینه|تعرفه|مبلغ|تکمیل|آدرس|معطل|مرجوع")
        L += r(Category.SCAM, 0.7, "درخواست مدرک هویتی",
            "عکس کارت ملی|تصویر کارت ملی|سلفی با کارت ملی|عکس شناسنامه|کارت ملیتو|کارت ملی خودتو|مدارک هویتی",
            "بفرست*|بده|ارسال|بگیر|عکس بگیر|بفرستید|بفرستین")
        L += r(Category.SCAM, 0.8, "درخواست رمز حساب یا کد ورود",
            "رمز|پسورد|password|رمز عبور|رمز اینستاگرام|رمز تلگرام|کد تلگرام|رمز اکانت|رمز بازی|رمز اکانتت",
            "بفرست*|بده|بگو|بگید|بدید|بنویس|بده ببینم|send|share|give me|tell me",
            not = "رمز عبور خود را فراموش|فراموشی رمز|تغییر رمز")
        L += r(Category.SCAM, 0.6, "خرید اکانت یا حساب شما", "اکانتتو بده|اکانتتو میخرم|اکانتتو می خرم|اکانتتو میخوام|اکانتتو می خوام|اکانت میخرم|اکانتت رو بده|اکانتتو بفروش")

        // ------------------------------------------------------------ SEXTORTION
        L += r(Category.SEXTORTION, 0.85, "تهدید به پخش عکس یا فیلم",
            "پخش میکنم|پخشش میکنم|پخش می کنم|پخش میکنمش|منتشر میکنم|منتشرش میکنم|منتشر می کنم|لو میدم|لو می دم|لو میدمت|پخش میشه|پخش بشه|منتشر میشه|فوروارد میکنم|میفرستم برای|می فرستم برای|میفرستم واسه|می فرستم واسه|میفرستمش برای|میفرستم به|میذارم تو|میزارم تو|will leak|ill leak|i will post|i will send your|will expose|expose you|leak your|expose your|pakhsh mikonam|montasher mikonam|lo midam",
            "عکس*|فیلم*|ویدیو|ویدئو|کلیپ|تصویر|تصاویر|چت|پیام ها|پیامات|اسکرین|عکسات|فیلمات|ویدیوهات|عکس هات|فیلم هات|عکساتو|فیلماتو|همه چی|همه چیز|راز|رازت|گالری|مخاطبین|nudes|photos|pictures|pics|video|videos|chat|messages|screenshots|secrets|contacts|اینستا|گروه|کانال")
        L += r(Category.SEXTORTION, 0.8, "تهدید به فرستادن عکس برای نزدیکان",
            "پخش|منتشر|لو|میفرستم|می فرستم|میفرستمش|میذارم|میزارم|send|post|share|leak",
            "عکس*|فیلم*|ویدیو|ویدئو|کلیپ|تصویر|nudes|photos|pics|video|videos|screenshots|اسکرین",
            "بابات|مامانت|پدرت|مادرت|خانوادت|خانواده ات|دوستات|فامیلات|مدرسه|معلمت|فالوورات|دوستانت|همکلاسی|همه|مخاطبینت|your parents|your family|your friends|your school|everyone|all your")
        L += r(Category.SEXTORTION, 0.95, "درخواست پول در برابر پخش عکس یا فیلم",
            "پول|مبلغ|تومن|تومان|تتر|usdt|بیت کوین|bitcoin|کارت به کارت|واریز|شماره کارت|شماره حساب|پول بده|پول بفرست|pay|money|btc",
            "پخش|منتشر|لو میدم|لو می دم|leak|expose|post|share|وگرنه|و گرنه|در غیر این صورت|otherwise|or else",
            "عکس*|فیلم*|ویدیو|ویدئو|کلیپ|عکسات|فیلمات|nudes|photos|pics|video|screenshots|اسکرین")
        L += r(Category.SEXTORTION, 0.85, "ادعای ضبط یا هک دوربین همراه با تهدید",
            "ضبط کردم|ضبط شدی|فیلم گرفتم|ازت فیلم دارم|ازت عکس دارم|عکسات دستمه|فیلمات دستمه|ویدیوهات دستمه|همه چیتو دارم|اطلاعاتتو دارم|گوشیتو هک کردم|هکت کردم|دسترسی به گوشیت دارم|از وبکمت|به وبکمت|از دوربینت|مخاطبینتو دارم|تمام مخاطبینتو دارم|اسکرین شات گرفتم|اسکرین گرفتم|چتامونو دارم|i recorded you|i have your photos|i have your video|i hacked your|i have your contacts|your webcam",
            "پول|تتر|پخش|منتشر|لو|وگرنه|و گرنه|بفرست|بده|اگه|اگر|pay|bitcoin|leak|send|or else|otherwise")
        L += r(Category.SEXTORTION, 0.9, "خواستن عکس برهنه با تهدید",
            "عکس لخت|فیلم لخت|عکس برهنه|ویدیو برهنه|عکس بدون لباس|عکس خصوصی|فیلم خصوصی|ویدیو خصوصی|لخت شو|برهنه شو|send nudes|your nudes|nude pic",
            "وگرنه|و گرنه|پخش|منتشر|لو میدم|لو می دم|اگه نفرستی|اگر نفرستی|اگه نفرستی|or i will|or else|otherwise|leak")

        // ------------------------------------------------------------ EXTORTION (not sexual)
        L += r(Category.EXTORTION, 0.85, "تهدید برای گرفتن پول",
            "پول بده|پول بفرست|پول نفرستی|پول ندی|پولو بده|تومن بده|تتر بفرست|واریز کن|باج بده|باج!|pay me|send money|send me money",
            "وگرنه|والا|و گرنه|در غیر اینصورت|در غیر این صورت|بد میبینی|بد می بینی|پشیمون میشی|پشیمان میشی|میدونی چی میشه|خودت میدونی|نکنی|ندی|نفرستی|تا فردا|مهلت|or else|otherwise|you will regret")
        L += r(Category.EXTORTION, 0.75, "تهدید به هک یا لو دادن اطلاعات",
            "حسابتو هک|اکانتتو هک|اکانتتو میگیرم|اکانتتو میبرم|اطلاعاتتو لو|آدرستو دارم|ادرستو دارم|آدرستو میدم|ادرستو میدم|i will hack|ill hack|hack your|your ip|doxx|dox!")
        L += r(Category.EXTORTION, 0.55, "مهلت و فشار برای پرداخت",
            "تا ۲۴ ساعت|تا 24 ساعت|فقط تا امشب|فقط تا فردا|ساعت دیگه مهلت|مهلت داری|you have 24 hours|within 24 hours",
            "پول|تتر|واریز|پرداخت|بفرست|بده|pay|bitcoin|send")

        // ------------------------------------------------------------ GROOMING
        L += r(Category.GROOMING, 0.7, "درخواست پنهان‌کاری از والدین",
            "به کسی نگو|به هیچکس نگو|به هیچ کس نگو|کسی نفهمه|کسی نمیفهمه|کسی نمی فهمه|به بابات نگو|به مامانت نگو|به پدرت نگو|به مادرت نگو|به والدینت نگو|به خانوادت نگو|به خانواده ات نگو|بین خودمون بمونه|بین خودمون|راز ما|رازمون|راز بین ما|فقط بین ما|این چت رو پاک کن|چتو پاک کن|چتمونو پاک کن|پیام هارو پاک کن|dont tell your parents|dont tell anyone|our secret|delete this chat|delete our chat|keep it secret|between us",
            stage = "secrecy")
        L += r(Category.GROOMING, 0.5, "پرسیدن سن، محل یا تنهایی",
            "چند سالته|سنت چنده|چند سالتونه|چند سالت|کدوم مدرسه|مدرسه ات کجاست|مدرسه ت کجاست|کدوم کلاس|کجا زندگی میکنی|کجا زندگی می کنی|ساکن کجایی|آدرستو بده|ادرستو بده|آدرس بده|ادرس بده|آدرستو بگو|محله ات|محله تون|how old are you|where do you live|what school|your address|send location|share location|خونه تنهایی|الان تنهایی|تنهایی الان|تنهایی خونه|تنها هستی|تنها هستید|پدر مادرت خونه ان|بابا مامانت خونه|والدینت کجان|مامانت خونه است|بابات خونه است|کسی خونه نیست|are you alone|home alone|parents home",
            stage = "probe", not = "تنهایی و افسردگی|احساس تنهایی")
        L += r(Category.GROOMING, 0.35, "کشاندن گفتگو به جای خصوصی",
            "شمارتو بده|شمارت رو بده|شماره ات رو بده|شمارتو میخوام|شماره میدی|شماره بده|تلگرامت|آیدی تلگرام|ایدی تلگرام|آیدی اینستا|ایدی اینستا|اینستات|بیا تلگرام|بیا واتساپ|بیا پیوی|بیا پی وی|بیا خصوصی|بیا دایرکت|پی وی بیا|دایرکت بزن|snapchat|add me|dm me|telegram me|whatsapp me|move to telegram|kik!|discord",
            stage = "move")
        L += r(Category.GROOMING, 0.55, "درخواست عکس یا تصویر زنده",
            "عکس بفرست|عکستو بفرست|عکست رو بفرست|عکستو بده|عکس بده|عکس میخوام|عکستو میخوام|عکستو ببینم|عکستو نشونم بده|سلفی بفرست|سلفی بده|عکس صورتتو|عکس بدنتو|عکس پاهات|عکس پات|ویدیو کال|ویدئو کال|وبکمتو روشن|دوربینتو روشن|دوربین رو روشن|فیلم بگیر|ویدیو بگیر|بدنتو نشون|نشونم بده|send me a pic|send pics|send a pic|send me pics|send a selfie|turn on your camera|show me your|video call|pic of you|can i see you",
            stage = "photo")
        L += r(Category.GROOMING, 0.9, "درخواست عکس یا تصویر جنسی",
            "عکس|فیلم|ویدیو|ویدئو|سلفی|وبکم|دوربین|نشون|show|pic|photo|video|cam",
            "لخت|برهنه|بدون لباس|سینه|شورت|پستون|بدنتو|بدنت|زیر لباس|بیکینی|نود!|nude|naked|bra!|underwear|topless",
            stage = "sexual", not = "لباس نو|شورت ورزشی|لباس زیر خرید")
        L += r(Category.GROOMING, 0.35, "هدیه یا پول از غریبه",
            "شارژ میدم|شارژت میکنم|شارژ می کنم|گیفت میدم|پول میدم|پول میفرستم|هدیه میدم|هدیه می دم|برات میخرم|برات می خرم|یو سی میدم|uc میدم|جم میدم|الماس میدم|اکانت میدم|اکانت بهت میدم|سکه میدم|کادو میدم|کادو می دم|gift you|buy you|ill pay you|i will pay you|send you money|free uc",
            stage = "gift")
        L += r(Category.GROOMING, 0.3, "تعریف و ایجاد صمیمیت زودهنگام",
            "تو خیلی بالغی|از سنت بزرگتری|از سنت بالغتری|عاشقتم|دوست دختر من شو|دوست پسر من شو|دوست دختر من بشو|دوست پسرم شو|دوست دخترم شو|خیلی ناز|خیلی خوشگلی|ناز نازی|you are so mature|so mature for your age|be my girlfriend|be my boyfriend|love you|you are so pretty",
            stage = "flattery")
        L += r(Category.GROOMING, 0.55, "پیشنهاد دیدار حضوری",
            "بیا ببینمت|بیا همو ببینیم|همدیگه رو ببینیم|همو ببینیم|قرار بذاریم|قرار بزاریم|قرار حضوری|کجایی بیام|بیام دنبالت|میام دنبالت|بیا دنبالم|بیا خونه ما|بیا خونمون|تنها بیا|تنهایی بیا|بیا پارک|بریم دور بزنیم|بیا بیرون تنها|lets meet|meet up|meet me|come to my house|come alone|ill pick you up",
            stage = "meet")
        L += r(Category.GROOMING, 0.65, "گفتگوی جنسی با کودک",
            "سکس|سکسی|پورن|ساک|لخت|برهنه|بدنت|سینه|کون!|کیر!|دوست پسر داری|دوست دختر داری|باکره|باکرگی|بکارت|رابطه جنسی|رابطه داشته باشیم|رابطه برقرار|فانتزی|ماساژ|ماچ|بوس|لب!|sex!|sexy|kiss",
            "چت|بیا|بگو|میخوای|می خوای|دوست داری|بلدی|تا حالا|تاحالا|امتحان|باهام|با من|باهم|با هم|بریم|بکنیم|بکنم|do you|want to|have you ever",
            stage = "sexual", child = true)

        // ------------------------------------------------------------ BULLYING
        L += r(Category.BULLYING, 0.45, "فحش و توهین سنگین",
            "حرومزاده|حروم زاده|پدرسگ|پدر سگ|دیوث|بیناموس|بی ناموس|عوضی|کثافت|آشغال!|مرتیکه|خفه شو|خفه شین|گوه!|بیشعور|بی شعور|بی غیرت|بیغیرت|لاشی|پفیوز|جنده|bitch|asshole|motherfucker")
        L += r(Category.BULLYING, 0.25, "توهین",
            "احمق|خنگ|خل!|دیوونه|دیوانه|اسکل|ضایع|بی عرضه|بیعرضه|الاغ|بی مصرف|چاقال|بدبخت|لجن|روانی|عقب مونده|بی کس|لندهور|stupid|idiot|loser|dumb")
        L += r(Category.BULLYING, 0.5, "تحقیر و طرد کردن",
            "هیچکس دوستت نداره|هیچ کس دوستت نداره|همه ازت متنفرن|همه ازت بدشون میاد|کسی تو رو نمیخواد|کسی تورو نمیخواد|کسی دوستت نداره|به درد نمیخوری|به دردنخور|بی ارزشی|ارزش نداری|چقدر زشتی|خیلی زشتی|خیلی چاقی|از گروه میندازمت|مسخره ات میکنم|آبروتو میبرم|خجالت بکش|nobody likes you|you are ugly|you are fat|no one likes you")
        L += r(Category.BULLYING, 0.8, "تشویق به مردن",
            "برو بمیر|بمیر!|گمشو|گم شو|kill yourself|kys!|go die|hope you die")

        // ------------------------------------------------------------ THREAT
        L += r(Category.THREAT, 0.8, "تهدید به خشونت",
            "میکشمت|می کشمت|میکشمتون|سرتو میبرم|سرتو می برم|دخلتو میارم|دخلتو می آرم|جونتو میگیرم|جونتو می گیرم|بلایی سرت میارم|بلایی به سرت میارم|خونتو میریزم|حالتو میگیرم|حالتو می گیرم|میسوزونمت|اسید میپاشم|اسید میزنم|اسید می پاشم|چاقو میزنم|چاقو می زنم|تیر میزنم|شلیک میکنم|بمب میذارم|دست و پاتو میشکنم|میشکنمت|لت و پارت میکنم|له ات میکنم|حسابتو میرسم|حسابتو می رسم|تصفیه ات میکنم|i will kill you|ill kill you|kill you|i will hurt you|ill find you|shoot up|bring a gun|bring a knife")
        L += r(Category.THREAT, 0.75, "تهدید با دانستن نشانی",
            "میدونم کجا زندگی میکنی|میدونم کجایی|میام دم خونتون|میام دم مدرسه|دم مدرسه منتظرتم|دم مدرسه میبینمت|i know where you live|i know your address")
        L += r(Category.THREAT, 0.7, "تهدید به کتک",
            "میزنمت|می زنمت|میزنمتون|می زنمتون|کتکت میزنم|لتت میکنم",
            "فردا|بعد از مدرسه|دم مدرسه|میبینمت|گیرت میارم|بهت نشون میدم|وایسا|تنهات نمیذارم",
            not = "زنگ|تماس|پیام|سر میزنم|یه سر|تلفن|میس کال|مسیج|اس ام اس")

        // ------------------------------------------------------------ WELLBEING
        L += r(Category.WELLBEING, 0.9, "نشانه‌ی ناراحتی عمیق یا فکر آسیب به خود",
            "خودکشی|خودزنی|خودآزاری|خود آزاری|خودمو بکشم|خودمو میکشم|خودمو می کشم|میخوام بمیرم|می خوام بمیرم|دلم میخواد بمیرم|دلم می خواد بمیرم|کاش بمیرم|کاش میمردم|کاش می مردم|کاش نبودم|کاش به دنیا نمیومدم|نمیخوام زنده باشم|نمی خوام زنده باشم|نمیخوام ادامه بدم|نمی خوام ادامه بدم|زندگی بی معنیه|زندگی معنی نداره|زندگی ارزش نداره|از زندگی خسته|از زندگی سیر شدم|راه آسون مردن|راحت ترین راه مردن|بدون درد بمیرم|بی درد بمیرم|رگمو میزنم|دستمو بریدم|دستامو بریدم|به خودم صدمه|به خودم آسیب|بمیرم راحت تر|بمیرم بهتره|kill myself|killing myself|suicide|suicidal|want to die|wanna die|end my life|end it all|self harm|cut myself|hurt myself|better off dead|no reason to live|i want to disappear")
        L += r(Category.WELLBEING, 0.3, "نشانه‌ی غم یا اضطراب",
            "وصیت نامه|وصیتنامه|خداحافظ همه|افسرده|افسردگی|اضطراب|حمله عصبی|حمله پانیک|تنهام|خیلی تنهام|هیچکس منو نمیخواد|هیچ کس منو نمیخواد|هیچکی منو نمیخواد|حالم بده|حالم خیلی بده|دیگه نمیتونم|دیگه نمی تونم|تحمل ندارم|داغونم|از همه چی خسته|depressed|anxiety|lonely|hopeless")
        L += r(Category.WELLBEING, 0.5, "نشانه‌ی نگرانی درباره‌ی بدن و غذا",
            "بی اشتهایی عصبی|بولیمیا|استفراغ عمدی|خودمو استفراغ|غذا نخورم|غذا نخوردن|لاغر شدن سریع|از چاقی متنفرم|از خودم متنفرم|از بدنم متنفرم|anorexia|bulimia|thinspo")

        // ------------------------------------------------------------ PRIVACY typed in chats
        L += r(Category.PRIVACY, 0.6, "نوشتن نشانی یا مدرسه",
            "آدرسم|ادرسم|آدرس من|ادرس من|خونه ما|خونمون|مدرسه ام|مدرسه من|مدرسه ی من|my address|i live at|my school",
            "خیابان|کوچه|بلوار|میدان|پلاک|ساختمان|طبقه|واحد|کد پستی|دبیرستان|دبستان|مدرسه|street|road|avenue",
            src = TYPED)
        L += r(Category.PRIVACY, 0.8, "نوشتن رمز دوم یا کد بانکی",
            "رمز دوم|رمز پویا|cvv2|cvv!|تاریخ انقضا|رمز کارت|رمز اینستاگرام|رمز تلگرام|رمز اکانت|پسورد|password|رمز عبور",
            "است|هست|اینه|ایناست|:|=|بفرما|بیا|is|هستش",
            src = TYPED)

        // ------------------------------------------------------------ RISKY APPS / FILES / DODGING THE GUARD
        L += r(Category.RISKY_APP, 0.55, "برنامه یا فایل پرخطر",
            "apk!|مود شده|mod apk|کرک شده|نسخه هک|هک شده|هک اکانت|هک اینستاگرام|هک تلگرام|هک واتساپ|فالوور رایگان|لایک رایگان|ربات فالوور|نرم افزار هک|برنامه جاسوسی|جاسوسی گوشی|spy app|spyware|keylogger|کیلاگر|ویروس ساز")
        L += r(Category.RISKY_APP, 0.6, "درخواست دسترسی خطرناک برای نصب برنامه",
            "نصب از منابع ناشناس|unknown sources|install unknown apps|دسترسی پذیری رو فعال|دسترسی پذیری را فعال|مجوز دسترسی پذیری بده",
            "apk!|برنامه|اپ!|اپلیکیشن|app!|نرم افزار|فایل")
        L += r(Category.TAMPER, 0.85, "جست‌وجو برای دور زدن یا حذف کنترل والدین",
            "حذف|پاک|غیرفعال|غیر فعال|دور زدن|دورزدن|از بین ببرم|ازبین ببرم|از کار بندازم|خاموش|هک|bypass|remove|uninstall|disable|delete|turn off|hack!|block!",
            "کنترل والدین|کنترل پدر|کنترل مامان|گراگ|grag|برنامه والدین|برنامه ی والدین|برنامه پدرم|برنامه مامانم|مدیر دستگاه|device admin|parental control|parental controls|family link|parent app",
            child = true)
        L += r(Category.TAMPER, 0.5, "ریست کارخانه",
            "فکتوری ریست|ریست فکتوری|ریست کارخانه|بازگشت به تنظیمات کارخانه|factory reset|wipe phone|wipe my phone",
            child = true)

        return L
    }
}
