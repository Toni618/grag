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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ------------------------------------------------------------------ helpers

private fun catOf(name: String): Category =
    try { Category.valueOf(name) } catch (e: Exception) { Category.NONE }

private fun sevColor(c: Category): Color = when (c) {
    Category.SEXTORTION, Category.GROOMING -> Danger
    Category.ADULT, Category.GAMBLING -> Amber
    Category.PHISHING, Category.SCAM -> Rose
    Category.LINKED -> Mint
    else -> TextSecondary
}

private fun fmt(t: Long): String = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(t))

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
    Page(Violet) {
        Spacer(Modifier.height(10.dp))
        VeroLogo(76)
        Text("grag", color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Bold)
        Text(
            "محافظ محلی روی گوشی شما؛ متن و تصویر صفحه برای تحلیل به سرور GRAG ارسال نمی‌شود.",
            color = TextSecondary, fontSize = 14.sp
        )
        Spacer(Modifier.height(6.dp))
        RoleCard("شهروند", "از خودتان در برابر لینک جعلی، کلاهبرداری و اخاذی جنسی مراقبت کنید.", Icons.Rounded.VerifiedUser, Mint) { onPick(Role.CITIZEN) }
        RoleCard("والد", "هشدارهای ایمنی فرزندتان مستقیم و بی‌واسطه به شما می‌رسد.", Icons.Rounded.SupervisorAccount, Violet) { onPick(Role.PARENT) }
        RoleCard("فرزند", "یک همراه مهربان که از شما مراقبت می‌کند و در خطر، والدین را باخبر می‌کند.", Icons.Rounded.ChildCare, Sky) { onPick(Role.CHILD) }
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
    var sms by remember { mutableStateOf(ctx.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED) }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { sms = it }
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
            StatusRow("نگهبان صفحه و متن تصویری (OCR)", a11y) { Perms.openAccessibility(ctx) }
            StatusRow("نگهبان اعلان‌های پیام‌رسان‌ها", lst) { Perms.openListener(ctx) }
            StatusRow("بررسی پیامک‌های ورودی", sms) { smsLauncher.launch(Manifest.permission.RECEIVE_SMS) }
        }
        StatusRow("کار همیشگی در پس‌زمینه", bat) { Perms.requestBattery(ctx) }
        if (child) {
            StatusRow("آمار مصرف برنامه‌ها (برای گزارش شبانه)", usg) { Perms.openUsage(ctx) }
            StatusRow("قفل حذف برنامه (مدیر دستگاه)", adm) { Perms.requestAdmin(ctx) }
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

// ------------------------------------------------------------------ agent terminal

@Composable
private fun TypeLine(text: String, color: Color, animate: Boolean) {
    var n by remember(text) { mutableIntStateOf(if (animate) 0 else text.length) }
    LaunchedEffect(text, animate) {
        while (n < text.length) {
            delay(16)
            n++
        }
    }
    Text(text.take(n), color = color, fontSize = 12.sp, fontFamily = FontFamily.Monospace, lineHeight = 18.sp)
}

@Composable
private fun Cursor() {
    val t = rememberInfiniteTransition(label = "cur")
    val a by t.animateFloat(0.15f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "a")
    Text("▍", color = Mint.copy(alpha = a), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
}

@Composable
fun AgentTerminal(events: List<GuardEvent>, role: String) {
    val shape = RoundedCornerShape(22.dp)
    val lines = events.filter { it.category != "LINKED" && it.category != "REPORT" }.take(4).reversed()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Color(0x990A0D1C))
                .border(1.dp, Color(0x33FFFFFF), shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(Rose))
                Box(Modifier.size(9.dp).clip(CircleShape).background(Amber))
                Box(Modifier.size(9.dp).clip(CircleShape).background(Mint))
                Spacer(Modifier.width(8.dp))
                Text("grag-agent", color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            TypeLine("› grag agent online [" + (if (role == Role.CHILD) "child" else if (role == Role.PARENT) "parent" else "citizen") + "]", Mint, false)
            if (lines.isEmpty()) TypeLine("› همه‌چیز آرام است. در حال مراقبت…", TextSecondary, true)
            lines.forEachIndexed { idx, e ->
                val last = idx == lines.lastIndex
                val c = catOf(e.category)
                TypeLine("› " + fmt(e.time) + " · " + e.app + " · " + c.fa, Amber, last)
                val what = if (e.blocked) "مسدود شد" else "هشدار داده شد"
                val tail = if (role == Role.CHILD) " · والدین باخبر شدند" else if (role == Role.PARENT) " · فرزند: " + e.who else ""
                TypeLine("  ↳ " + what + tail, sevColor(c), last)
            }
            Cursor()
        }
    }
}

@Composable
fun FeedList(events: List<GuardEvent>, title: String = "آخرین رخدادها") {
    GlassCard {
        Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (events.isEmpty()) {
            Text("هنوز رخداد خطرناکی ثبت نشده. عالیه 🌿", color = TextSecondary, fontSize = 13.sp)
        }
        events.filter { it.category != "REPORT" }.take(12).forEach { e ->
            val c = catOf(e.category)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(sevColor(c)))
                Column(Modifier.weight(1f)) {
                    Text(e.who + " — " + c.fa, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    val d = if (e.detail.isNotBlank()) " · " + e.detail else ""
                    Text(e.app + d, color = TextSecondary, fontSize = 12.sp)
                }
                Text(fmt(e.time), color = TextSecondary, fontSize = 11.sp)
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
        ScreenHeader("شهروند", "محافظ شخصی شما، همیشه بیدار", Icons.Rounded.VerifiedUser, Mint)
        LicenseBanner()
        MascotCompanion(Role.CITIZEN, events)
        ProtectionCard(Mint)
        GlassCard {
            Text("حریم خصوصی و محدوده بررسی", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                "با فعال‌کردن نگهبان صفحه، GRAG متن قابل‌دسترسی برنامه‌ها و اعلان‌ها را محلی بررسی می‌کند. در Android 11 به بالا ممکن است تقریباً هر ۵٫۵ ثانیه از صفحه‌ی قابل‌مشاهده تصویر موقت بگیرد تا فقط متن فارسی و انگلیسی آن را با OCR بخواند. تصویر و متن کامل ذخیره یا به سرور GRAG فرستاده نمی‌شود. این نسخه صحنه‌های بدون نوشته را تشخیص نمی‌دهد و بعضی برنامه‌ها یا ویدئوهای محافظت‌شده قابل بررسی نیستند.",
                color = TextSecondary, fontSize = 12.sp, lineHeight = 19.sp
            )
        }
        AgentTerminal(events, Role.CITIZEN)
        GlassCard(tint = Mint) {
            Text("بررسی دستی", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("لینک یا متن پیام مشکوک را بچسبانید.", color = TextSecondary, fontSize = 13.sp)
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
                    if (v.category == Category.SEXTORTION || v.category == Category.GROOMING) {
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
        ScreenHeader("والد", "هشدارهای فرزندتان، مستقیم و بدون سرور", Icons.Rounded.SupervisorAccount, Violet)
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
                "یک کد پیوند بسازید و آن را روی گوشی فرزندتان همراه با شماره خودتان وارد کنید.",
                color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp
            )
            Spacer(Modifier.height(10.dp))
            code?.let {
                Text(Prefs.pretty(it), color = Violet, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("این کد را فقط به فرزندتان بدهید.", color = TextSecondary, fontSize = 12.sp)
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
    var consent by remember { mutableStateOf(false) }
    var unlock by remember { mutableStateOf(false) }
    var unlockCode by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }

    val finish = {
        prefs.childName = name.trim()
        prefs.parentPhone = phone.filter { it.isDigit() || it == '+' }
        prefs.pairSecret = Prefs.normalizeCode(code)
        prefs.childActive = true
        prefs.unlockUntil = System.currentTimeMillis() + 10 * 60_000L
        active = true
        GuardActions.hello(ctx)
        GuardForegroundService.start(ctx)
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) finish()
    }
    val ready = name.isNotBlank() && phone.filter { it.isDigit() }.length >= 8 &&
        Prefs.normalizeCode(code).length == 8 && consent

    Page(Sky) {
        ScreenHeader("فرزند", "همراهی که مراقب توست", Icons.Rounded.ChildCare, Sky)
        LicenseBanner()
        MascotCompanion(Role.CHILD, events)
        if (!active) {
            GlassCard(tint = Sky) {
                Text("اتصال به والدین", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                GlassField(name, { name = it }, "نام تو")
                Spacer(Modifier.height(8.dp))
                GlassField(phone, { phone = it }, "شماره موبایل پدر یا مادر", KeyboardOptions(keyboardType = KeyboardType.Phone))
                Spacer(Modifier.height(8.dp))
                GlassField(code, { code = it }, "کد پیوند (از گوشی والد)")
            }
            GlassCard {
                Text("چه چیزی دیده می‌شود؟ (شفاف)", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "grag روی همین گوشی کار می‌کند و محتوای صفحه را برای پیدا کردن خطر بررسی می‌کند. در اندروید ۱۱ به بالا ممکن است هر چند ثانیه از صفحه‌ی قابل‌مشاهده تصویر موقت بگیرد و متن فارسی و انگلیسی آن را با OCR آفلاین بخواند؛ تصویر و متن کامل ذخیره یا برای والدین ارسال نمی‌شود. فقط نوع هشدار، نام برنامه و زمان رخداد می‌تواند با پیامک گزارش شود. بعضی برنامه‌ها، صفحه‌های امن و ویدئوهای محافظت‌شده اجازه بررسی نمی‌دهند و تشخیص کامل یا قطعی نیست. بدون کد والد نمی‌شود تنظیمات محافظ را تغییر داد و تلاش برای خاموش‌کردنش گزارش می‌شود.",
                    color = TextSecondary, fontSize = 13.sp, lineHeight = 20.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = consent, onCheckedChange = { consent = it })
                    Text("متوجه شدم و موافقم", color = TextPrimary, fontSize = 14.sp)
                }
            }
            GlassButton("فعال‌سازی grag", Sky, enabled = ready) {
                if (ctx.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) finish()
                else smsLauncher.launch(Manifest.permission.SEND_SMS)
            }
            SmallLink("برگشت", onSwitch)
        } else {
            GlassCard(tint = Mint) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Mint)
                    Column {
                        Text("grag فعال است", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("مراقب توست و اگر خطری باشد، والدینت باخبر می‌شوند.", color = TextSecondary, fontSize = 13.sp)
                    }
                }
            }
            ProtectionCard(Sky, true, true)
            AgentTerminal(events, Role.CHILD)
            GlassButton("ارسال گزارش امروز به والد", Sky) { GuardActions.sendReport(ctx) }
            FeedList(events, "اتفاقات امروز")
            if (!unlock) {
                SmallLink("تغییر نقش (نیاز به کد والد)") { unlock = true }
            } else {
                GlassCard {
                    Text("برای تغییر، کد پیوند والد را وارد کن.", color = TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    GlassField(unlockCode, { unlockCode = it; wrong = false }, "کد پیوند")
                    if (wrong) Text("کد درست نیست.", color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    GlassButton("تایید", Sky) {
                        if (Prefs.normalizeCode(unlockCode) == prefs.pairSecret) {
                            prefs.childActive = false
                            onSwitch()
                        } else wrong = true
                    }
                }
            }
        }
    }
}
