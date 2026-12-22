package com.aegis.shield.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aegis.shield.ui.theme.*

/** Lapis night with a faint eight-pointed-star lattice (گره) and a warm glow of the accent colour. */
@Composable
fun VeroBackground(accent: Color, content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "bg")
    val drift by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift"
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(LapisDeep, Color(0xFF0C1C44), Color(0xFF07122B))))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun glow(c: Color, cx: Float, cy: Float, r: Float) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(c, Color.Transparent), center = Offset(cx, cy), radius = r),
                    radius = r, center = Offset(cx, cy)
                )
            }
            glow(accent.copy(alpha = 0.30f), w * (0.80f - 0.10f * drift), h * (0.08f + 0.04f * drift), w * 0.75f)
            glow(Turquoise.copy(alpha = 0.10f), w * 0.1f, h * 0.55f, w * 0.7f)
            glow(Flame.copy(alpha = 0.10f), w * 0.8f, h * (0.95f - 0.05f * drift), w * 0.8f)
            // star lattice
            val step = w / 5.2f
            val rr = step * 0.30f
            val col = Gold.copy(alpha = 0.055f)
            var y = 0f
            var row = 0
            while (y < h + step) {
                var x = if (row % 2 == 0) 0f else step / 2f
                while (x < w + step) {
                    val path = Path()
                    for (i in 0 until 16) {
                        val ang = Math.PI * i / 8.0 - Math.PI / 2
                        val r = if (i % 2 == 0) rr else rr * 0.62f
                        val px = x + (r * Math.cos(ang)).toFloat()
                        val py = y + (r * Math.sin(ang)).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    drawPath(path, col, style = Stroke(width = 1.2f))
                    x += step
                }
                y += step / 2f
                row++
            }
        }
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    tint: Color = Gold,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    var m = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(Brush.linearGradient(listOf(Color(0x33123066), Color(0x220B1A40))))
        .border(
            1.dp,
            Brush.linearGradient(listOf(Gold.copy(alpha = 0.55f), tint.copy(alpha = 0.18f), Gold.copy(alpha = 0.25f))),
            shape
        )
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(18.dp), content = content)
}

@Composable
fun GlassButton(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val fill = if (enabled) listOf(color, color.copy(alpha = 0.65f)) else listOf(Color(0x33FFFFFF), Color(0x22FFFFFF))
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.horizontalGradient(fill))
            .border(1.dp, Color(0x40FFFFFF), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) LapisDeep else TextSecondary,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp
        )
    }
}

@Composable
fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    password: Boolean = false,
    singleLine: Boolean = true
) {
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = singleLine,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboard,
        textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
        cursorBrush = SolidColor(Gold),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Color(0x22FFFFFF))
                    .border(1.dp, Color(0x33FFFFFF), shape)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (value.isEmpty()) Text(hint, color = TextSecondary, fontSize = 14.sp)
                inner()
            }
        }
    )
}

/** Emblem: a gold eight-pointed star medallion holding a flame of light. */
@Composable
fun VeroLogo(size: Int = 72) {
    Canvas(Modifier.size(size.dp)) {
        val s = this.size.minDimension
        val c = Offset(s / 2f, s / 2f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1B3E8A), LapisDeep), center = c, radius = s / 2f), radius = s / 2f, center = c)
        val star = Path()
        for (i in 0 until 16) {
            val ang = Math.PI * i / 8.0 - Math.PI / 2
            val r = if (i % 2 == 0) s * 0.47f else s * 0.34f
            val px = c.x + (r * Math.cos(ang)).toFloat()
            val py = c.y + (r * Math.sin(ang)).toFloat()
            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        drawPath(star, Gold, style = Stroke(width = s * 0.035f))
        val f = Path()
        f.moveTo(c.x, s * 0.2f)
        f.cubicTo(s * 0.72f, s * 0.42f, s * 0.70f, s * 0.72f, c.x, s * 0.74f)
        f.cubicTo(s * 0.30f, s * 0.72f, s * 0.28f, s * 0.42f, c.x, s * 0.2f)
        drawPath(f, Brush.verticalGradient(listOf(Saffron, Flame), startY = s * 0.2f, endY = s * 0.74f))
        val g = Path()
        g.moveTo(c.x, s * 0.42f)
        g.cubicTo(s * 0.60f, s * 0.55f, s * 0.59f, s * 0.68f, c.x, s * 0.69f)
        g.cubicTo(s * 0.41f, s * 0.68f, s * 0.40f, s * 0.55f, c.x, s * 0.42f)
        drawPath(g, Color(0xFFFBE9B0))
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String, icon: ImageVector, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.22f))
                .border(1.dp, color.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = color, modifier = Modifier.size(28.dp)) }
        Column {
            Text(title, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
    }
}
