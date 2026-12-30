package com.example.dram_app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dram_app.model.DrumKitCatalog
import com.example.dram_app.model.DrumKitType
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.DrumPadSpec
import com.example.dram_app.model.HitSource
import com.example.dram_app.model.PadVisualStyle
import com.example.dram_app.model.StickHand
import com.example.dram_app.model.VelocityLevel
import com.example.dram_app.ui.theme.LeftStickCyan
import com.example.dram_app.ui.theme.RightStickAmber
import com.example.dram_app.ui.theme.StudioBg
import com.example.dram_app.ui.theme.TextPrimary
import com.example.dram_app.viewmodel.PadFlashInfo
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Interactive GarageBand-style Full-Stage Visual Drum Kit.
 * - Multi-touch zero-delay press detection (velocity derived from center-vs-edge tap distance!)
 * - Kit-specific studio visuals (Acoustic chrome/brass, Chinese lacquer/rivets/gong, Electronic neon pads)
 * - Real-time shockwave + physical recoil animation for touch & BLE drumstick triggers
 * - Persistent L / R stick assignment badges directly on the assigned drums
 */
@Composable
fun DrumStage(
    selectedKit: DrumKitType,
    leftAssignedPad: DrumPadId,
    rightAssignedPad: DrumPadId,
    assigningHand: StickHand?,
    padFlashes: Map<DrumPadId, PadFlashInfo>,
    onPadHit: (DrumPadId, VelocityLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val pads = remember(selectedKit) { DrumKitCatalog.padsFor(selectedKit) }
    val density = LocalDensity.current

    val stageBackdrop = when (selectedKit) {
        DrumKitType.ACOUSTIC_ROCK -> Brush.radialGradient(
            colors = listOf(Color(0xFF202634), Color(0xFF12151D), StudioBg)
        )
        DrumKitType.CHINESE_PERCUSSION -> Brush.radialGradient(
            colors = listOf(Color(0xFF2B171A), Color(0xFF160E12), StudioBg)
        )
        DrumKitType.ELECTRONIC_808 -> Brush.radialGradient(
            colors = listOf(Color(0xFF191A30), Color(0xFF101320), StudioBg)
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(stageBackdrop)
    ) {
        val stageW = constraints.maxWidth.toFloat()
        val stageH = constraints.maxHeight.toFloat()
        val baseDiameterPx = min(stageW * 0.168f, stageH * 0.34f).coerceAtLeast(110f)

        // Subtle stage floor & Left/Right 4-drum zone divider
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.50f, size.height * 0.52f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.045f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = center
            )

            // Center divider separating Left 4 (Left Stick) and Right 4 (Right Stick)
            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.14f),
                        Color.Transparent
                    )
                ),
                start = Offset(size.width * 0.50f, 16f),
                end = Offset(size.width * 0.50f, size.height - 16f),
                strokeWidth = 2f
            )

            if (selectedKit == DrumKitType.ELECTRONIC_808) {
                val gridStep = 48f
                var gx = gridStep
                while (gx < size.width) {
                    drawLine(
                        color = Color(0xFF38BDF8).copy(alpha = 0.05f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, size.height),
                        strokeWidth = 1f
                    )
                    gx += gridStep
                }
                var gy = gridStep
                while (gy < size.height) {
                    drawLine(
                        color = Color(0xFF38BDF8).copy(alpha = 0.05f),
                        start = Offset(0f, gy),
                        end = Offset(size.width, gy),
                        strokeWidth = 1f
                    )
                    gy += gridStep
                }
            }
        }

        // Zone header pills for Left 4 / Right 4
        Text(
            text = "左手控制区 (4鼓)",
            color = LeftStickCyan.copy(alpha = 0.65f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 8.dp)
        )
        Text(
            text = "右手控制区 (4鼓)",
            color = RightStickAmber.copy(alpha = 0.65f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 12.dp, top = 8.dp)
        )

        // Draw each drum/cymbal pad
        pads.forEach { pad ->
            val diameterPx = baseDiameterPx * pad.relativeSize
            val diameterDp = with(density) { diameterPx.toDp() }
            val centerX = stageW * pad.normalizedX
            val centerY = stageH * pad.normalizedY
            val leftPx = (centerX - diameterPx / 2f).roundToInt()
            val topPx = (centerY - diameterPx / 2f).roundToInt()

            val isBoundLeft = (pad.id == leftAssignedPad)
            val isBoundRight = (pad.id == rightAssignedPad)
            val flash = padFlashes[pad.id]

            DrumPadNode(
                spec = pad,
                isBoundLeft = isBoundLeft,
                isBoundRight = isBoundRight,
                isAssignMode = assigningHand != null,
                flash = flash,
                onHit = { velocity -> onPadHit(pad.id, velocity) },
                modifier = Modifier
                    .offset { IntOffset(leftPx, topPx) }
                    .size(diameterDp)
            )
        }
    }
}

@Composable
private fun DrumPadNode(
    spec: DrumPadSpec,
    isBoundLeft: Boolean,
    isBoundRight: Boolean,
    isAssignMode: Boolean,
    flash: PadFlashInfo?,
    onHit: (VelocityLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val scaleAnim = remember { Animatable(1f) }
    val rippleAnim = remember { Animatable(0f) }

    LaunchedEffect(flash?.counter) {
        if (flash != null && flash.counter > 0L) {
            val recoil = when (flash.velocityLevel) {
                VelocityLevel.LIGHT -> 0.965f
                VelocityLevel.MEDIUM -> 0.935f
                VelocityLevel.HEAVY -> 0.895f
            }
            launch {
                scaleAnim.snapTo(recoil)
                scaleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessHigh
                    )
                )
            }
            launch {
                rippleAnim.snapTo(0.05f)
                rippleAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 260)
                )
                rippleAnim.snapTo(0f)
            }
        }
    }

    val flashColor = when (flash?.source) {
        HitSource.LEFT_STICK -> LeftStickCyan
        HitSource.RIGHT_STICK -> RightStickAmber
        else -> Color(spec.accentHex)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            }
            .pointerInput(spec.id, isAssignMode) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press) {
                            for (change in event.changes) {
                                if (change.pressed && !change.previousPressed) {
                                    // Compute radial distance from pad center to derive realistic tap velocity
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val dist = hypot(change.position.x - cx, change.position.y - cy)
                                    val norm = (dist / (size.width / 2f)).coerceIn(0f, 1f)
                                    val velocity = when {
                                        norm < 0.42f -> VelocityLevel.HEAVY
                                        norm < 0.74f -> VelocityLevel.MEDIUM
                                        else -> VelocityLevel.LIGHT
                                    }
                                    onHit(velocity)
                                    change.consume()
                                }
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            when (spec.style) {
                PadVisualStyle.CYMBAL_BRASS -> drawBrassCymbal(center, r, Color(spec.accentHex))
                PadVisualStyle.DRUM_ACOUSTIC -> drawAcousticDrum(center, r, Color(spec.accentHex), isKick = false)
                PadVisualStyle.KICK_ACOUSTIC -> drawAcousticDrum(center, r, Color(spec.accentHex), isKick = true)
                PadVisualStyle.CHINESE_DRUM -> drawChineseDrum(center, r, Color(spec.accentHex))
                PadVisualStyle.CHINESE_GONG -> drawChineseGong(center, r, Color(spec.accentHex))
                PadVisualStyle.CHINESE_WOOD -> drawChineseWood(center, r, Color(spec.accentHex))
                PadVisualStyle.ELECTRONIC_PAD -> drawElectronicPad(Color(spec.accentHex), rippleAnim.value)
            }

            // Highlight ring during stick-assignment mode
            if (isAssignMode) {
                if (spec.style == PadVisualStyle.ELECTRONIC_PAD) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.55f),
                        topLeft = Offset(3f, 3f),
                        size = Size(size.width - 6f, size.height - 6f),
                        cornerRadius = CornerRadius(18f, 18f),
                        style = Stroke(width = 3f)
                    )
                } else {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.55f),
                        radius = r - 2f,
                        center = center,
                        style = Stroke(width = 3f)
                    )
                }
            }

            // Dynamic hit shockwave ring
            val p = rippleAnim.value
            if (p > 0.01f) {
                val alpha = (1f - p).coerceIn(0f, 1f) * 0.85f
                if (spec.style == PadVisualStyle.ELECTRONIC_PAD) {
                    drawRoundRect(
                        color = flashColor.copy(alpha = alpha * 0.42f),
                        topLeft = Offset(4f, 4f),
                        size = Size(size.width - 8f, size.height - 8f),
                        cornerRadius = CornerRadius(16f, 16f)
                    )
                } else {
                    drawCircle(
                        color = flashColor.copy(alpha = alpha * 0.35f),
                        radius = r * (0.35f + 0.65f * p),
                        center = center
                    )
                    drawCircle(
                        color = flashColor.copy(alpha = alpha),
                        radius = r * (0.45f + 0.58f * p),
                        center = center,
                        style = Stroke(width = 5f * (1f - p * 0.5f))
                    )
                }
            }
        }

        // Pad Label
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = spec.shortName,
                color = if (spec.style == PadVisualStyle.DRUM_ACOUSTIC || spec.style == PadVisualStyle.CHINESE_DRUM) {
                    Color(0xFF1A1D24)
                } else {
                    TextPrimary
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
            if (spec.style == PadVisualStyle.ELECTRONIC_PAD) {
                Text(
                    text = "MIDI ${spec.midiNote}",
                    color = Color(spec.accentHex).copy(alpha = 0.85f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Left / Right Stick Binding Badges
        if (isBoundLeft || isBoundRight) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
            ) {
                if (isBoundLeft) {
                    StickPadBadge(text = "左手 L", color = LeftStickCyan)
                }
                if (isBoundLeft && isBoundRight) {
                    Spacer(Modifier.width(3.dp))
                }
                if (isBoundRight) {
                    StickPadBadge(text = "右手 R", color = RightStickAmber)
                }
            }
        }
    }
}

@Composable
private fun StickPadBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xE00E1117))
            .border(1.4.dp, color, CircleShape)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

// --- Custom Studio Instrument Canvas Renderers ---

private fun DrawScope.drawBrassCymbal(center: Offset, r: Float, accent: Color) {
    // Drop shadow
    drawCircle(color = Color.Black.copy(alpha = 0.45f), radius = r, center = center + Offset(0f, 5f))
    // Main metallic radial gradient
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFF3C4),
                accent,
                Color(0xFFA67C23),
                Color(0xFFDFB448),
                Color(0xFF7B5B17)
            ),
            center = center - Offset(r * 0.14f, r * 0.14f),
            radius = r * 1.1f
        ),
        radius = r * 0.96f,
        center = center
    )
    // Concentric lathe grooves
    for (k in 1..6) {
        drawCircle(
            color = Color(0xFF47330A).copy(alpha = 0.22f),
            radius = r * (0.28f + k * 0.105f),
            center = center,
            style = Stroke(width = 1.1f)
        )
    }
    // Center bell dome
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF7D6), Color(0xFFC59328)),
            center = center - Offset(r * 0.05f, r * 0.05f),
            radius = r * 0.28f
        ),
        radius = r * 0.24f,
        center = center
    )
    // Stand mounting nut
    drawCircle(color = Color(0xFF2B2F3A), radius = r * 0.07f, center = center)
    drawCircle(color = Color(0xFFD0D7E2), radius = r * 0.035f, center = center)
}

private fun DrawScope.drawAcousticDrum(center: Offset, r: Float, accent: Color, isKick: Boolean) {
    // Shadow
    drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = r, center = center + Offset(0f, 6f))
    // Outer chrome rim
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFE2E8F0), Color(0xFF64748B), Color(0xFFCBD5E1), Color(0xFF334155))
        ),
        radius = r * 0.96f,
        center = center
    )
    // Inner dark shell rim
    drawCircle(color = Color(0xFF1F242E), radius = r * 0.87f, center = center)

    // Coated drum head
    drawCircle(
        brush = Brush.radialGradient(
            colors = if (isKick) {
                listOf(Color(0xFF3E4656), Color(0xFF242A36), Color(0xFF151922))
            } else {
                listOf(Color(0xFFF8FAFC), Color(0xFFDCE3EC), Color(0xFFB5C0CF))
            },
            center = center - Offset(r * 0.1f, r * 0.1f),
            radius = r * 0.88f
        ),
        radius = r * 0.82f,
        center = center
    )
    // Inner dampening ring
    drawCircle(
        color = accent.copy(alpha = if (isKick) 0.35f else 0.28f),
        radius = r * 0.68f,
        center = center,
        style = Stroke(width = 2.5f)
    )
    // 8 Chrome tuning lugs around the rim
    for (i in 0 until 8) {
        val angle = i * (2.0 * PI / 8.0)
        val lx = center.x + (r * 0.915f) * cos(angle).toFloat()
        val ly = center.y + (r * 0.915f) * sin(angle).toFloat()
        drawCircle(color = Color(0xFFF1F5F9), radius = r * 0.045f, center = Offset(lx, ly))
        drawCircle(color = Color(0xFF475569), radius = r * 0.022f, center = Offset(lx, ly))
    }
}

private fun DrawScope.drawChineseDrum(center: Offset, r: Float, lacquerRed: Color) {
    drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = r, center = center + Offset(0f, 6f))
    // Red lacquer wooden barrel rim
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(lacquerRed, Color(0xFF7D1114)),
            center = center,
            radius = r
        ),
        radius = r * 0.96f,
        center = center
    )
    // Traditional parchment cowhide head
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF4DC), Color(0xFFEAD4A8), Color(0xFFCBB082)),
            center = center - Offset(r * 0.08f, r * 0.08f),
            radius = r * 0.85f
        ),
        radius = r * 0.78f,
        center = center
    )
    // Decorative inner crimson calligraphy circle
    drawCircle(
        color = lacquerRed.copy(alpha = 0.32f),
        radius = r * 0.60f,
        center = center,
        style = Stroke(width = 2.5f)
    )
    // 12 traditional golden brass rivets (鼓钉)
    for (i in 0 until 12) {
        val angle = i * (2.0 * PI / 12.0)
        val rx = center.x + (r * 0.87f) * cos(angle).toFloat()
        val ry = center.y + (r * 0.87f) * sin(angle).toFloat()
        drawCircle(color = Color(0xFFF5C84B), radius = r * 0.042f, center = Offset(rx, ry))
        drawCircle(color = Color(0xFF8A5D0A), radius = r * 0.042f, center = Offset(rx, ry), style = Stroke(1f))
    }
}

private fun DrawScope.drawChineseGong(center: Offset, r: Float, gold: Color) {
    drawCircle(color = Color.Black.copy(alpha = 0.5f), radius = r, center = center + Offset(0f, 5f))
    // Hammered dark bronze outer lip
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFEEAA), gold, Color(0xFF8B6215), Color(0xFF3E2C0B)),
            center = center - Offset(r * 0.1f, r * 0.1f),
            radius = r
        ),
        radius = r * 0.95f,
        center = center
    )
    // Raised central boss (锣脐)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF9DA), gold, Color(0xFF9F711A)),
            center = center - Offset(r * 0.06f, r * 0.06f),
            radius = r * 0.35f
        ),
        radius = r * 0.32f,
        center = center
    )
    drawCircle(
        color = Color(0xFF53390B).copy(alpha = 0.45f),
        radius = r * 0.66f,
        center = center,
        style = Stroke(width = 2f)
    )
}

private fun DrawScope.drawChineseWood(center: Offset, r: Float, wood: Color) {
    drawCircle(color = Color.Black.copy(alpha = 0.5f), radius = r * 0.92f, center = center + Offset(0f, 5f))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFD99B58), wood, Color(0xFF5E3212)),
            center = center - Offset(r * 0.12f, r * 0.12f),
            radius = r * 0.92f
        ),
        radius = r * 0.88f,
        center = center
    )
    // Acoustic slot engraving
    drawRoundRect(
        color = Color(0xFF2D1607),
        topLeft = Offset(center.x - r * 0.44f, center.y + r * 0.28f),
        size = Size(r * 0.88f, r * 0.14f),
        cornerRadius = CornerRadius(r * 0.07f, r * 0.07f)
    )
}

private fun DrawScope.drawElectronicPad(accent: Color, ripple: Float) {
    val inset = 6f
    val w = size.width - inset * 2
    val h = size.height - inset * 2
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.5f),
        topLeft = Offset(inset, inset + 4f),
        size = Size(w, h),
        cornerRadius = CornerRadius(18f, 18f)
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF23293A), Color(0xFF161A26))
        ),
        topLeft = Offset(inset, inset),
        size = Size(w, h),
        cornerRadius = CornerRadius(18f, 18f)
    )
    drawRoundRect(
        color = accent.copy(alpha = (0.65f + ripple * 0.35f).coerceAtMost(1f)),
        topLeft = Offset(inset, inset),
        size = Size(w, h),
        cornerRadius = CornerRadius(18f, 18f),
        style = Stroke(width = 3.2f)
    )
}
