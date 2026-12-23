package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.core.model.SkinVariant
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class Face3D(
    val corners: List<Vec3>,
    val color: Color,
    val avgZ: Float
)

/**
 * Интерактивный 3D-превьювер скина персонажа Minecraft (Steve / Alex)
 * с перспективой, освещением граней, плащом и вращением пальцем.
 */
@Composable
fun SkinPreview3D(
    accentColor: Color,
    skinVariant: SkinVariant = SkinVariant.STEVE,
    showCape: Boolean = true,
    modifier: Modifier = Modifier
) {
    var yaw by remember { mutableFloatStateOf(-0.48f) }
    var pitch by remember { mutableFloatStateOf(0.16f) }

    val infiniteTransition = rememberInfiniteTransition(label = "skin_idle")
    val idleAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "skin_breath"
    )

    val autoYaw = yaw + sin(idleAngle) * 0.22f
    val limbSwing = sin(idleAngle * 2f) * 0.08f
    val armWidth = if (skinVariant == SkinVariant.ALEX) 3f else 4f

    Box(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                yaw += dragAmount.x * 0.012f
                pitch = (pitch - dragAmount.y * 0.008f).coerceIn(-0.65f, 0.75f)
            }
        }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scale = size.minDimension / 44f
            val center = Offset(size.width * 0.5f, size.height * 0.54f)

            // Тень-платформа под персонажем
            drawOval(
                color = accentColor.copy(alpha = 0.20f),
                topLeft = Offset(center.x - 10f * scale, center.y + 13.8f * scale),
                size = androidx.compose.ui.geometry.Size(20f * scale, 5.2f * scale)
            )
            drawOval(
                color = Color.Black.copy(alpha = 0.45f),
                topLeft = Offset(center.x - 7.5f * scale, center.y + 14.5f * scale),
                size = androidx.compose.ui.geometry.Size(15f * scale, 3.6f * scale)
            )

            val faces = mutableListOf<Face3D>()
            val skinBase = Color(0xFFD7A582)
            val hairBase = Color(0xFF3E291F)
            val jacketBase = Color(0xFF232C38)
            val trimColor = accentColor
            val pantsBase = Color(0xFF1A2230)
            val bootsBase = Color(0xFF12161B)

            // Голова
            addBox(faces, cx = 0f, cy = -12f, cz = 0f, w = 8f, h = 8f, d = 8f,
                front = skinBase, back = hairBase, side = Color(0xFFC99674), top = hairBase, bottom = skinBase,
                yaw = autoYaw, pitch = pitch)
            // Волосы / козырёк
            addBox(faces, cx = 0f, cy = -14.8f, cz = 0f, w = 8.4f, h = 2.6f, d = 8.4f,
                front = hairBase, back = hairBase, side = hairBase, top = Color(0xFF4D3428), bottom = hairBase,
                yaw = autoYaw, pitch = pitch)
            // Светящийся визор / глаза
            addBox(faces, cx = -1.9f, cy = -11.4f, cz = 4.08f, w = 1.6f, h = 1.1f, d = 0.2f,
                front = trimColor, back = trimColor, side = trimColor, top = trimColor, bottom = trimColor,
                yaw = autoYaw, pitch = pitch)
            addBox(faces, cx = 1.9f, cy = -11.4f, cz = 4.08f, w = 1.6f, h = 1.1f, d = 0.2f,
                front = trimColor, back = trimColor, side = trimColor, top = trimColor, bottom = trimColor,
                yaw = autoYaw, pitch = pitch)

            // Торс
            addBox(faces, cx = 0f, cy = -2f, cz = 0f, w = 8f, h = 12f, d = 4f,
                front = jacketBase, back = jacketBase, side = Color(0xFF1B232D), top = jacketBase, bottom = jacketBase,
                yaw = autoYaw, pitch = pitch)
            // Акцентная полоса на груди (логотип Monolith)
            addBox(faces, cx = 0f, cy = -3.4f, cz = 2.08f, w = 3.2f, h = 3.2f, d = 0.2f,
                front = trimColor, back = trimColor, side = trimColor, top = trimColor, bottom = trimColor,
                yaw = autoYaw, pitch = pitch)

            // Руки
            val armOffset = 4f + armWidth / 2f
            addBox(faces, cx = -armOffset, cy = -2f, cz = limbSwing * 4f, w = armWidth, h = 12f, d = 4f,
                front = Color(0xFF283341), back = jacketBase, side = Color(0xFF1E2631), top = jacketBase, bottom = skinBase,
                yaw = autoYaw, pitch = pitch)
            addBox(faces, cx = armOffset, cy = -2f, cz = -limbSwing * 4f, w = armWidth, h = 12f, d = 4f,
                front = Color(0xFF283341), back = jacketBase, side = Color(0xFF1E2631), top = jacketBase, bottom = skinBase,
                yaw = autoYaw, pitch = pitch)

            // Ноги
            addBox(faces, cx = -2f, cy = 9.8f, cz = -limbSwing * 4f, w = 4f, h = 11.6f, d = 4f,
                front = pantsBase, back = pantsBase, side = Color(0xFF151C27), top = pantsBase, bottom = bootsBase,
                yaw = autoYaw, pitch = pitch)
            addBox(faces, cx = 2f, cy = 9.8f, cz = limbSwing * 4f, w = 4f, h = 11.6f, d = 4f,
                front = pantsBase, back = pantsBase, side = Color(0xFF151C27), top = pantsBase, bottom = bootsBase,
                yaw = autoYaw, pitch = pitch)

            // Плащ за спиной
            if (showCape) {
                addBox(faces, cx = 0f, cy = 0.5f, cz = -2.9f - sin(idleAngle).coerceAtLeast(0f) * 0.8f,
                    w = 7.6f, h = 13.5f, d = 0.7f,
                    front = Color(0xFF10151C), back = trimColor.copy(alpha = 0.82f),
                    side = Color(0xFF141B24), top = trimColor, bottom = trimColor.copy(alpha = 0.7f),
                    yaw = autoYaw, pitch = pitch)
            }

            // Сортировка по глубине (Painter's Algorithm)
            faces.sortBy { it.avgZ }
            faces.forEach { face -> drawFace(face, center, scale) }
        }
    }
}

private fun rotatePoint(p: Vec3, yaw: Float, pitch: Float): Vec3 {
    val cosY = cos(yaw)
    val sinY = sin(yaw)
    val x1 = p.x * cosY + p.z * sinY
    val z1 = -p.x * sinY + p.z * cosY

    val cosP = cos(pitch)
    val sinP = sin(pitch)
    val y2 = p.y * cosP - z1 * sinP
    val z2 = p.y * sinP + z1 * cosP
    return Vec3(x1, y2, z2)
}

private fun addBox(
    out: MutableList<Face3D>,
    cx: Float,
    cy: Float,
    cz: Float,
    w: Float,
    h: Float,
    d: Float,
    front: Color,
    back: Color,
    side: Color,
    top: Color,
    bottom: Color,
    yaw: Float,
    pitch: Float
) {
    val hw = w / 2f
    val hh = h / 2f
    val hd = d / 2f
    val v = listOf(
        Vec3(cx - hw, cy - hh, cz - hd), // 0
        Vec3(cx + hw, cy - hh, cz - hd), // 1
        Vec3(cx + hw, cy + hh, cz - hd), // 2
        Vec3(cx - hw, cy + hh, cz - hd), // 3
        Vec3(cx - hw, cy - hh, cz + hd), // 4
        Vec3(cx + hw, cy - hh, cz + hd), // 5
        Vec3(cx + hw, cy + hh, cz + hd), // 6
        Vec3(cx - hw, cy + hh, cz + hd)  // 7
    ).map { rotatePoint(it, yaw, pitch) }

    fun pushFace(idx: List<Int>, baseColor: Color, shade: Float) {
        val pts = idx.map { v[it] }
        val avgZ = pts.sumOf { it.z.toDouble() }.toFloat() / 4f
        val shaded = Color(
            red = (baseColor.red * shade).coerceIn(0f, 1f),
            green = (baseColor.green * shade).coerceIn(0f, 1f),
            blue = (baseColor.blue * shade).coerceIn(0f, 1f),
            alpha = baseColor.alpha
        )
        out += Face3D(pts, shaded, avgZ)
    }

    pushFace(listOf(4, 5, 6, 7), front, 1.0f)
    pushFace(listOf(1, 0, 3, 2), back, 0.72f)
    pushFace(listOf(0, 4, 7, 3), side, 0.86f)
    pushFace(listOf(5, 1, 2, 6), side, 0.92f)
    pushFace(listOf(0, 1, 5, 4), top, 1.08f)
    pushFace(listOf(3, 2, 6, 7), bottom, 0.65f)
}

private fun DrawScope.drawFace(face: Face3D, center: Offset, scale: Float) {
    val cameraDist = 68f
    val path = Path()
    face.corners.forEachIndexed { idx, p ->
        val perspective = cameraDist / (cameraDist - p.z)
        val sx = center.x + p.x * scale * perspective
        val sy = center.y + p.y * scale * perspective
        if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
    }
    path.close()
    drawPath(path = path, color = face.color)
    drawPath(path = path, color = Color.White.copy(alpha = 0.08f), style = Stroke(width = 1f))
}
