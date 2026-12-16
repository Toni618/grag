package com.aegis.shield.engine

import java.util.Locale

data class Advice(
    val level: RiskLevel,
    val score: Int,
    val title: String,
    val points: List<String>,
    val questions: List<String>
)

/**
 * On-device decision helper (no network, no API). It scores a decision or payment
 * with explainable signals: scam patterns, urgency, secrecy, one-time codes and amount.
 */
object DecisionAdvisor {
    private val URGENCY = listOf("همین الان", "فوری", "آخرین فرصت", "فقط تا امشب", "urgent", "limited time", "last chance")
    private val SECRECY = listOf("به کسی نگو", "محرمانه", "کسی نفهمه")
    private val CODES = listOf("رمز دوم", "رمز پویا", "کد تایید", "کد تأیید", "otp", "cvv2")

    fun advise(text: String, amountToman: Long?): Advice {
        val rules = listOf(
            PersonalRule("impulse_lock", "قفل تصمیم هیجانی", "", true),
            PersonalRule("sub_trap", "تله اشتراک", "", true)
        )
        val rep = PreActionEngine.inspect(text, amountToman?.toDouble(), rules)
        val lower = text.lowercase(Locale.ROOT).replace('\u200c', ' ')
        var score = rep.riskScore
        val points = mutableListOf<String>()
        rep.findings.take(3).forEach { points.add(it.title) }

        if (URGENCY.any { lower.contains(it) }) { score += 15; points.add("فشار زمانی: کلاهبردارها عجله می‌اندازند") }
        if (SECRECY.any { lower.contains(it) }) { score += 15; points.add("درخواست پنهان‌کاری") }
        if (CODES.any { lower.contains(it) }) { score += 25; points.add("درخواست رمز یا کد: هرگز به کسی نده") }
        if (amountToman != null) {
            when {
                amountToman >= 50_000_000L -> { score += 20; points.add("مبلغ خیلی بالاست") }
                amountToman >= 5_000_000L -> { score += 12; points.add("مبلغ قابل‌توجه است") }
                amountToman >= 500_000L -> { score += 5 }
            }
        }
        score = score.coerceIn(0, 99)
        val level = when {
            score >= 70 -> RiskLevel.CRITICAL
            score >= 40 -> RiskLevel.CAUTION
            else -> RiskLevel.SAFE
        }
        val title = when (level) {
            RiskLevel.CRITICAL -> "نکن؛ این تصمیم خطرناک است"
            RiskLevel.CAUTION -> "صبر کن و بیشتر بررسی کن"
            RiskLevel.SAFE -> "نشانه‌ی خطر جدی دیده نشد"
        }
        val questions = mutableListOf(
            "مقصد یا فروشنده را از راه رسمی تأیید کرده‌ای؟",
            "اگر این پول برنگردد، تحملش را داری؟",
            "فردا هم همین تصمیم را می‌گیری؟ (قانون ۲۴ ساعت)"
        )
        if (level == RiskLevel.SAFE && points.isEmpty()) points.add("الگوی کلاهبرداری شناخته‌شده‌ای پیدا نشد")
        return Advice(level, score, title, points, questions)
    }
}
