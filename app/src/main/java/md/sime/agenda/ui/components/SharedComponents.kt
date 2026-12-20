package md.sime.agenda.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import md.sime.agenda.model.GradeCalculator
import md.sime.agenda.ui.theme.SimePalette
import md.sime.agenda.ui.theme.SimeTheme

@Composable
fun Modifier.liquidGlassControl(
    shape: Shape = RoundedCornerShape(999.dp),
    backgroundColor: Color = SimeTheme.colors.glassBg,
    borderColor: Color = SimeTheme.colors.glassBorder
): Modifier {
    val colors = SimeTheme.colors
    val shadowAlpha = if (colors.isDark) 0.50f else 0.14f
    val specularBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (colors.isDark) 0.16f else 0.52f),
        0.22f to Color.White.copy(alpha = if (colors.isDark) 0.03f else 0.10f),
        1.0f to Color.Transparent
    )
    return this
        .shadow(
            elevation = if (colors.isDark) 12.dp else 8.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = shadowAlpha),
            spotColor = Color.Black.copy(alpha = shadowAlpha)
        )
        .clip(shape)
        .background(backgroundColor, shape)
        .background(specularBrush, shape)
        .border(BorderStroke(0.5.dp, borderColor), shape)
}

@Composable
fun SimeCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    backgroundColor: Color = SimeTheme.colors.surface,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    cornerRadius: Dp = 20.dp,
    isHighlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = SimeTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val effectiveBorderColor = when {
        borderColor != null -> borderColor
        isHighlighted -> colors.cardBorderAccent
        else -> null
    }
    val baseModifier = modifier
        .fillMaxWidth()
        .then(
            if (!colors.isDark) {
                Modifier.shadow(
                    elevation = 2.dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.06f),
                    spotColor = Color.Black.copy(alpha = 0.06f)
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(backgroundColor, shape)
        .let {
            if (effectiveBorderColor != null) {
                it.border(BorderStroke(1.5.dp, effectiveBorderColor), shape)
            } else {
                it
            }
        }
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Column(
        modifier = baseModifier.padding(contentPadding),
        content = content
    )
}

@Composable
fun SectionHeader(
    title: String,
    trailing: String? = null,
    onTrailingClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = SimeTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 19.sp,
            letterSpacing = (-0.35).sp,
            fontWeight = FontWeight.Bold
        )
        if (!trailing.isNullOrBlank()) {
            val cleanTrailing = trailing.removeSuffix("›").trimEnd()
            val actionColor = if (onTrailingClick != null) colors.textSecondary else colors.textMuted
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (onTrailingClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTrailingClick)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                } else {
                    Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                }
            ) {
                Text(
                    text = cleanTrailing,
                    color = actionColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                if (onTrailingClick != null) {
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = actionColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    iconSize: Dp = 19.dp,
    cornerRadius: Dp = 10.dp
) {
    val colors = SimeTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val brandGradient = if (colors.isDark) {
        Brush.linearGradient(listOf(Color(0xFF2D2D32), Color(0xFF17171A)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF27272B), Color(0xFF111113)))
    }
    val borderColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.Black.copy(alpha = 0.12f)
    }
    val shadowAlpha = if (colors.isDark) 0.50f else 0.16f

    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (colors.isDark) 8.dp else 6.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = shadowAlpha),
                spotColor = Color.Black.copy(alpha = shadowAlpha)
            )
            .clip(shape)
            .background(brandGradient, shape)
            .border(BorderStroke(0.5.dp, borderColor), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
            contentDescription = null,
            tint = if (colors.isDark) Color(0xFFF5F5F7) else Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 38.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = SimeTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .liquidGlassControl(shape = CircleShape)
            .alpha(if (enabled) 1f else 0.5f)
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.textPrimary) {
            content()
        }
    }
}

@Composable
fun GlassPillButton(
    text: String,
    active: Boolean = false,
    isSimOn: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val colors = SimeTheme.colors
    val bgColor = when {
        isSimOn -> colors.badgeQualBg
        active -> colors.accentSoft
        else -> colors.glassBg
    }
    val borderColor = when {
        isSimOn -> colors.orange.copy(alpha = 0.35f)
        active -> colors.hairlineStrong
        else -> colors.glassBorder
    }
    val contentColor = if (isSimOn) colors.badgeQualText else colors.textPrimary

    Row(
        modifier = modifier
            .liquidGlassControl(
                shape = CircleShape,
                backgroundColor = bgColor,
                borderColor = borderColor
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                leadingIcon()
            }
        }
        Text(
            text = text,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GlassAvatarPill(
    initials: String,
    label: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SimeTheme.colors
    val hasLabel = !label.isNullOrBlank()
    Row(
        modifier = modifier
            .height(38.dp)
            .liquidGlassControl(shape = CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = 4.dp,
                end = if (hasLabel) 12.dp else 4.dp,
                top = 4.dp,
                bottom = 4.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(colors.avatarBg, CircleShape)
                .border(0.5.dp, colors.hairlineStrong, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials.ifBlank { "A" },
                color = colors.avatarFg,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                maxLines = 1
            )
        }
        if (hasLabel) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = label.orEmpty(),
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PillToggle(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SimeTheme.colors
    val bgColor = if (selected) colors.accent else colors.surfaceSecondary
    val fgColor = if (selected) colors.accentFg else colors.textSecondary

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SegmentedGlassToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SimeTheme.colors
    val outerShape = RoundedCornerShape(12.dp)
    val innerShape = RoundedCornerShape(9.dp)
    val activeShadowAlpha = if (colors.isDark) 0.42f else 0.09f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(colors.surfaceSecondary, outerShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (selected) {
                            Modifier
                                .shadow(
                                    elevation = 2.dp,
                                    shape = innerShape,
                                    clip = false,
                                    ambientColor = Color.Black.copy(alpha = activeShadowAlpha),
                                    spotColor = Color.Black.copy(alpha = activeShadowAlpha)
                                )
                                .clip(innerShape)
                                .background(colors.segActiveBg, innerShape)
                        } else {
                            Modifier.clip(innerShape)
                        }
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp, horizontal = if (options.size >= 4) 6.dp else 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) colors.textPrimary else colors.textSecondary,
                    fontSize = if (options.size >= 4) 12.sp else 13.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun EvaluationBadge(
    text: String,
    isAbsent: Boolean = false,
    numericGrade: Int? = null,
    isQualifier: Boolean = false,
    isDescriptor: Boolean = false,
    small: Boolean = false,
    modifier: Modifier = Modifier,
    fontSize: TextUnit? = null,
    paddingValues: PaddingValues? = null
) {
    val colors = SimeTheme.colors
    val trimmed = text.trim()
    val parsedNum = numericGrade?.toDouble() ?: trimmed.replace(',', '.').toDoubleOrNull()
    val resolvedQualifier = isQualifier || (!isDescriptor && parsedNum == null && GradeCalculator.canonicalQualifier(trimmed) != null)
    val (bg, fg) = when {
        isAbsent -> colors.badgeAbsBg to colors.badgeAbsText
        isDescriptor -> colors.badgeDescBg to colors.badgeDescText
        resolvedQualifier -> colors.badgeQualBg to colors.badgeQualText
        parsedNum != null && parsedNum >= 9.0 -> colors.badgeHighBg to colors.badgeHighText
        parsedNum != null && parsedNum >= 7.0 -> colors.badgeMidBg to colors.badgeMidText
        parsedNum != null -> colors.badgeLowBg to colors.badgeLowText
        else -> colors.badgeDescBg to colors.badgeDescText
    }
    val shape = RoundedCornerShape(if (small) 8.dp else 10.dp)
    val resolvedFontSize = fontSize ?: when {
        small -> 11.5.sp
        isDescriptor -> 12.sp
        else -> 13.5.sp
    }
    val resolvedPadding = paddingValues ?: if (small) {
        PaddingValues(horizontal = 8.dp, vertical = 3.5.dp)
    } else {
        PaddingValues(horizontal = 11.dp, vertical = 5.dp)
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = bg
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = resolvedFontSize,
            fontWeight = if (isDescriptor && !small) FontWeight.SemiBold else FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(resolvedPadding)
        )
    }
}

@Composable
fun AttendanceRing(
    percent: Int,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val colors = SimeTheme.colors
    val clamped = percent.coerceIn(0, 100)
    val strokeDp = if (size >= 54.dp) 6.dp else 4.5.dp
    val trackColor = colors.surfaceElevated
    val progressColor = when {
        clamped >= 85 -> colors.green
        clamped >= 70 -> colors.textPrimary
        clamped >= 55 -> colors.orange
        else -> colors.red
    }

    Canvas(modifier = modifier.size(size)) {
        val strokePx = strokeDp.toPx()
        val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
        val topLeft = Offset(strokePx / 2f, strokePx / 2f)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        if (clamped > 0) {
            drawArc(
                color = progressColor,
                startAngle = -90f,
                sweepAngle = 360f * (clamped / 100f),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun CircularHomeworkCheck(
    checked: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = SimeTheme.colors
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .then(
                if (checked) {
                    Modifier.background(colors.accent, CircleShape)
                } else {
                    Modifier.border(1.75.dp, colors.textMuted, CircleShape)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.accentFg,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

fun getSubjectAccentIndex(subject: String): Int {
    val norm = GradeCalculator.normalizeSubject(subject)
    if (norm.isBlank()) return 0
    val hash = norm.fold(0u) { acc, ch -> acc * 31u + ch.code.toUInt() }
    return (hash % 5u).toInt()
}

fun getSubjectAccentColor(
    subject: String,
    palette: SimePalette
): Color {
    val accents = palette.subjectAccents
    if (accents.isEmpty()) return palette.accent
    return accents[getSubjectAccentIndex(subject).coerceIn(0, accents.lastIndex)]
}

@Composable
fun getSubjectAccentColor(subject: String): Color =
    getSubjectAccentColor(subject, SimeTheme.colors)

@Composable
fun SubjectAccentBar(
    subject: String,
    width: Dp = 3.dp,
    modifier: Modifier = Modifier
) {
    val color = getSubjectAccentColor(subject)
    Box(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .background(color, RoundedCornerShape(99.dp))
    )
}

@Composable
fun HairlineDivider(
    modifier: Modifier = Modifier,
    insetStart: Dp = 0.dp,
    insetEnd: Dp = 0.dp
) {
    HorizontalDivider(
        modifier = modifier.padding(start = insetStart, end = insetEnd),
        thickness = 0.5.dp,
        color = SimeTheme.colors.hairline
    )
}

@Composable
fun VerticalHairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(0.5.dp)
            .fillMaxHeight()
            .background(SimeTheme.colors.hairline)
    )
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(5.dp)
            .background(color, RoundedCornerShape(3.dp))
    )
}
