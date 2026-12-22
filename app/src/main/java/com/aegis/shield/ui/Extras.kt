package com.aegis.shield.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aegis.shield.HelperActivity
import com.aegis.shield.billing.License
import com.aegis.shield.billing.LicenseConfig
import com.aegis.shield.billing.LicenseKind
import com.aegis.shield.billing.MyketBilling
import com.aegis.shield.data.Bus
import com.aegis.shield.data.GuardEvent
import com.aegis.shield.data.Role
import com.aegis.shield.ui.theme.*
import com.aegis.shield.util.Fa
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- paywall

private fun priceText(shown: String?, fallback: Long): String =
    if (!shown.isNullOrBlank()) Fa.digits(shown) else Fa.toman(fallback) + " تومان"

@Composable
fun PaywallScreen() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        MyketBilling.connect(ctx) {
            MyketBilling.loadPrice(ctx)
            MyketBilling.restore(ctx)
        }
    }
    VeroBackground(Gold) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GlassCard(tint = Gold) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AndroidView(factory = { c -> MascotView(c).also { it.mood = MascotMood.HAPPY } }, modifier = Modifier.size(120.dp))
                    Text("ماه رایگانت تمام شد", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "برای اینکه سروش همچنان مراقب باشد، یکی از اشتراک‌ها را از مایکت بخر. بعد از پرداخت، خودکار فعال می‌شود.",
                        color = TextSecondary, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("اشتراک یک‌ماهه: " + priceText(MyketBilling.priceMonth, LicenseConfig.FALLBACK_MONTH), color = Turquoise, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    GlassButton(if (MyketBilling.busy) "در حال اتصال به مایکت…" else "خرید یک‌ماهه", Turquoise, enabled = !MyketBilling.busy) {
                        MyketBilling.buy(ctx, LicenseConfig.SKU_MONTH)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("اشتراک سه‌ماهه: " + priceText(MyketBilling.price3Month, LicenseConfig.FALLBACK_3MONTH), color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("(ماهی ۵۰ هزار تومان؛ ۳۰ هزار تومان صرفه‌جویی)", color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    GlassButton("خرید سه‌ماهه", Gold, enabled = !MyketBilling.busy) {
                        MyketBilling.buy(ctx, LicenseConfig.SKU_3MONTH)
                    }
                    Spacer(Modifier.height(10.dp))
                    GlassButton("پرداخت کردم؛ بررسی کن", Lapis) {
                        MyketBilling.connect(ctx) { MyketBilling.restore(ctx) }
                    }
                    MyketBilling.message?.let {
                        Text(it, color = Amber, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                    }
                    Text("تا زمان پرداخت، محافظ متوقف است.", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
    }
}

@Composable
fun LicenseBanner() {
    val ctx = LocalContext.current
    val tick = Bus.tick
    val st = remember(tick) { License.status(ctx) }
    val text = when (st.kind) {
        LicenseKind.TRIAL -> "ماه رایگان: " + Fa.num(st.daysLeft) + " روز مانده"
        LicenseKind.PAID -> "اشتراک فعال: " + Fa.num(st.daysLeft) + " روز مانده"
        LicenseKind.EXPIRED -> "اشتراک تمام شده"
    }
    val soon = st.daysLeft <= 7
    GlassCard(tint = if (soon) Amber else Turquoise) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (soon) {
                Text(
                    "تمدید از مایکت", color = Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { MyketBilling.connect(ctx) { MyketBilling.buy(ctx, LicenseConfig.SKU_MONTH) } }.padding(6.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Soroush companion

@Composable
fun MascotCompanion(role: String, events: List<GuardEvent>) {
    val tips = when (role) {
        Role.CHILD -> listOf(
            "هر وقت چیز عجیبی دیدی، به یک بزرگ‌تر مورد اعتماد بگو 💛",
            "اگر کسی اذیتت کرد، تقصیر تو نیست. «کار نیک از خانه شروع می‌شود؛ راست‌گویی هم.» 🛡️",
            "عکس خصوصی‌ات را برای هیچ غریبه‌ای نفرست 🌿"
        )
        Role.PARENT -> listOf(
            "گزارش شبانه ساعت ۲۱:۳۰ می‌رسد 🌙",
            "رمز والد را فقط خودتان بدانید 🔑",
            "اگر گزارشی نرسید، شاید محافظ خاموش شده؛ با فرزندتان حرف بزنید ⚠️"
        )
        else -> listOf(
            "«دوست آن باشد که گیرد دست دوست»؛ من هم مراقبم 🌿",
            "قبل از هر پرداخت بزرگ، یک نفس بکش 💸",
            "رمز دوم و کد پیامکی را به هیچ‌کس نگو 🔑"
        )
    }
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(7000); i++ } }
    val latest = events.firstOrNull { it.category != "LINKED" && it.category != "REPORT" }
    val recent = latest != null && System.currentTimeMillis() - latest.time < 120_000L
    val mood = if (recent) MascotMood.STOP else MascotMood.HAPPY
    val text = if (recent) "همین الان چیز مشکوکی دیدم؛ حواسم هست 🛡️" else tips[i % tips.size]
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AndroidView(factory = { c -> MascotView(c) }, update = { it.mood = mood }, modifier = Modifier.size(84.dp))
            Column(Modifier.weight(1f)) {
                Text("سروش", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(text, color = TextPrimary, fontSize = 14.sp, lineHeight = 22.sp)
            }
        }
    }
}

// ---------------------------------------------------------------- nightly report card (parent)

@Composable
fun ReportCard(events: List<GuardEvent>) {
    val reports = events.filter { it.category == "REPORT" }.groupBy { it.who }.map { it.value.first() }
    GlassCard(tint = Turquoise) {
        Text("گزارش شبانه", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        if (reports.isEmpty()) Text("اولین گزارش امشب ساعت ۲۱:۳۰ می‌رسد.", color = TextSecondary, fontSize = 13.sp)
        reports.forEach { r ->
            Text(r.who + " — " + Fa.dateTime(r.time), color = Turquoise, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            r.detail.split("؛").forEach { Text("• " + Fa.digits(it.trim()), color = TextPrimary, fontSize = 13.sp, lineHeight = 20.sp) }
            if (System.currentTimeMillis() - r.time > 30L * 3600_000L) {
                Text("⚠️ گزارش دیشب نرسید؛ شاید محافظ خاموش شده.", color = Amber, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- decision helper entry

@Composable
fun DecisionCard() {
    val ctx = LocalContext.current
    GlassCard(tint = Gold, onClick = { ctx.startActivity(Intent(ctx, HelperActivity::class.java)) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AndroidView(factory = { c -> MascotView(c).also { it.mood = MascotMood.THINKING } }, modifier = Modifier.size(64.dp))
            Column(Modifier.weight(1f)) {
                Text("از سروش بپرس", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("دودلی؟ پیامی آمده که نمی‌دانی جوابش را چه بدهی؟ با هم می‌سنجیم.", color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
    }
}
