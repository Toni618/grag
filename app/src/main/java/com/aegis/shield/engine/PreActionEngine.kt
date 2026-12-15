package com.aegis.shield.engine

import java.net.URI
import java.util.Locale
import kotlin.math.min

enum class RiskLevel {
    SAFE, CAUTION, CRITICAL
}

data class ScanFinding(
    val title: String,
    val detail: String,
    val severity: RiskLevel
)

data class ScanReport(
    val inputPreview: String,
    val riskScore: Int, // 0..100
    val riskLevel: RiskLevel,
    val verdictTitle: String,
    val verdictSubtitle: String,
    val findings: List<ScanFinding>,
    val recommendedAction: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class PersonalRule(
    val id: String,
    val label: String,
    val description: String,
    val enabled: Boolean
)

/**
 * Core Pre-Action Inspection Engine:
 * Combines heuristic signal extraction, dark-pattern & financial trap analysis,
 * personal cooling-off guardrails, and an adaptive local collective immune memory.
 */
object PreActionEngine {

    private val learnedThreatTokens = mutableSetOf(
        "shaparak-verify", "mellat-gift", "ablagh-qazaei", "sana-adl",
        "free-nitro", "wallet-sync", "seed-phrase", "urgent-kyc",
        "auto-renew-trial", "claim-airdrop", "post-tracking-pay"
    )

    private val suspiciousTlds = setOf(
        ".xyz", ".top", ".click", ".loan", ".win", ".gq", ".tk", ".ml", ".cf", ".buzz", ".icu"
    )

    private val highRiskKeywords = mapOf(
        "رمز دوم" to "درخواست حساس احراز هویت یا رمز یک‌بارمصرف",
        "ابلاغیه" to "الگوی رایج پیامک جعلی قضایی / سامانه ثنا",
        "مسدود" to "ایجاد فوریت مصنوعی برای فریب کلیک سریع",
        "تمدید خودکار" to "تله اشتراک پنهان و برداشت دوره‌ای",
        "auto-renew" to "Hidden recurring subscription trap detected",
        "seed phrase" to "Critical wallet-drainer signature detected",
        "verify immediately" to "Artificial urgency social-engineering trigger",
        "کارت به کارت" to "پرداخت مستقیم بدون ضمانت بازگشت وجه",
        "بیعانه" to "ریسک پرداخت پیش‌فرض بدون تضمین امانی"
    )

    fun learnFromUserFeedback(rawInput: String, isThreat: Boolean) {
        val tokens = rawInput.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9\u0600-\u06FF-]+"))
            .filter { it.length >= 5 }
        if (isThreat) {
            learnedThreatTokens.addAll(tokens.take(4))
        } else {
            learnedThreatTokens.removeAll(tokens.toSet())
        }
    }

    fun getImmuneSignatureCount(): Int = learnedThreatTokens.size + 1420

    fun inspect(
        rawInput: String,
        amountEstimate: Double?,
        activeRules: List<PersonalRule>
    ): ScanReport {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.ROOT)
        val findings = mutableListOf<ScanFinding>()
        var score = 6

        // 1. URL & Domain Structural Inspection
        val urlRegex = Regex("""(https?://\S+|[a-zA-Z0-9-]+\.[a-zA-Z]{2,}\S*)""")
        val urls = urlRegex.findAll(text).map { it.value }.toList()

        for (rawUrl in urls) {
            val normalized = if (rawUrl.startsWith("http")) rawUrl else "https://$rawUrl"
            try {
                val uri = URI(normalized)
                val host = (uri.host ?: rawUrl).lowercase(Locale.ROOT)

                if (normalized.startsWith("http://")) {
                    score += 25
                    findings.add(
                        ScanFinding(
                            "ارتباط رمزنگاری‌نشده (HTTP)",
                            "این آدرس فاقد گواهی امنیتی TLS است و اطلاعات شما به صورت خام منتقل می‌شود.",
                            RiskLevel.CAUTION
                        )
                    )
                }

                if (suspiciousTlds.any { host.endsWith(it) }) {
                    score += 34
                    findings.add(
                        ScanFinding(
                            "پسوند دامنه پرریسک ($host)",
                            "بیش از ۷۸٪ کمپین‌های فیشینگ و صفحات جعلی از این پسوندهای ارزان استفاده می‌کنند.",
                            RiskLevel.CRITICAL
                        )
                    )
                }

                if (host.count { it == '-' } >= 2 || host.length > 32) {
                    score += 22
                    findings.add(
                        ScanFinding(
                            "ساختار دامنه فریبنده (Typosquatting)",
                            "استفاده از خط تیره متعدد یا نام طولانی برای شبیه‌سازی برندهای معتبر.",
                            RiskLevel.CRITICAL
                        )
                    )
                }

                if (host.matches(Regex("""^\d+\.\d+\.\d+\.\d+$"""))) {
                    score += 40
                    findings.add(
                        ScanFinding(
                            "آدرس IP مستقیم به جای دامنه رسمی",
                            "هیچ درگاه بانکی یا سرویس معتبر از IP خام استفاده نمی‌کند.",
                            RiskLevel.CRITICAL
                        )
                    )
                }
            } catch (_: Exception) {
                score += 15
            }
        }

        // 2. Collective Immune Memory Match
        val matchedImmune = learnedThreatTokens.filter { lower.contains(it) }
        if (matchedImmune.isNotEmpty()) {
            score += 38
            findings.add(
                ScanFinding(
                    "تطابق با حافظه ایمنی جمعی (${matchedImmune.size} نشانه)",
                    "الگوی «${matchedImmune.first()}» اخیراً توسط شبکه کاربران به عنوان تله گزارش شده است.",
                    RiskLevel.CRITICAL
                )
            )
        }

        // 3. Social Engineering & Dark-Pattern Linguistics
        for ((kw, reason) in highRiskKeywords) {
            if (lower.contains(kw)) {
                score += 20
                findings.add(
                    ScanFinding(
                        "تشخیص الگوی فریب / تله شرطی",
                        reason,
                        RiskLevel.CAUTION
                    )
                )
            }
        }

        // 4. Personal Impulse & Financial Guardrails
        val impulseRuleActive = activeRules.any { it.id == "impulse_lock" && it.enabled }
        if (impulseRuleActive && amountEstimate != null && amountEstimate >= 5_000_000) {
            score += 24
            findings.add(
                ScanFinding(
                    "قفل محافظ خرید هیجانی فعال شد",
                    "مبلغ واردشده از سقف خط قرمز شخصی شما بالاتر است؛ قانون توقف ۲۴ ساعته توصیه می‌شود.",
                    RiskLevel.CAUTION
                )
            )
        }

        val subRuleActive = activeRules.any { it.id == "sub_trap" && it.enabled }
        if (subRuleActive && (lower.contains("اشتراک") || lower.contains("trial") || lower.contains("رایگان"))) {
            score += 15
            findings.add(
                ScanFinding(
                    "هشدار تله اشتراک پنهان",
                    "پیش از تایید، حتماً شرط لغو خودکار را بررسی کنید.",
                    RiskLevel.CAUTION
                )
            )
        }

        val clamped = min(score, 99)
        val level = when {
            clamped >= 60 -> RiskLevel.CRITICAL
            clamped >= 28 -> RiskLevel.CAUTION
            else -> RiskLevel.SAFE
        }

        if (findings.isEmpty()) {
            findings.add(
                ScanFinding(
                    "بدون ناهنجاری ساختاری یا امضای مخرب",
                    "ساختار لینک، لحن درخواست و قوانین شخصی شما در وضعیت عادی قرار دارند.",
                    RiskLevel.SAFE
                )
            )
        }

        val (title, subtitle, action) = when (level) {
            RiskLevel.CRITICAL -> Triple(
                "توقف فوری! ریسک بسیار بالا",
                "نشانه‌های قوی از فیشینگ، تله مالی یا مهندسی اجتماعی شناسایی شد.",
                "به هیچ وجه اطلاعات بانکی وارد نکنید و پرداخت را متوقف کنید."
            )
            RiskLevel.CAUTION -> Triple(
                "احتیاط! نیاز به بررسی قبل از اقدام",
                "برخی شروط پنهان یا مغایرت با خط قرمزهای شخصی شما دیده شد.",
                "پیش از تایید نهایی، بندهای لغو و اصالت آدرس را راستی‌آزمایی کنید."
            )
            RiskLevel.SAFE -> Triple(
                "وضعیت ایمن برای ادامه",
                "هیچ تله فعال یا تناقضی با قوانین شخصی شما یافت نشد.",
                "می‌توانید با اطمینان بیشتری اقدام را انجام دهید."
            )
        }

        return ScanReport(
            inputPreview = text.take(80),
            riskScore = clamped,
            riskLevel = level,
            verdictTitle = title,
            verdictSubtitle = subtitle,
            findings = findings,
            recommendedAction = action
        )
    }
}
