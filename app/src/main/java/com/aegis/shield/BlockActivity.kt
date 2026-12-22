package com.aegis.shield

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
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
import com.aegis.shield.data.Role
import com.aegis.shield.engine.Category
import com.aegis.shield.engine.Copy
import com.aegis.shield.ui.*
import com.aegis.shield.ui.theme.*

/** The gentle "stop" page: calm, no shaming. */
class BlockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cat = try { Category.valueOf(intent.getStringExtra("cat") ?: "") } catch (e: Exception) { Category.PHISHING }
        val host = intent.getStringExtra("host") ?: ""
        val child = Prefs.get(this).role == Role.CHILD
        val msg = Copy.forRole(child, cat)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AegisTheme {
                    VeroBackground(Flame) {
                        Column(
                            Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            GlassCard(tint = Flame) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    AndroidView(
                                        factory = { c -> MascotView(c).also { it.mood = MascotMood.STOP } },
                                        modifier = Modifier.size(140.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(msg.title, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                    Spacer(Modifier.height(10.dp))
                                    Text(msg.body, color = TextSecondary, fontSize = 15.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
                                    if (host.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(host, color = TextSecondary, fontSize = 12.sp)
                                    }
                                    Spacer(Modifier.height(18.dp))
                                    GlassButton("برگشت به جای امن", Turquoise) { finish() }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
