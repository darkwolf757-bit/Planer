package com.example.shift

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val prism = listOf(Color(0xFFB45CFF), Color(0xFFFF5C93), Color(0xFFFF9F5C), Color(0xFFFFE07A), Color(0xFF6EE7B7), Color(0xFF5CC8FF))
val ink = Color(0xFF8B6BA0)

val soap = listOf(Color(0xCCFF7AD9), Color(0x66FFFFFF), Color(0xCC6FD8FF), Color(0x55FFFFFF), Color(0xCCFFE27A), Color(0xCCFF7AD9))

@Composable
fun Backdrop() {
    val skin = skins[Prefs.skin]
    val k by animateFloatAsState(if (Prefs.dark) 1f else 0f, tween(1500), label = "back")
    val bg = Prefs.bg
    val colors = if (bg > 0) {
        val b = backgrounds[(bg - 1).coerceIn(0, backgrounds.size - 1)]
        listOf(Color(b[0]), Color(b[1]))
    } else List(2) { androidx.compose.ui.graphics.lerp(Color(skin.light[it]), Color(skin.dark[it]), k) }
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(colors))) {
        if (Prefs.skin == 0 && bg == 0) Canvas(Modifier.fillMaxSize().blur(14.dp)) {
            val random = java.util.Random(7)
            repeat(14) {
                val r = size.width * (0.04f + random.nextFloat() * random.nextFloat() * 0.2f)
                val c = Offset(size.width * random.nextFloat(), size.height * random.nextFloat())
                drawCircle(Brush.radialGradient(0.6f to Color.Transparent, 1f to Color.White.copy(alpha = 0.22f), center = c, radius = r), r, c)
                drawCircle(Brush.sweepGradient(soap, c), r, c, style = Stroke(r * 0.04f + 1f))
                drawOval(Color.White.copy(alpha = 0.7f), Offset(c.x - r * 0.55f, c.y - r * 0.65f), Size(r * 0.4f, r * 0.22f))
            }
        }
    }
}

fun Modifier.glassBar(): Modifier {
    val shape = RoundedCornerShape(if (Prefs.skin == 0) 24.dp else skins[Prefs.skin].radius.dp)
    val base = if (Prefs.dark) Color(0xFF121A20) else Color.White
    return clip(shape).background(Brush.verticalGradient(listOf(base.copy(alpha = 0.25f), base.copy(alpha = 0.55f))))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0.08f))), shape)
}

fun Modifier.bubble(color: Color, selected: Boolean): Modifier {
    if (Prefs.skin != 0) {
        val flat = RoundedCornerShape(skins[Prefs.skin].radius.dp)
        return clip(flat).background(color.copy(alpha = if (selected) 0.4f else 0.12f))
            .border(if (selected) 2.dp else 1.dp, color.copy(alpha = 0.7f), flat)
    }
    val shape = RoundedCornerShape(50)
    val glass = Color.White.copy(alpha = if (Prefs.dark) 0.1f else 0.5f)
    return clip(shape).background(glass).background(color.copy(alpha = if (selected) 0.5f else 0.1f))
        .border(if (selected) 2.dp else 1.dp, Brush.sweepGradient(soap), shape)
}

@Composable
fun Modifier.press(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.88f else 1f, spring(0.4f, 500f), label = "press")
    return scale(s)
}
