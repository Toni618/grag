package com.aegis.shield.engine

import java.util.Locale
import kotlin.math.max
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
 * Manual inspection of a pasted link or message (citizen screen and decision helper).
 * It reuses the same on-device rules as the always-on guard.
 */
object PreActionEngine {

    fun inspect(
        rawInput: String,
        amountEstimate: Double?,
        activeRules: List<PersonalRule>
    ): ScanReport {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.ROOT)
        val findings = mutableListOf<ScanFinding>()
        var score = 6

        val verdicts = ContentGuard.evaluateAll(text, Source.MESSAGE)
        for (v in verdicts.take(4)) {
            val sev = if (v.score >= 60) RiskLevel.CRITICAL else RiskLevel.CAUTION
            val host = if (!v.host.isNullOrBlank()) " (" + v.host + ")" else ""
            findings.add(ScanFinding(v.category.fa + host, v.reasons.joinToString("؛ "), sev))
            score = max(score, v.score)
        }

        for (u in UrlIntel.find(text)) {
            val res = UrlIntel.analyze(u)
            if (res.cat == Category.NONE && res.score >= 0.2) {
                findings.add(ScanFinding("نشانه‌ی ضعیف در آدرس (" + res.host + ")", res.reasons.joinToString("؛ "), RiskLevel.CAUTION))
                score = max(score, (res.score * 100).toInt())
            }
        }

        val impulse = activeRules.any { it.id == "impulse_lock" && it.enabled }
        if (impulse && amountEstimate != null && amountEstimate >= 5_000_000) {
            score += 24
            findings.add(ScanFinding("قفل خرید هیجانی", "مبلغ از سقف شخصی شما بالاتر است؛ قانون توقف ۲۴ ساعته توصیه می‌شود.", RiskLevel.CAUTION))
        }
        val sub = activeRules.any { it.id == "sub_trap" && it.enabled }
        if (sub && (lower.contains("اشتراک") || lower.contains("trial") || lower.contains("رایگان"))) {
            score += 15
            findings.add(ScanFinding("هشدار تله‌ی اشتراک", "پیش از تایید، شرط لغو خودکار را بررسی کنید.", RiskLevel.CAUTION))
        }

        val clamped = min(score, 99)
        val level = when {
            clamped >= 60 -> RiskLevel.CRITICAL
            clamped >= 28 -> RiskLevel.CAUTION
            else -> RiskLevel.SAFE
        }
        if (findings.isEmpty()) {
            findings.add(ScanFinding("نشانه‌ی خطر دیده نشد", "ساختار لینک و لحن پیام در وضعیت عادی است. این بررسی جای احتیاط را نمی‌گیرد.", RiskLevel.SAFE))
        }

        val (title, subtitle, action) = when (level) {
            RiskLevel.CRITICAL -> Triple(
                "توقف! خطر بالا",
                "نشانه‌های قوی از فریب، تهدید یا تله‌ی مالی دیده شد.",
                "اطلاعات بانکی وارد نکنید، پولی نفرستید و پاسخ ندهید."
            )
            RiskLevel.CAUTION -> Triple(
                "احتیاط؛ پیش از اقدام بررسی کنید",
                "چند نشانه‌ی مشکوک دیده شد.",
                "پیش از تایید نهایی، اصالت فرستنده و آدرس را از راه رسمی راستی‌آزمایی کنید."
            )
            RiskLevel.SAFE -> Triple(
                "نشانه‌ی خطر جدی دیده نشد",
                "الگوی شناخته‌شده‌ی خطر پیدا نشد.",
                "با احتیاط معمول ادامه دهید."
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
