package com.aegis.shield

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aegis.shield.engine.DecisionAI
import com.aegis.shield.ui.*
import com.aegis.shield.ui.theme.*

/** «سروش»، تصمیم‌یار: a small chat that helps think a decision through. */
class HelperActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AegisTheme { HelperScreen { finish() } }
            }
        }
    }
}

private data class Bubble(val mine: Boolean, val text: String)

@Composable
fun HelperScreen(onClose: () -> Unit) {
    val items = remember {
        mutableStateListOf(Bubble(false, "درود! من سروشم. هر تصمیمی که دودلت کرده، یا پیامی که نمی‌دانی چه جوابی بدهی، برایم بنویس تا با هم بسنجیم. 🌿"))
    }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(items.size, busy) { list.animateScrollToItem(maxOf(0, items.size)) }

    VeroBackground(Turquoise) {
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AndroidView(factory = { c -> MascotView(c) }, update = { it.mood = if (busy) MascotMood.THINKING else MascotMood.HAPPY }, modifier = Modifier.size(64.dp))
                Column(Modifier.weight(1f)) {
                    Text("سروش، تصمیم‌یار", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("پرسیدن رایگان است؛ فقط متنی که اینجا می‌نویسی بررسی می‌شود.", color = TextSecondary, fontSize = 12.sp)
                }
                Text("بستن", color = Gold, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).padding(8.dp).clickableText(onClose))
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items) { b ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (b.mine) Alignment.CenterStart else Alignment.CenterEnd) {
                        Text(
                            b.text,
                            color = if (b.mine) LapisDeep else TextPrimary, fontSize = 14.sp, lineHeight = 23.sp,
                            modifier = Modifier.widthIn(max = 310.dp).clip(RoundedCornerShape(18.dp))
                                .background(if (b.mine) Gold else Color(0x440F2552)).padding(12.dp)
                        )
                    }
                }
                if (busy) item { Text("سروش دارد فکر می‌کند…", color = TextSecondary, fontSize = 13.sp) }
            }
            Spacer(Modifier.height(8.dp))
            GlassField(text, { text = it }, "بنویس…", singleLine = false)
            Spacer(Modifier.height(8.dp))
            GlassButton(if (busy) "صبر کن…" else "بفرست", Turquoise, enabled = text.isNotBlank() && !busy) {
                val q = text.trim()
                text = ""
                items.add(Bubble(true, q))
                busy = true
                DecisionAI.ask(q) { r -> items.add(Bubble(false, r)); busy = false }
            }
        }
    }
}

private fun Modifier.clickableText(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))
