package com.aegis.shield

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aegis.shield.engine.*
import com.aegis.shield.ui.theme.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sharedText = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AegisTheme {
                    AegisMainScreen(initialSharedText = sharedText)
                }
            }
        }
    }
}

@Composable
fun AegisMainScreen(initialSharedText: String?) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var inputQuery by remember { mutableStateOf(initialSharedText ?: "") }
    var amountInput by remember { mutableStateOf("") }
    var immuneCount by remember { mutableIntStateOf(PreActionEngine.getImmuneSignatureCount()) }

    val personalRules = remember {
        mutableStateListOf(
            PersonalRule(
                id = "impulse_lock",
                label = "قفل خرید هیجانی بالای ۵ میلیون",
                description = "هشدار توقف ۲۴ ساعته پیش از پرداخت‌های سنگین",
                enabled = true
            ),
            PersonalRule(
                id = "sub_trap",
                label = "شکارچی تمدید خودکار اشتراک",
                description = "شناسایی بندهای پنهان تمدید ماهانه در ثبت‌نام‌ها",
                enabled = true
            ),
            PersonalRule(
                id = "phish_strict",
                label = "حالت سخت‌گیرانه درگاه و لینک پیامکی",
                description = "مسدودسازی ذهنی لینک‌های کوتاه و دامنه‌های تازه‌تأسیس",
                enabled = true
            )
        )
    }

    var currentReport by remember {
        mutableStateOf<ScanReport?>(
            if (!initialSharedText.isNullOrBlank()) {
                PreActionEngine.inspect(initialSharedText, null, personalRules)
            } else null
        )
    }

    val scanHistory = remember {
        mutableStateListOf(
            PreActionEngine.inspect("https://sana-adl-ablagh.xyz/view?id=9482", null, personalRules),
            PreActionEngine.inspect("خرید اشتراک سالانه با تمدید خودکار بدون بازگشت وجه", 6_500_000.0, personalRules)
        )
    }

    Scaffold(
        containerColor = ObsidianBg,
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceCard,
                tonalElevation = 0.dp,
                modifier = Modifier.border(1.dp, BorderSubtle, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Rounded.Shield, contentDescription = null) },
                    label = { Text("سپر لحظه‌ای", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyberCyan,
                        selectedTextColor = CyberCyan,
                        indicatorColor = CyberCyan.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                    label = { Text("خط قرمزهای من", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = EmeraldSafe,
                        selectedTextColor = EmeraldSafe,
                        indicatorColor = EmeraldSafe.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                    label = { Text("حافظه ایمنی", fontSize = 12.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AmberWarn,
                        selectedTextColor = AmberWarn,
                        indicatorColor = AmberWarn.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0B1120), ObsidianBg, Color(0xFF05070C))
                    )
                )
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> ShieldRadarTab(
                    inputQuery = inputQuery,
                    onInputChange = { inputQuery = it },
                    amountInput = amountInput,
                    onAmountChange = { amountInput = it },
                    immuneCount = immuneCount,
                    currentReport = currentReport,
                    onPasteClipboard = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        if (clip.isNotBlank()) {
                            inputQuery = clip
                            val report = PreActionEngine.inspect(
                                clip,
                                amountInput.toDoubleOrNull(),
                                personalRules
                            )
                            currentReport = report
                            scanHistory.add(0, report)
                        } else {
                            Toast.makeText(context, "کلیپ‌بورد خالی است", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRunScan = {
                        if (inputQuery.isNotBlank()) {
                            val report = PreActionEngine.inspect(
                                inputQuery,
                                amountInput.toDoubleOrNull(),
                                personalRules
                            )
                            currentReport = report
                            scanHistory.add(0, report)
                        }
                    },
                    onFeedback = { isThreat ->
                        PreActionEngine.learnFromUserFeedback(inputQuery, isThreat)
                        immuneCount = PreActionEngine.getImmuneSignatureCount()
                        Toast.makeText(
                            context,
                            "حافظه ایمنی جمعی به‌روز شد (+1 الگو)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )

                1 -> PersonalGuardrailsTab(rules = personalRules)

                2 -> ImmuneHistoryTab(history = scanHistory, immuneCount = immuneCount)
            }
        }
    }
}

@Composable
fun ShieldRadarTab(
    inputQuery: String,
    onInputChange: (String) -> Unit,
    amountInput: String,
    onAmountChange: (String) -> Unit,
    immuneCount: Int,
    currentReport: ScanReport?,
    onPasteClipboard: () -> Unit,
    onRunScan: () -> Unit,
    onFeedback: (Boolean) -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp)
    ) {
        // Top Header + Live Immune Counter
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "AEGIS SHIELD",
                        color = CyberCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = "سپر پیش‌دفاع زندگی و جیب شما",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = EmeraldSafe.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, EmeraldSafe.copy(alpha = pulseAlpha))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(EmeraldSafe)
                        )
                        Text(
                            text = "$immuneCount امضای زنده",
                            color = EmeraldSafe,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Pre-Action Inspection Console Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "بررسی لحظه‌ای قبل از کلیک یا پرداخت",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = onPasteClipboard,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ContentPasteGo,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("اسکن کلیپ‌بورد", color = CyberCyan, fontSize = 12.sp)
                        }
                    }

                    OutlinedTextField(
                        value = inputQuery,
                        onValueChange = onInputChange,
                        placeholder = {
                            Text(
                                "لینک درگاه، متن پیامک، شرایط قرارداد یا پیشنهاد خرید را وارد کنید...",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 104.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = BorderSubtle,
                            focusedContainerColor = SurfaceElevated,
                            unfocusedContainerColor = SurfaceElevated,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )

                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it.filter { ch -> ch.isDigit() } },
                        placeholder = {
                            Text(
                                "مبلغ احتمالی تراکنش به تومان (اختیاری)",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Payments, contentDescription = null, tint = TextSecondary)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = BorderSubtle,
                            focusedContainerColor = SurfaceElevated,
                            unfocusedContainerColor = SurfaceElevated,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )

                    Button(
                        onClick = onRunScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Icon(Icons.Rounded.Radar, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "اجرای اسکن پیش‌دفاع",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // Scan Verdict Result Card
        item {
            AnimatedVisibility(visible = currentReport != null) {
                currentReport?.let { report ->
                    VerdictResultCard(report = report, onFeedback = onFeedback)
                }
            }
        }

        // Quick Test Scenarios (Zero-friction demo chips)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "تست سریع سناریوهای واقعی:",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = {
                            onInputChange("ابلاغیه قضایی سامانه ثنا: http://adl-sana-verify.xyz")
                            onRunScan()
                        },
                        label = { Text("پیامک جعلی ثنا", fontSize = 12.sp, color = TextPrimary) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, BorderSubtle)
                    )
                    AssistChip(
                        onClick = {
                            onInputChange("اشتراک ویژه با تمدید خودکار ماهانه و جریمه لغو")
                            onAmountChange("8500000")
                            onRunScan()
                        },
                        label = { Text("تله اشتراک و خرید", fontSize = 12.sp, color = TextPrimary) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, BorderSubtle)
                    )
                }
            }
        }
    }
}

@Composable
fun VerdictResultCard(
    report: ScanReport,
    onFeedback: (Boolean) -> Unit
) {
    val accent = when (report.riskLevel) {
        RiskLevel.CRITICAL -> CrimsonAlert
        RiskLevel.CAUTION -> AmberWarn
        RiskLevel.SAFE -> EmeraldSafe
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = SurfaceCard,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Circular Risk Gauge
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(68.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            color = accent.copy(alpha = 0.18f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = accent,
                            startAngle = -90f,
                            sweepAngle = 360f * (report.riskScore / 100f),
                            useCenter = false,
                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = "${report.riskScore}%",
                        color = accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.verdictTitle,
                        color = accent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = report.verdictSubtitle,
                        color = TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            HorizontalDivider(color = BorderSubtle)

            report.findings.forEach { finding ->
                val fColor = when (finding.severity) {
                    RiskLevel.CRITICAL -> CrimsonAlert
                    RiskLevel.CAUTION -> AmberWarn
                    RiskLevel.SAFE -> EmeraldSafe
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = when (finding.severity) {
                            RiskLevel.CRITICAL -> Icons.Rounded.GppBad
                            RiskLevel.CAUTION -> Icons.Rounded.WarningAmber
                            RiskLevel.SAFE -> Icons.Rounded.VerifiedUser
                        },
                        contentDescription = null,
                        tint = fColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = finding.title,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = finding.detail,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.12f)
            ) {
                Text(
                    text = "توصیه اقدام: ${report.recommendedAction}",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(12.dp)
                )
            }

            // One-click Collective Immune Reinforcement Loop
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("آموزش به شبکه ایمنی:", color = TextSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onFeedback(true) },
                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("تله بود (ثبت)", color = CrimsonAlert, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { onFeedback(false) },
                        border = BorderStroke(1.dp, EmeraldSafe.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("امن بود", color = EmeraldSafe, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun PersonalGuardrailsTab(rules: MutableList<PersonalRule>) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp)
    ) {
        item {
            Text(
                text = "خط قرمزها و ترمزهای شخصی",
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "قوانینی که خودِ منطقی شما برای محافظت در لحظه‌های هیجانی تعریف می‌کند.",
                color = TextSecondary,
                fontSize = 13.sp
            )
        }

        items(rules.indices.toList()) { idx ->
            val rule = rules[idx]
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, if (rule.enabled) EmeraldSafe.copy(alpha = 0.4f) else BorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(rule.label, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(rule.description, color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = { checked ->
                            rules[idx] = rule.copy(enabled = checked)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = EmeraldSafe
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun ImmuneHistoryTab(history: List<ScanReport>, immuneCount: Int) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp)
    ) {
        item {
            Text(
                text = "حافظه ایمنی و تله‌های خنثی‌شده",
                color = TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "سیستم با هر اسکن و بازخورد، در برابر الگوهای جدید واکسینه می‌شود ($immuneCount امضای فعال).",
                color = TextSecondary,
                fontSize = 13.sp
            )
        }

        items(history) { item ->
            val badgeColor = when (item.riskLevel) {
                RiskLevel.CRITICAL -> CrimsonAlert
                RiskLevel.CAUTION -> AmberWarn
                RiskLevel.SAFE -> EmeraldSafe
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = item.verdictTitle,
                            color = badgeColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.inputPreview,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "${item.riskScore}%",
                            color = badgeColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}
