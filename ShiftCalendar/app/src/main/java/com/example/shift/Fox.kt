package com.example.shift

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*

@Composable
fun Modifier.frost(source: GraphicsLayer): Modifier {
    val blurred = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            blurred.record { translate(-at.x, -at.y) { drawLayer(source) } }
            blurred.renderEffect = BlurEffect(45f, 45f, TileMode.Clamp)
            drawLayer(blurred)
        }
    }
}

private val orange = Color(0xFFF07F32)
private val deep = Color(0xFFC4541C)
private val dark = Color(0xFF3B2116)

@Composable
fun Fox(walking: Boolean, phase: Float, modifier: Modifier) = Canvas(modifier) {
    val k = size.minDimension / 100
    val fur = Brush.verticalGradient(listOf(orange, deep), 10 * k, 95 * k)
    fun shape(brush: Brush, start: Offset, vararg v: Float) {
        val p = Path().apply {
            moveTo(start.x * k, start.y * k)
            for (i in 0..v.size - 4 step 4) quadraticBezierTo(v[i] * k, v[i + 1] * k, v[i + 2] * k, v[i + 3] * k)
            close()
        }
        drawPath(p, brush)
    }
    fun oval(c: Color, x: Float, y: Float, w: Float, h: Float) = drawOval(c, Offset(x * k, y * k), Size(w * k, h * k))
    val white = SolidColor(Color(0xFFFFF7EE))
    if (walking) {
        shape(fur, Offset(30f, 55f), 8f, 30f, -4f, 52f, 6f, 72f, 34f, 66f)
        shape(white, Offset(-1f, 57f), -4f, 66f, 6f, 72f, 14f, 66f, -1f, 57f)
        listOf(Offset(32f, 62f) to Offset(16f, 82f), Offset(42f, 64f) to Offset(30f, 86f),
            Offset(66f, 58f) to Offset(86f, 72f), Offset(72f, 54f) to Offset(94f, 62f)).forEach {
            drawLine(dark, it.first * k, it.second * k, 6 * k, StrokeCap.Round)
        }
        shape(fur, Offset(25f, 58f), 44f, 34f, 70f, 40f, 84f, 56f, 60f, 66f, 40f, 74f, 25f, 58f)
        shape(fur, Offset(64f, 46f), 66f, 24f, 72f, 22f, 76f, 32f, 84f, 34f, 99f, 48f, 82f, 56f, 70f, 56f, 64f, 46f)
        shape(SolidColor(dark), Offset(66f, 32f), 62f, 14f, 68f, 14f, 76f, 20f, 76f, 32f)
        shape(white, Offset(70f, 50f), 84f, 44f, 97f, 49f, 80f, 62f, 70f, 50f)
        drawCircle(dark, 2.3f * k, Offset(81f * k, 41f * k))
        drawCircle(dark, 2.8f * k, Offset(96f * k, 49f * k))
    } else {
        shape(fur, Offset(62f, 92f), 100f, 96f, 92f, 58f, 86f, 74f, 68f, 76f)
        shape(white, Offset(92f, 62f), 98f, 72f, 94f, 80f, 86f, 74f, 92f, 62f)
        shape(fur, Offset(34f, 56f), 20f, 94f, 40f, 95f, 70f, 98f, 66f, 56f)
        shape(white, Offset(40f, 60f), 36f, 82f, 50f, 90f, 64f, 82f, 60f, 60f)
        oval(dark, 34f, 86f, 13f, 10f); oval(dark, 53f, 86f, 13f, 10f)
        shape(fur, Offset(18f, 40f), 14f, -4f, 24f, 4f, 40f, 12f, 45f, 26f)
        shape(fur, Offset(82f, 40f), 86f, -4f, 76f, 4f, 60f, 12f, 55f, 26f)
        shape(SolidColor(dark), Offset(23f, 30f), 20f, 6f, 26f, 11f, 34f, 16f, 37f, 25f)
        shape(SolidColor(dark), Offset(77f, 30f), 80f, 6f, 74f, 11f, 66f, 16f, 63f, 25f)
        shape(fur, Offset(14f, 46f), 24f, 14f, 50f, 18f, 76f, 14f, 86f, 46f, 70f, 66f, 50f, 72f, 30f, 66f, 14f, 46f)
        shape(white, Offset(14f, 46f), 36f, 46f, 50f, 62f, 50f, 72f, 30f, 68f, 30f, 66f, 14f, 46f)
        shape(white, Offset(86f, 46f), 64f, 46f, 50f, 62f, 50f, 72f, 70f, 68f, 70f, 66f, 86f, 46f)
        oval(dark, 31f, 38f, 9f, 10f); oval(dark, 60f, 38f, 9f, 10f)
        oval(Color.White, 35f, 40f, 3f, 3f); oval(Color.White, 64f, 40f, 3f, 3f)
        oval(dark, 45f, 58f, 10f, 7f)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FoxBar(page: Int, glass: GraphicsLayer, onPick: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val full = maxWidth
    val middle = 64.dp
    val side = (full - middle) / 2
    fun center(i: Int) = when (i) {
        0 -> side / 2 * 0.5f
        1 -> side / 2 * 1.5f
        4 -> full / 2
        2 -> full / 2 + middle / 2 + side / 4
        else -> full - side / 4
    }
    var from by remember { mutableStateOf(center(page)) }
    var to by remember { mutableStateOf(center(page)) }
    val p = remember { Animatable(1f) }
    LaunchedEffect(page, full) {
        val target = center(page)
        if (target == to) return@LaunchedEffect
        from = androidx.compose.ui.unit.lerp(from, to, p.value)
        to = target
        p.snapTo(0f)
        p.animateTo(1f, tween(750, easing = CubicBezierEasing(0.35f, 0f, 0.25f, 1f)))
    }
    fun pick(i: Int) {
        if (Prefs.haptic) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        onPick(i)
    }
    @Composable
    fun RowScope.Item(i: Int, name: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
        Column(Modifier.weight(1f).clickable { pick(i) }.padding(horizontal = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(40.dp, 30.dp).background(
                if (i == page) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.Transparent,
                RoundedCornerShape(14.dp)), Alignment.Center) {
                Icon(icon, name, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
            Text(name, fontSize = 9.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
    Column {
        if (Prefs.fox) {
            val size = Prefs.foxSize.coerceAtMost(84).dp
            val v = p.value
            val air = v < 0.86f
            val right = to >= from
            Fox(air, 0f, Modifier.offset(
                x = androidx.compose.ui.unit.lerp(from, to, v) - size / 2,
                y = (-sin(PI * v).toFloat() * 26 + if (page == 4) -8f else 0f).dp
            ).size(size).graphicsLayer {
                if (air) {
                    scaleX = if (right) 1f else -1f
                    rotationZ = (v - 0.45f) * 55f * (if (right) 1 else -1)
                } else {
                    val squash = sin(PI * (v - 0.86f) / 0.14f).toFloat() * 0.1f
                    scaleY = 1f - squash; scaleX = 1f + squash
                }
            })
        }
        Box(Modifier.fillMaxWidth()) {
            val radius = if (Prefs.skin == 0) 36.dp else skins[Prefs.skin].radius.dp
            Box(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(radius)).frost(glass).glassBar()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Row(Modifier.weight(1f)) {
                        Item(0, "График", Icons.Rounded.DateRange)
                        Item(1, "Деньги", Icons.Rounded.ShoppingCart)
                    }
                    Spacer(Modifier.width(middle))
                    Row(Modifier.weight(1f)) {
                        Item(2, "Карты", Icons.Rounded.Place)
                        Item(3, "Ещё", Icons.Rounded.Settings)
                    }
                }
            }
            Box(Modifier.align(Alignment.TopCenter).size(60.dp)
                .shadow(10.dp, androidx.compose.foundation.shape.CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFFFFE3C4), Color(0xFFFFA45C))))
                .border(if (page == 4) 3.dp else 1.5.dp, Color.White, androidx.compose.foundation.shape.CircleShape)
                .combinedClickable(onClick = { pick(4) }, onLongClick = {
                    context.startActivity(android.content.Intent(context, VoiceActivity::class.java))
                }), Alignment.Center) { Listener(false, Modifier.size(52.dp)) }
        }
    }
}
