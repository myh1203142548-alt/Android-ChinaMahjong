package com.chinamahjong.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chinamahjong.app.model.TileSuit
import com.chinamahjong.app.model.TileType
import com.chinamahjong.app.ui.theme.MahjongColors

private val WanCharColor = Color(0xFF172C4C)
private val RedInk = Color(0xFFC92E26)
private val GreenInk = Color(0xFF14764B)
private val BlueInk = Color(0xFF1A4F8B)
private val GoldInk = Color(0xFFC78A1F)

@Composable
fun MahjongTileView(
    tileType: TileType?,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    faceDown: Boolean = false,
    isSelected: Boolean = false,
    isWildcard: Boolean = false,
    wildcardLabel: String = "赖",
    isVoid: Boolean = false,
    isTingLead: Boolean = false,
    isLastDiscard: Boolean = false,
    dimmed: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val textMeasurer = rememberTextMeasurer()
    val liftY = if (isSelected) (-9).dp else 0.dp
    val interactionSource = remember { MutableInteractionSource() }

    val pulse = if (isLastDiscard) {
        val transition = rememberInfiniteTransition(label = "lastDiscardPulse")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 550, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseAlpha"
        )
        anim
    } else {
        0f
    }

    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .offset(y = liftY)
            .size(width, height)
            .graphicsLayer {
                if (isLastDiscard) {
                    val scale = 1.07f + pulse * 0.04f
                    scaleX = scale
                    scaleY = scale
                }
            }
            .then(clickModifier)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val corner = w * 0.14f
            val bevelH = h * 0.08f
            val faceH = h - bevelH

            // Pulsing outer halo for newly discarded tile
            if (isLastDiscard) {
                val glowPad = w * (0.14f + pulse * 0.09f)
                drawRoundRect(
                    color = Color(0xFFFF4D3D).copy(alpha = 0.42f + pulse * 0.30f),
                    topLeft = Offset(-glowPad, -glowPad * 0.85f),
                    size = Size(w + glowPad * 2f, h + glowPad * 1.7f),
                    cornerRadius = CornerRadius(corner * 1.6f, corner * 1.6f)
                )
                val innerGlow = w * 0.06f
                drawRoundRect(
                    color = Color(0xFFFFD54F).copy(alpha = 0.55f + pulse * 0.35f),
                    topLeft = Offset(-innerGlow, -innerGlow * 0.85f),
                    size = Size(w + innerGlow * 2f, h + innerGlow * 1.7f),
                    cornerRadius = CornerRadius(corner * 1.3f, corner * 1.3f)
                )
            }

            // Drop shadow
            drawRoundRect(
                color = Color(0x55000000),
                topLeft = Offset(w * 0.04f, h * 0.05f),
                size = Size(w * 0.96f, h * 0.96f),
                cornerRadius = CornerRadius(corner, corner)
            )

            if (faceDown || tileType == null) {
                // Face-down jade tile back
                drawRoundRect(
                    color = MahjongColors.TileJadeBackDeep,
                    topLeft = Offset(0f, bevelH * 0.5f),
                    size = Size(w, h - bevelH * 0.5f),
                    cornerRadius = CornerRadius(corner, corner)
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF218F68), MahjongColors.TileJadeBack)
                    ),
                    topLeft = Offset.Zero,
                    size = Size(w, faceH + bevelH * 0.2f),
                    cornerRadius = CornerRadius(corner, corner)
                )
                drawRoundRect(
                    color = Color(0x55E6B85C),
                    topLeft = Offset(w * 0.12f, h * 0.10f),
                    size = Size(w * 0.76f, faceH * 0.80f),
                    cornerRadius = CornerRadius(corner * 0.6f, corner * 0.6f),
                    style = Stroke(width = maxOf(1f, w * 0.03f))
                )
                return@Canvas
            }

            // 3D Jade Bottom/Side Edge
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(MahjongColors.TileJadeBack, MahjongColors.TileJadeBackDeep)
                ),
                topLeft = Offset(0f, bevelH * 0.45f),
                size = Size(w, h - bevelH * 0.45f),
                cornerRadius = CornerRadius(corner, corner)
            )

            // Ivory front face
            val faceBrush = when {
                isLastDiscard -> Brush.verticalGradient(listOf(Color(0xFFFFFDF0), Color(0xFFFFE699)))
                isSelected -> Brush.verticalGradient(listOf(Color(0xFFFFFEF9), Color(0xFFFFF2CF)))
                isVoid || dimmed -> Brush.verticalGradient(listOf(Color(0xFFE7E2D8), Color(0xFFD6CFC2)))
                else -> Brush.verticalGradient(listOf(MahjongColors.TileIvoryTop, MahjongColors.TileIvoryBottom))
            }
            drawRoundRect(
                brush = faceBrush,
                topLeft = Offset.Zero,
                size = Size(w, faceH),
                cornerRadius = CornerRadius(corner, corner)
            )

            // Face border / highlight ring
            val borderColor = when {
                isLastDiscard -> if (pulse > 0.5f) Color(0xFFFF3D2E) else MahjongColors.ImperialGold
                isSelected -> MahjongColors.ImperialGold
                isWildcard -> RedInk.copy(alpha = 0.75f)
                else -> Color(0xFFD6CBB5)
            }
            val borderWidth = if (isLastDiscard) {
                maxOf(2.5f, w * 0.08f)
            } else if (isSelected) {
                maxOf(2f, w * 0.06f)
            } else {
                maxOf(1f, w * 0.025f)
            }
            drawRoundRect(
                color = borderColor,
                topLeft = Offset(borderWidth * 0.5f, borderWidth * 0.5f),
                size = Size(w - borderWidth, faceH - borderWidth),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = borderWidth)
            )

            // Center Tile Artwork
            drawTileArtwork(
                tileType = tileType,
                faceW = w,
                faceH = faceH,
                textMeasurer = textMeasurer
            )

            // Badges
            if (isWildcard) {
                drawCornerBadge(
                    label = wildcardLabel,
                    bgColor = RedInk,
                    textColor = Color.White,
                    faceW = w,
                    faceH = faceH,
                    topRight = false,
                    textMeasurer = textMeasurer
                )
            }
            if (isVoid) {
                drawCornerBadge(
                    label = "缺",
                    bgColor = Color(0xFF6B2020),
                    textColor = Color(0xFFFFD6D6),
                    faceW = w,
                    faceH = faceH,
                    topRight = true,
                    textMeasurer = textMeasurer
                )
            } else if (isTingLead) {
                drawCircle(
                    color = MahjongColors.ImperialGold,
                    radius = w * 0.09f,
                    center = Offset(w * 0.84f, faceH * 0.14f)
                )
                drawCircle(
                    color = Color(0xFF7A4B00),
                    radius = w * 0.09f,
                    center = Offset(w * 0.84f, faceH * 0.14f),
                    style = Stroke(width = maxOf(1f, w * 0.02f))
                )
            }
        }
    }
}

private fun DrawScope.drawCornerBadge(
    label: String,
    bgColor: Color,
    textColor: Color,
    faceW: Float,
    faceH: Float,
    topRight: Boolean,
    textMeasurer: TextMeasurer
) {
    val badgeSize = faceW * 0.34f
    val left = if (topRight) faceW - badgeSize - faceW * 0.04f else faceW * 0.04f
    val top = faceH * 0.04f
    drawRoundRect(
        color = bgColor,
        topLeft = Offset(left, top),
        size = Size(badgeSize, badgeSize * 0.92f),
        cornerRadius = CornerRadius(badgeSize * 0.25f, badgeSize * 0.25f)
    )
    val fontSizeSp = (badgeSize * 0.62f / density).coerceIn(6f, 13f).sp
    val measured = textMeasurer.measure(
        text = label,
        style = TextStyle(color = textColor, fontSize = fontSizeSp, fontWeight = FontWeight.Bold)
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(
            left + (badgeSize - measured.size.width) / 2f,
            top + (badgeSize * 0.92f - measured.size.height) / 2f
        )
    )
}

private fun DrawScope.drawTileArtwork(
    tileType: TileType,
    faceW: Float,
    faceH: Float,
    textMeasurer: TextMeasurer
) {
    when (tileType.suit) {
        TileSuit.WAN -> drawWanTile(tileType.rank, faceW, faceH, textMeasurer)
        TileSuit.TIAO -> drawTiaoTile(tileType.rank, faceW, faceH)
        TileSuit.TONG -> drawTongTile(tileType.rank, faceW, faceH)
        TileSuit.WIND -> drawWindTile(tileType, faceW, faceH, textMeasurer)
        TileSuit.DRAGON -> drawDragonTile(tileType, faceW, faceH, textMeasurer)
        TileSuit.FLOWER -> drawFlowerTile(tileType, faceW, faceH, textMeasurer)
    }
}

private fun DrawScope.drawCenteredText(
    text: String,
    color: Color,
    centerX: Float,
    centerY: Float,
    fontPx: Float,
    weight: FontWeight,
    textMeasurer: TextMeasurer
) {
    val sp = (fontPx / density).coerceAtLeast(5f).sp
    val layout = textMeasurer.measure(
        text = text,
        style = TextStyle(color = color, fontSize = sp, fontWeight = weight)
    )
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(centerX - layout.size.width / 2f, centerY - layout.size.height / 2f)
    )
}

private fun DrawScope.drawWanTile(
    rank: Int,
    w: Float,
    h: Float,
    textMeasurer: TextMeasurer
) {
    val numChars = arrayOf("", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    drawCenteredText(
        text = numChars[rank],
        color = WanCharColor,
        centerX = w * 0.5f,
        centerY = h * 0.28f,
        fontPx = w * 0.40f,
        weight = FontWeight.ExtraBold,
        textMeasurer = textMeasurer
    )
    drawCenteredText(
        text = "萬",
        color = RedInk,
        centerX = w * 0.5f,
        centerY = h * 0.69f,
        fontPx = w * 0.46f,
        weight = FontWeight.ExtraBold,
        textMeasurer = textMeasurer
    )
}

private fun DrawScope.drawWindTile(
    tileType: TileType,
    w: Float,
    h: Float,
    textMeasurer: TextMeasurer
) {
    val ch = when (tileType) {
        TileType.WIND_EAST -> "東"
        TileType.WIND_SOUTH -> "南"
        TileType.WIND_WEST -> "西"
        TileType.WIND_NORTH -> "北"
        else -> ""
    }
    drawCenteredText(
        text = ch,
        color = WanCharColor,
        centerX = w * 0.5f,
        centerY = h * 0.50f,
        fontPx = w * 0.62f,
        weight = FontWeight.ExtraBold,
        textMeasurer = textMeasurer
    )
}

private fun DrawScope.drawDragonTile(
    tileType: TileType,
    w: Float,
    h: Float,
    textMeasurer: TextMeasurer
) {
    when (tileType) {
        TileType.DRAGON_RED -> drawCenteredText(
            text = "中",
            color = RedInk,
            centerX = w * 0.5f,
            centerY = h * 0.50f,
            fontPx = w * 0.66f,
            weight = FontWeight.ExtraBold,
            textMeasurer = textMeasurer
        )
        TileType.DRAGON_GREEN -> drawCenteredText(
            text = "發",
            color = GreenInk,
            centerX = w * 0.5f,
            centerY = h * 0.50f,
            fontPx = w * 0.62f,
            weight = FontWeight.ExtraBold,
            textMeasurer = textMeasurer
        )
        TileType.DRAGON_WHITE -> {
            val padX = w * 0.19f
            val padY = h * 0.16f
            val bw = w - padX * 2
            val bh = h - padY * 2
            val stroke = maxOf(1.5f, w * 0.065f)
            drawRoundRect(
                color = BlueInk,
                topLeft = Offset(padX, padY),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                style = Stroke(width = stroke)
            )
            drawRoundRect(
                color = BlueInk.copy(alpha = 0.45f),
                topLeft = Offset(padX + stroke * 1.1f, padY + stroke * 1.1f),
                size = Size(bw - stroke * 2.2f, bh - stroke * 2.2f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                style = Stroke(width = maxOf(1f, stroke * 0.45f))
            )
        }
        else -> {}
    }
}

private fun DrawScope.drawFlowerTile(
    tileType: TileType,
    w: Float,
    h: Float,
    textMeasurer: TextMeasurer
) {
    val ch = tileType.shortLabel
    val isSeason = tileType.rank <= 4
    val mainColor = if (isSeason) RedInk else GreenInk
    drawRoundRect(
        color = GoldInk.copy(alpha = 0.35f),
        topLeft = Offset(w * 0.12f, h * 0.10f),
        size = Size(w * 0.76f, h * 0.80f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
        style = Stroke(width = maxOf(1f, w * 0.03f))
    )
    drawCenteredText(
        text = ch,
        color = mainColor,
        centerX = w * 0.5f,
        centerY = h * 0.45f,
        fontPx = w * 0.54f,
        weight = FontWeight.ExtraBold,
        textMeasurer = textMeasurer
    )
    drawCenteredText(
        text = "花",
        color = GoldInk,
        centerX = w * 0.5f,
        centerY = h * 0.78f,
        fontPx = w * 0.24f,
        weight = FontWeight.Bold,
        textMeasurer = textMeasurer
    )
}

private fun DrawScope.drawTongTile(rank: Int, w: Float, h: Float) {
    if (rank == 1) {
        val cx = w * 0.5f
        val cy = h * 0.5f
        val rOuter = minOf(w, h) * 0.37f
        drawCircle(color = GreenInk, radius = rOuter, center = Offset(cx, cy))
        drawCircle(color = MahjongColors.TileIvoryTop, radius = rOuter * 0.80f, center = Offset(cx, cy))
        drawCircle(color = BlueInk, radius = rOuter * 0.72f, center = Offset(cx, cy))
        drawCircle(color = MahjongColors.TileIvoryTop, radius = rOuter * 0.46f, center = Offset(cx, cy))
        drawCircle(color = RedInk, radius = rOuter * 0.36f, center = Offset(cx, cy))
        drawCircle(color = MahjongColors.TileIvoryTop, radius = rOuter * 0.13f, center = Offset(cx, cy))
        return
    }

    val radius = when {
        rank <= 3 -> w * 0.15f
        rank <= 6 -> w * 0.13f
        else -> w * 0.115f
    }

    fun pip(nx: Float, ny: Float, color: Color) {
        val c = Offset(w * nx, h * ny)
        drawCircle(color = color, radius = radius, center = c)
        drawCircle(color = MahjongColors.TileIvoryTop, radius = radius * 0.52f, center = c)
        drawCircle(color = color, radius = radius * 0.28f, center = c)
    }

    when (rank) {
        2 -> {
            pip(0.5f, 0.28f, GreenInk)
            pip(0.5f, 0.72f, BlueInk)
        }
        3 -> {
            pip(0.28f, 0.22f, BlueInk)
            pip(0.50f, 0.50f, RedInk)
            pip(0.72f, 0.78f, GreenInk)
        }
        4 -> {
            pip(0.30f, 0.28f, BlueInk); pip(0.70f, 0.28f, GreenInk)
            pip(0.30f, 0.72f, GreenInk); pip(0.70f, 0.72f, BlueInk)
        }
        5 -> {
            pip(0.28f, 0.24f, BlueInk); pip(0.72f, 0.24f, GreenInk)
            pip(0.50f, 0.50f, RedInk)
            pip(0.28f, 0.76f, GreenInk); pip(0.72f, 0.76f, BlueInk)
        }
        6 -> {
            pip(0.31f, 0.22f, GreenInk); pip(0.69f, 0.22f, GreenInk)
            pip(0.31f, 0.54f, RedInk); pip(0.69f, 0.54f, RedInk)
            pip(0.31f, 0.80f, RedInk); pip(0.69f, 0.80f, RedInk)
        }
        7 -> {
            pip(0.27f, 0.17f, GreenInk); pip(0.50f, 0.25f, GreenInk); pip(0.73f, 0.33f, GreenInk)
            pip(0.31f, 0.57f, RedInk); pip(0.69f, 0.57f, RedInk)
            pip(0.31f, 0.82f, RedInk); pip(0.69f, 0.82f, RedInk)
        }
        8 -> {
            for (y in listOf(0.18f, 0.39f, 0.61f, 0.82f)) {
                pip(0.31f, y, BlueInk)
                pip(0.69f, y, BlueInk)
            }
        }
        9 -> {
            val ys = listOf(0.20f, 0.50f, 0.80f)
            val cols = listOf(GreenInk, RedInk, BlueInk)
            for (r in 0..2) {
                for (c in 0..2) {
                    pip(0.24f + c * 0.26f, ys[r], cols[r])
                }
            }
        }
    }
}

private fun DrawScope.drawTiaoTile(rank: Int, w: Float, h: Float) {
    if (rank == 1) {
        // Stylized Yaoji (sparrow/peacock) vector motif
        val cx = w * 0.52f
        val cy = h * 0.52f
        // Tail feathers
        val tail = Path().apply {
            moveTo(cx - w * 0.04f, cy + h * 0.08f)
            lineTo(cx - w * 0.24f, cy + h * 0.28f)
            lineTo(cx - w * 0.10f, cy + h * 0.26f)
            lineTo(cx - w * 0.06f, cy + h * 0.34f)
            lineTo(cx + w * 0.04f, cy + h * 0.16f)
            close()
        }
        drawPath(tail, color = GreenInk)
        // Body
        drawOval(
            color = GreenInk,
            topLeft = Offset(cx - w * 0.17f, cy - h * 0.12f),
            size = Size(w * 0.32f, h * 0.30f)
        )
        // Red breast
        drawOval(
            color = RedInk,
            topLeft = Offset(cx - w * 0.08f, cy - h * 0.05f),
            size = Size(w * 0.18f, h * 0.17f)
        )
        // Head & Crest
        drawCircle(color = GreenInk, radius = w * 0.11f, center = Offset(cx + w * 0.02f, cy - h * 0.17f))
        drawCircle(color = Color.White, radius = w * 0.03f, center = Offset(cx + w * 0.05f, cy - h * 0.18f))
        // Beak
        val beak = Path().apply {
            moveTo(cx + w * 0.11f, cy - h * 0.19f)
            lineTo(cx + w * 0.24f, cy - h * 0.15f)
            lineTo(cx + w * 0.11f, cy - h * 0.13f)
            close()
        }
        drawPath(beak, color = GoldInk)
        // Bamboo perch
        drawLine(
            color = BlueInk,
            start = Offset(w * 0.18f, h * 0.80f),
            end = Offset(w * 0.82f, h * 0.72f),
            strokeWidth = maxOf(2f, w * 0.06f),
            cap = StrokeCap.Round
        )
        return
    }

    fun stalk(nx: Float, nyTop: Float, nyBot: Float, color: Color, thickness: Float = w * 0.095f) {
        val x = w * nx
        val y1 = h * nyTop
        val y2 = h * nyBot
        drawLine(
            color = color,
            start = Offset(x, y1),
            end = Offset(x, y2),
            strokeWidth = thickness,
            cap = StrokeCap.Round
        )
        // Highlight inner line + 2 bamboo nodes
        drawLine(
            color = Color.White.copy(alpha = 0.45f),
            start = Offset(x, y1 + thickness * 0.3f),
            end = Offset(x, y2 - thickness * 0.3f),
            strokeWidth = maxOf(1f, thickness * 0.24f)
        )
        val midY = (y1 + y2) / 2f
        drawLine(
            color = color,
            start = Offset(x - thickness * 0.65f, midY),
            end = Offset(x + thickness * 0.65f, midY),
            strokeWidth = maxOf(1.5f, thickness * 0.35f),
            cap = StrokeCap.Round
        )
    }

    when (rank) {
        2 -> {
            stalk(0.50f, 0.16f, 0.44f, GreenInk)
            stalk(0.50f, 0.56f, 0.84f, GreenInk)
        }
        3 -> {
            stalk(0.50f, 0.16f, 0.44f, GreenInk)
            stalk(0.32f, 0.56f, 0.84f, GreenInk)
            stalk(0.68f, 0.56f, 0.84f, GreenInk)
        }
        4 -> {
            stalk(0.32f, 0.16f, 0.44f, GreenInk); stalk(0.68f, 0.16f, 0.44f, BlueInk)
            stalk(0.32f, 0.56f, 0.84f, BlueInk); stalk(0.68f, 0.56f, 0.84f, GreenInk)
        }
        5 -> {
            stalk(0.28f, 0.16f, 0.44f, GreenInk); stalk(0.72f, 0.16f, 0.44f, BlueInk)
            stalk(0.50f, 0.37f, 0.63f, RedInk)
            stalk(0.28f, 0.56f, 0.84f, BlueInk); stalk(0.72f, 0.56f, 0.84f, GreenInk)
        }
        6 -> {
            for (nx in listOf(0.26f, 0.50f, 0.74f)) {
                stalk(nx, 0.16f, 0.44f, GreenInk)
                stalk(nx, 0.56f, 0.84f, GreenInk)
            }
        }
        7 -> {
            stalk(0.50f, 0.12f, 0.33f, RedInk, w * 0.085f)
            for (nx in listOf(0.26f, 0.50f, 0.74f)) {
                stalk(nx, 0.39f, 0.60f, GreenInk, w * 0.085f)
                stalk(nx, 0.66f, 0.87f, BlueInk, w * 0.085f)
            }
        }
        8 -> {
            // Top 4 & Bottom 4 symmetric M/W arrangement
            for (nx in listOf(0.24f, 0.41f, 0.59f, 0.76f)) {
                stalk(nx, 0.16f, 0.43f, GreenInk, w * 0.075f)
                stalk(nx, 0.57f, 0.84f, GreenInk, w * 0.075f)
            }
        }
        9 -> {
            for (r in listOf(0.13f to 0.34f, 0.39f to 0.60f, 0.66f to 0.87f)) {
                stalk(0.26f, r.first, r.second, GreenInk, w * 0.08f)
                stalk(0.50f, r.first, r.second, RedInk, w * 0.08f)
                stalk(0.74f, r.first, r.second, BlueInk, w * 0.08f)
            }
        }
    }
}
