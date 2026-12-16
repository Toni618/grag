package com.aegis.shield

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aegis.shield.data.Prefs
import com.aegis.shield.ui.GlassButton
import com.aegis.shield.ui.GlassCard
import com.aegis.shield.ui.GlassField
import com.aegis.shield.ui.MascotMood
import com.aegis.shield.ui.MascotView
import com.aegis.shield.ui.VeroBackground
import com.aegis.shield.ui.theme.*

/** Settings of this app are locked on a child phone. The parent code opens them for 5 minutes. */
class TamperLockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs.get(this)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AegisTheme {
                    var code by remember { mutableStateOf("") }
                    var wrong by remember { mutableStateOf(false) }
                    VeroBackground(Sky) {
                        Column(
                            Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            GlassCard(tint = Sky) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    AndroidView(
                                        factory = { c -> MascotView(c).also { it.mood = MascotMood.STOP } },
                                        modifier = Modifier.size(130.dp)
                                    )
                                    Text("این بخش قفل است 🔒", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "برای تغییر این تنظیمات، کد والد لازم است. والدینت هم از این تلاش باخبر شدند.",
                                        color = TextSecondary, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    GlassField(code, { code = it; wrong = false }, "کد والد")
                                    if (wrong) Text("کد درست نیست.", color = Danger, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                                    Spacer(Modifier.height(12.dp))
                                    GlassButton("باز کردن برای ۵ دقیقه", Sky, enabled = code.isNotBlank()) {
                                        if (Prefs.normalizeCode(code) == prefs.pairSecret) {
                                            prefs.unlockUntil = System.currentTimeMillis() + 5 * 60_000L
                                            finish()
                                        } else wrong = true
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    GlassButton("بستن", Rose) { goHome() }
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
