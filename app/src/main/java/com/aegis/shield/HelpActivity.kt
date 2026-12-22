package com.aegis.shield

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.aegis.shield.engine.Helplines
import com.aegis.shield.ui.*
import com.aegis.shield.ui.theme.*
import com.aegis.shield.util.Fa

/** A calm full-screen page for serious situations: what to do now, and one-tap calls to real help. */
class HelpActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cat = try { Category.valueOf(intent.getStringExtra("cat") ?: "") } catch (e: Exception) { Category.WELLBEING }
        val child = Prefs.get(this).role == Role.CHILD
        val msg = Copy.forRole(child, cat)
        val lines = Helplines.forCategory(cat, child)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AegisTheme {
                    VeroBackground(Turquoise) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Spacer(Modifier.height(10.dp))
                            AndroidView(
                                factory = { c -> MascotView(c).also { it.mood = MascotMood.WORRIED } },
                                modifier = Modifier.size(120.dp)
                            )
                            Text(msg.title, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            Text(msg.body, color = TextSecondary, fontSize = 15.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
                            if (msg.steps.isNotEmpty()) {
                                GlassCard(tint = Turquoise) {
                                    Text("همین حالا این کارها را بکن", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(6.dp))
                                    msg.steps.forEachIndexed { i, s ->
                                        Text(Fa.num(i + 1) + ". " + s, color = TextPrimary, fontSize = 14.sp, lineHeight = 23.sp, modifier = Modifier.padding(vertical = 3.dp))
                                    }
                                }
                            }
                            lines.forEach { (label, number) ->
                                GlassButton("تماس با " + label + " (" + Fa.digits(number) + ")", Turquoise) {
                                    try { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number))) } catch (e: Exception) { }
                                }
                            }
                            GlassButton("بستن؛ حالم بهتر است", Gold) { finish() }
                        }
                    }
                }
            }
        }
    }
}
