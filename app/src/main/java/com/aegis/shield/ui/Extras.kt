package com.aegis.shield.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aegis.shield.billing.License
import com.aegis.shield.billing.LicenseKind
import com.aegis.shield.billing.MyketBilling
import com.aegis.shield.data.Bus
import com.aegis.shield.data.GuardEvent
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Advice
import com.aegis.shield.engine.DecisionAdvisor
import com.aegis.shield.engine.RiskLevel
import com.aegis.shield.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- paywall

@Composable
fun PaywallScreen() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        MyketBilling.connect(ctx) {
            MyketBilling.loadPrice(ctx)
            MyketBilling.restore(ctx)
        }
    }
    VeroBackground(Rose) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GlassCard(tint = Rose) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AndroidView(
                        factory = { c -> MascotView(c).also { it.mood = MascotMood.STOP } },
                        modifier = Modifier.size(130.dp)
                    )
                    Text("دوره‌ی رایگان یک‌ماهه تمام شد", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "برای ۳۰ روز دیگر محافظت، بسته‌ی یک‌ماهه‌ی GRAG را از مایکت تهیه کنید. پس از تأیید پرداخت، دسترسی فعال می‌شود؛ تمدید ماه بعد دستی است.",
                        color = TextSecondary, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center
                    )
                    val price = MyketBilling.price
                    if (!price.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(price, color = Mint, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(16.dp))
                    GlassButton(if (MyketBilling.busy) "در حال اتصال به مایکت…" else "پرداخت از مایکت", Mint, enabled = !MyketBilling.busy) {
                        MyketBilling.buy(ctx)
                    }
                    Spacer(Modifier.height(8.dp))
                    GlassButton("پرداخت کردم؛ بررسی کن", Violet) {
                        MyketBilling.connect(ctx) { MyketBilling.restore(ctx) }
                    }
                    MyketBilling.message?.let {
                        Text(it, color = Amber, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                    }
                    Text(
                        "تا زمان پرداخت، محافظ متوقف است.",
                        color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                    )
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
        LicenseKind.TRIAL -> "دوره‌ی رایگان: " + st.daysLeft + " روز مانده"
        LicenseKind.PAID -> "دسترسی فعال: " + st.daysLeft + " روز مانده"
        LicenseKind.EXPIRED -> "دوره‌ی دسترسی تمام شده"
    }
    val soon = st.daysLeft <= 7
    GlassCard(tint = if (soon) Amber else Mint) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (soon) {
                Text(
                    "تمدید از مایکت", color = Amber, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { MyketBilling.connect(ctx) { MyketBilling.buy(ctx) } }.padding(6.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- mascot companion

@Composable
fun MascotCompanion(role: String, events: List<GuardEvent>) {
    val tips = when (role) {
        Role.CHILD -> listOf(
            "هر وقت چیز عجیبی دیدی، به والدینت بگو 💛",
            "تو مقصر نیستی اگه کسی اذیتت کنه 🛡️",
            "عکس خصوصی‌ات رو برای هیچ غریبه‌ای نفرست 🌿"
        )
        Role.PARENT -> listOf(
            "گزارش شبانه رو ساعت ۲۱:۳۰ می‌فرستم 🌙",
            "کد پیوند رو فقط به فرزندت بده 🔑",
            "اگه گزارش نرسید، یعنی شاید محافظ خاموش شده ⚠️"
        )
        else -> listOf(
            "من مراقبم؛ هر چیز مشکوکی ببینم بهت می‌گم 🐾",
            "قبل از هر پرداخت بزرگ، یک نفس بکش 💸",
            "رمز دوم و کد پیامکی رو به هیچ‌کس نده 🔑"
        )
    }
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(7000)
            i++
        }
    }
    val latest = events.firstOrNull { it.category != "LINKED" && it.category != "REPORT" }
    val recent = latest != null && System.currentTimeMillis() - latest.time < 120_000L
    val mood = if (recent) MascotMood.STOP else MascotMood.HAPPY
    val text = if (recent) "الان یه چیز مشکوک دیدم؛ حواسم هست 🛡️" else tips[i % tips.size]
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AndroidView(
                factory = { c -> MascotView(c) },
                update = { it.mood = mood },
                modifier = Modifier.size(84.dp)
            )
            Text(text, color = TextPrimary, fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.weight(1f))
        }
    }
}

// ---------------------------------------------------------------- parent report card

@Composable
fun ReportCard(events: List<GuardEvent>) {
    val reports = events.filter { it.category == "REPORT" }.groupBy { it.who }.map { it.value.first() }
    GlassCard(tint = Violet) {
        Text("گزارش شبانه", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        if (reports.isEmpty()) Text("اولین گزارش امشب ساعت ۲۱:۳۰ می‌رسد.", color = TextSecondary, fontSize = 13.sp)
        reports.forEach { r ->
            val f = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(r.time))
            Text(r.who + " — " + f, color = Mint, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            r.detail.split("؛").forEach { Text("• " + it.trim(), color = TextPrimary, fontSize = 13.sp, lineHeight = 20.sp) }
            if (System.currentTimeMillis() - r.time > 30L * 3600_000L) {
                Text("⚠️ گزارش دیشب نرسید؛ شاید محافظ خاموش شده.", color = Amber, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- decision helper

@Composable
fun DecisionCard() {
    var text by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var advice by remember { mutableStateOf<Advice?>(null) }
    GlassCard(tint = Amber) {
        Text("تصمیم‌یار", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            "برای پرداخت یا تصمیم مهم، قبل از انجامش اینجا بپرس. همه‌چیز روی گوشی خودت بررسی می‌شود.",
            color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
        )
        Spacer(Modifier.height(10.dp))
        GlassField(text, { text = it }, "چه تصمیمی داری؟ (متن، لینک، پیشنهاد)")
        Spacer(Modifier.height(8.dp))
        GlassField(amount, { amount = it.filter { c -> c.isDigit() } }, "مبلغ به تومان (اختیاری)", KeyboardOptions(keyboardType = KeyboardType.Number))
        Spacer(Modifier.height(10.dp))
        GlassButton("نظر بده", Amber, enabled = text.isNotBlank()) {
            advice = DecisionAdvisor.advise(text, amount.toLongOrNull())
        }
        advice?.let { a ->
            val col = when (a.level) { RiskLevel.SAFE -> Mint; RiskLevel.CAUTION -> Amber; RiskLevel.CRITICAL -> Danger }
            Spacer(Modifier.height(12.dp))
            Text(a.title + " (" + a.score + "٪)", color = col, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            a.points.forEach { Text("• " + it, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
            Text("قبل از تصمیم از خودت بپرس:", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
            a.questions.forEach { Text("؟ " + it, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 3.dp)) }
        }
    }
}
