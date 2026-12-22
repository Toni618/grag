package com.aegis.shield

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aegis.shield.data.Prefs
import com.aegis.shield.ui.*
import com.aegis.shield.ui.theme.*

/** Settings of this app are locked on a child phone. The parent PIN opens them for 5 minutes. */
class TamperLockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs.get(this)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AegisTheme {
                    var code by remember { mutableStateOf("") }
                    var msg by remember { mutableStateOf<String?>(null) }
                    VeroBackground(Gold) {
                        Column(
                            Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            GlassCard(tint = Gold) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    AndroidView(
                                        factory = { c -> MascotView(c).also { it.mood = MascotMood.STOP } },
                                        modifier = Modifier.size(120.dp)
                                    )
                                    Text("این بخش قفل است 🔒", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "برای تغییر این تنظیمات، رمز والد لازم است.",
                                        color = TextSecondary, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    GlassField(
                                        code, { code = it; msg = null }, "رمز والد",
                                        KeyboardOptions(keyboardType = KeyboardType.NumberPassword), password = true
                                    )
                                    msg?.let { Text(it, color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                                    Spacer(Modifier.height(12.dp))
                                    GlassButton("باز کردن برای ۵ دقیقه", Gold, enabled = code.isNotBlank()) {
                                        val r = if (prefs.hasPin) prefs.checkPin(com.aegis.shield.util.Fa.latin(code))
                                        else if (Prefs.normalizeCode(code) == prefs.pairSecret) 1 else 0
                                        when (r) {
                                            1 -> { prefs.unlockUntil = System.currentTimeMillis() + 5 * 60_000L; finish() }
                                            2 -> msg = "به‌خاطر چند بار اشتباه، تا " + com.aegis.shield.util.Fa.num(prefs.pinLockedLeftMin) + " دقیقه قفل است."
                                            else -> msg = "رمز درست نیست."
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    GlassButton("بستن", Turquoise) { goHome() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
