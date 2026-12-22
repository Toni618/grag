package com.aegis.shield.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aegis.shield.data.Bus
import com.aegis.shield.data.GuardEvent
import com.aegis.shield.data.Prefs
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.ContentGuard
import com.aegis.shield.engine.GuardActions
import com.aegis.shield.engine.PreActionEngine
import com.aegis.shield.engine.RiskLevel
import com.aegis.shield.engine.Source
import com.aegis.shield.service.GuardForegroundService
import com.aegis.shield.ui.theme.*
import com.aegis.shield.util.Perms
import com.aegis.shield.util.Fa
import com.aegis.shield.engine.Copy
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ------------------------------------------------------------------ helpers

private fun catOf(name: String): Category =
    try { Category.valueOf(name) } catch (e: Exception) { Category.NONE }

private fun sevColor(c: Category): Color = when {
    c.severity >= 4 -> Danger
    c.severity >= 2 -> Amber
    c == Category.LINKED -> Mint
    else -> TextSecondary
}

private fun fmt(t: Long): String = Fa.dateTime(t)

@Composable
private fun Page(accent: Color, content: @Composable ColumnScope.() -> Unit) {
    VeroBackground(accent) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
private fun SmallLink(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
        Text(
            text, color = TextSecondary, fontSize = 13.sp,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickableNoRipple(onClick).padding(8.dp)
        )
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(onClick = onClick))

// ------------------------------------------------------------------ role picker

@Composable
fun RoleScreen(onPick: (String) -> Unit) {
    Page(Gold) {
        Spacer(Modifier.height(10.dp))
        VeroLogo(84)
        Text("گراگ", color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold)
        Text(
            "نگهبان همیشه‌بیدار خانواده؛ تشخیص کاملاً روی خود گوشی انجام می‌شود.",
            color = TextSecondary, fontSize = 14.sp
        )
        Spacer(Modifier.height(6.dp))
        RoleCard("شهروند", "از خودتان در برابر لینک جعلی، کلاهبرداری و اخاذی جنسی مراقبت کنید.", Icons.Rounded.VerifiedUser, Mint) { onPick(Role.CITIZEN) }
        RoleCard("والد", "هشدارهای دقیق و خوانای ایمنی فرزندتان با پیامک به شما می‌رسد.", Icons.Rounded.SupervisorAccount, Violet) { onPick(Role.PARENT) }
        RoleCard("فرزند", "سروش، همراه مهربانی که مراقب توست و اگر خطری باشد، خانواده باخبر می‌شود.", Icons.Rounded.ChildCare, Sky) { onPick(Role.CHILD) }
    }
}

@Composable
private fun RoleCard(title: String, desc: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, onClick: () -> Unit) {
    GlassCard(tint = color, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(color.copy(alpha = 0.22f))
                    .border(1.dp, color.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = color, modifier = Modifier.size(28.dp)) }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(desc, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
    }
}

// ------------------------------------------------------------------ protection status

@Composable
fun ProtectionCard(color: Color, full: Boolean = true, child: Boolean = false) {
    val ctx = LocalContext.current
    var a11y by remember { mutableStateOf(false) }
    var lst by remember { mutableStateOf(false) }
    var bat by remember { mutableStateOf(false) }
    var usg by remember { mutableStateOf(false) }
    var adm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            a11y = Perms.accessibility(ctx)
            lst = Perms.listener(ctx)
            bat = Perms.battery(ctx)
            usg = Perms.usage(ctx)
            adm = Perms.deviceAdmin(ctx)
            delay(1200)
        }
    }
    GlassCard(tint = color) {
        Text("وضعیت محافظ", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        if (full) {
            StatusRow("نگهبان صفحه‌ها و گفتگوها", a11y) { Perms.openAccessibility(ctx) }
            StatusRow("نگهبان پیام‌ها و اعلان‌ها", lst) { Perms.openListener(ctx) }
        }
        StatusRow("کار همیشگی در پس‌زمینه", bat) { Perms.requestBattery(ctx) }
        if (child) {
            StatusRow("آمار مصرف برنامه‌ها (برای گزارش شبانه)", usg) { Perms.openUsage(ctx) }
            StatusRow("قفل حذف برنامه (مدیر دستگاه)", adm) { Perms.requestAdmin(ctx) }
            if (android.os.Build.VERSION.SDK_INT >= 33 && !a11y) {
                Text(
                    "اگر گزینه‌ی «دسترسی» خاکستری بود: تنظیمات ← برنامه‌ها ← گراگ ← سه‌نقطه ← «اجازه‌ی تنظیمات محدودشده». بعد دوباره امتحان کنید.",
                    color = TextSecondary, fontSize = 12.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null,
                tint = if (ok) Mint else Amber, modifier = Modifier.size(20.dp)
            )
            Text(label, color = TextPrimary, fontSize = 14.sp)
        }
        if (!ok) {
            Text(
                "فعال کن", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickableNoRipple(onFix).padding(8.dp)
            )
        }
    }
}

// ------------------------------------------------------------------ flame (فروغ) status

@Composable
fun AgentTerminal(events: List<GuardEvent>, role: String) {
    val ctx = LocalContext.current
    var ok by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            ok = if (role == Role.PARENT) true else Perms.accessibility(ctx) && Perms.listener(ctx)
            delay(1500)
        }
    }
    val t = rememberInfiniteTransition(label = "flame")
    val a by t.animateFloat(0.75f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    val recent = events.firstOrNull { it.category != "LINKED" && it.category != "REPORT" }
    GlassCard(tint = if (ok) Flame else Danger) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(56.dp).graphicsLayer { alpha = if (ok) a else 0.4f }) { VeroLogo(56) }
            Column(Modifier.weight(1f)) {
                Text(
                    if (ok) "فروغ روشن است" else "فروغ کم‌سو شده",
                    color = if (ok) Gold else Danger, fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    if (!ok) "یکی از دسترسی‌های نگهبان خاموش است؛ پایین‌تر روشنش کنید."
                    else if (recent == null) "همه‌چیز آرام است و سروش مراقب است."
                    else "آخرین رخداد: " + catOf(recent.category).fa + " · " + fmt(recent.time),
                    color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
fun FeedList(events: List<GuardEvent>, title: String = "آخرین رخدادها") {
    var open by remember { mutableIntStateOf(-1) }
    GlassCard {
        Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (events.isEmpty()) {
            Text("هنوز رخداد خطرناکی ثبت نشده. عالی است 🌿", color = TextSecondary, fontSize = 13.sp)
        }
        events.filter { it.category != "REPORT" }.take(15).forEachIndexed { idx, e ->
            val c = catOf(e.category)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickableNoRipple { open = if (open == idx) -1 else idx }.padding(vertical = 6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(sevColor(c)))
                    Column(Modifier.weight(1f)) {
                        Text(e.who + " — " + c.fa, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        val d = if (e.detail.isNotBlank() && c.showEvidence) " · «" + e.detail + "»" else ""
                        Text(e.app + d, color = TextSecondary, fontSize = 12.sp)
                    }
                    Text(fmt(e.time), color = TextSecondary, fontSize = 11.sp)
                }
                if (open == idx) {
                    val steps = Copy.parentSteps(c)
                    if (steps.isNotEmpty()) {
                        Text("چه کنیم؟", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                        steps.forEach { Text("• " + it, color = TextPrimary, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp)) }
                    }
                    Text(if (e.blocked) "مسدود شد" else "هشدار داده شد", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

// ------------------------------------------------------------------ citizen

@Composable
fun CitizenScreen(shared: String?, onSwitch: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val tick = Bus.tick
    val events = remember(tick) { prefs.events() }
    var input by remember { mutableStateOf(shared ?: "") }
    var report by remember { mutableStateOf<com.aegis.shield.engine.ScanReport?>(null) }
    var extra by remember { mutableStateOf<com.aegis.shield.engine.GuardVerdict?>(null) }

    Page(Mint) {
        ScreenHeader("شهروند", "نگهبان شخصی شما، همیشه بیدار", Icons.Rounded.VerifiedUser, Mint)
        LicenseBanner()
        MascotCompanion(Role.CITIZEN, events)
        ProtectionCard(Mint)
        AgentTerminal(events, Role.CITIZEN)
        GlassCard(tint = Mint) {
            Text("بررسی دستی", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("لینک یا متن پیام مشکوک را بچسبانید؛ بررسی روی همین گوشی انجام می‌شود.", color = TextSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            GlassField(input, { input = it }, "لینک یا پیام…")
            Spacer(Modifier.height(10.dp))
            GlassButton("بررسی کن", Mint, enabled = input.isNotBlank()) {
                report = PreActionEngine.inspect(input, null, emptyList())
                extra = ContentGuard.evaluate(input, Source.MESSAGE)
            }
            report?.let { r ->
                Spacer(Modifier.height(12.dp))
                val col = when (r.riskLevel) { RiskLevel.SAFE -> Mint; RiskLevel.CAUTION -> Amber; RiskLevel.CRITICAL -> Danger }
                Text(r.verdictTitle + "  (" + r.riskScore + "٪)", color = col, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(r.recommendedAction, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                r.findings.take(4).forEach {
                    Text("• " + it.title, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
                extra?.let { v ->
                    if (v.category.severity >= 3 && v.score >= 50) {
                        val m = com.aegis.shield.engine.Copy.forRole(false, v.category)
                        Text(m.emoji + " " + m.title, color = Danger, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                        Text(m.body, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            }
        }
        DecisionCard()
        FeedList(events)
        SmallLink("تغییر نقش", onSwitch)
    }
}

// ------------------------------------------------------------------ parent

@Composable
fun ParentScreen(onSwitch: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val tick = Bus.tick
    val events = remember(tick) { prefs.events() }
    val children = remember(tick) { events.filter { it.category == "LINKED" }.map { it.who }.distinct() }
    var code by remember { mutableStateOf<String?>(null) }
    var smsOk by remember { mutableStateOf(ctx.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { smsOk = it }

    Page(Violet) {
        ScreenHeader("والد", "هشدارهای فرزندتان با پیامک فارسی خوانا", Icons.Rounded.SupervisorAccount, Gold)
        LicenseBanner()
        MascotCompanion(Role.PARENT, events)
        if (!smsOk) {
            GlassCard(tint = Amber) {
                Text("برای دریافت هشدار، اجازه خواندن پیامک لازم است.", color = TextPrimary, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                GlassButton("اجازه دریافت هشدار", Amber) { launcher.launch(Manifest.permission.RECEIVE_SMS) }
            }
        }
        ProtectionCard(Violet, false)
        GlassCard(tint = Violet) {
            Text("افزودن فرزند", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(
                "یک کد پیوند بسازید و روی گوشی فرزندتان، همراه با شماره خودتان وارد کنید. همان‌جا یک رمز والد هم تعیین کنید که فقط شما بدانید.",
                color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
            )
            Spacer(Modifier.height(10.dp))
            code?.let {
                Text(Prefs.pretty(it), color = Violet, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("کد را فقط هنگام راه‌اندازی روی گوشی فرزند وارد کنید.", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
            }
            GlassButton(if (code == null) "ساخت کد پیوند" else "ساخت کد برای فرزند دیگر", Violet) {
                val s = Prefs.newSecret()
                prefs.secrets = prefs.secrets + s
                code = s
                GuardForegroundService.start(ctx)
            }
        }
        GlassCard {
            Text("فرزندان متصل", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (children.isEmpty()) Text("هنوز کسی وصل نشده.", color = TextSecondary, fontSize = 13.sp)
            children.forEach {
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ChildCare, null, tint = Sky, modifier = Modifier.size(20.dp))
                    Text(it, color = TextPrimary, fontSize = 15.sp)
                }
            }
        }
        ReportCard(events)
        AgentTerminal(events, Role.PARENT)
        FeedList(events, "گزارش فرزندان")
        SmallLink("تغییر نقش", onSwitch)
    }
}

// ------------------------------------------------------------------ child

@Composable
fun ChildScreen(onSwitch: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs.get(ctx) }
    val tick = Bus.tick
    val events = remember(tick) { prefs.events() }
    var active by remember { mutableStateOf(prefs.childActive) }
    var name by remember { mutableStateOf(prefs.childName) }
    var phone by remember { mutableStateOf(prefs.parentPhone) }
    var code by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }
    var unlock by remember { mutableStateOf(false) }
    var unlockPin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf<String?>(null) }

    val finish = {
        prefs.childName = name.trim()
        prefs.parentPhone = Fa.latin(phone).filter { it.isDigit() || it == '+' }
        prefs.pairSecret = Prefs.normalizeCode(Fa.latin(code))
        prefs.setPin(Fa.latin(pin).trim())
        prefs.childActive = true
        prefs.unlockUntil = System.currentTimeMillis() + 10 * 60_000L
        active = true
        GuardActions.hello(ctx)
        GuardForegroundService.start(ctx)
        com.aegis.shield.service.Watchdog.schedule(ctx)
        com.aegis.shield.service.ReportScheduler.schedule(ctx)
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) finish()
    }
    val pinOk = Fa.latin(pin).trim().length >= 4 && pin == pin2
    val ready = name.isNotBlank() && Fa.latin(phone).filter { it.isDigit() }.length >= 8 &&
        Prefs.normalizeCode(Fa.latin(code)).length == 8 && pinOk && consent

    Page(Sky) {
        ScreenHeader("فرزند", "سروش همراه توست", Icons.Rounded.ChildCare, Sky)
        LicenseBanner()
        MascotCompanion(Role.CHILD, events)
        if (!active) {
            GlassCard(tint = Gold) {
                Text("اتصال به خانواده", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("این مرحله با حضور پدر یا مادر انجام شود.", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                GlassField(name, { name = it }, "نام تو")
                Spacer(Modifier.height(8.dp))
                GlassField(phone, { phone = it }, "شماره موبایل پدر یا مادر", KeyboardOptions(keyboardType = KeyboardType.Phone))
                Spacer(Modifier.height(8.dp))
                GlassField(code, { code = it }, "کد پیوند (از گوشی والد)")
                Spacer(Modifier.height(8.dp))
                GlassField(pin, { pin = it.filter { c -> c.isLetterOrDigit() } }, "رمز والد (حداقل ۴ رقم؛ فقط والد بداند)", KeyboardOptions(keyboardType = KeyboardType.NumberPassword), password = true)
                Spacer(Modifier.height(8.dp))
                GlassField(pin2, { pin2 = it.filter { c -> c.isLetterOrDigit() } }, "تکرار رمز والد", KeyboardOptions(keyboardType = KeyboardType.NumberPassword), password = true)
                if (pin2.isNotEmpty() && pin != pin2) Text("دو رمز یکی نیست.", color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
            GlassCard {
                Text("چه چیزی دیده می‌شود؟ (شفاف)", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "گراگ نوشته‌های روی صفحه و پیام‌های همین گوشی را فقط روی خود گوشی بررسی می‌کند؛ هیچ متن و عکسی ذخیره یا به اینترنت فرستاده نمی‌شود. " +
                        "اگر چیز خطرناکی دیده شود، «نوع خطر، یک عبارت کوتاه مشکوک، نام برنامه یا سایت و زمان» با پیامک به شماره‌ی والدینت می‌رسد. " +
                        "هر شب ساعت ۲۱:۳۰ هم گزارش کوتاهی از «زمان استفاده از برنامه‌ها، برنامه‌های تازه‌نصب و تعداد رخدادها» می‌رود. " +
                        "بدون رمز والد نمی‌شود برنامه را حذف یا خاموش کرد و هر تلاشی به والدینت اطلاع داده می‌شود. اعلان همیشگی نشان می‌دهد برنامه فعال است.",
                    color = TextSecondary, fontSize = 13.sp, lineHeight = 21.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = consent, onCheckedChange = { consent = it })
                    Text("متوجه شدم و موافقم", color = TextPrimary, fontSize = 14.sp)
                }
            }
            GlassButton("فعال‌سازی گراگ", Gold, enabled = ready) {
                if (ctx.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) finish()
                else smsLauncher.launch(Manifest.permission.SEND_SMS)
            }
            SmallLink("برگشت", onSwitch)
        } else {
            GlassCard(tint = Mint) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Mint)
                    Column {
                        Text("گراگ فعال است", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("سروش مراقب توست. اگر چیزی نگرانت کرد، با یک بزرگ‌تر حرف بزن.", color = TextSecondary, fontSize = 13.sp)
                    }
                }
            }
            AgentTerminal(events, Role.CHILD)
            ProtectionCard(Sky, true, true)
            DecisionCard()
            FeedList(events, "اتفاقات امروز")
            if (!unlock) {
                SmallLink("تغییر نقش (نیاز به رمز والد)") { unlock = true }
            } else {
                GlassCard {
                    Text("برای تغییر، رمز والد را وارد کن.", color = TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    GlassField(unlockPin, { unlockPin = it; wrong = null }, "رمز والد", KeyboardOptions(keyboardType = KeyboardType.NumberPassword), password = true)
                    wrong?.let { Text(it, color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                    Spacer(Modifier.height(8.dp))
                    GlassButton("تایید", Sky) {
                        when (prefs.checkPin(Fa.latin(unlockPin))) {
                            1 -> { prefs.childActive = false; onSwitch() }
                            2 -> wrong = "قفل موقت؛ " + Fa.num(prefs.pinLockedLeftMin) + " دقیقه دیگر."
                            else -> wrong = "رمز درست نیست."
                        }
                    }
                }
            }
        }
    }
}
