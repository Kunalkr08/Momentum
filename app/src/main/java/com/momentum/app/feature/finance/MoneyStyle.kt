package com.momentum.app.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.momentum.app.core.designsystem.theme.isMomentumDark

/** The Money screens' look: warm grey page, borderless white cards, a deep green hero, mint accents. */
@Immutable
data class MoneyColors(
    val page: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val hero: Color,
    val heroTile: Color,
    val heroTrack: Color,
    val mint: Color,
    val green: Color,
    val field: Color,
    val cta: Color,
    val onCta: Color,
    val heatLow: Color,
    val heatMedium: Color,
    val heatHigh: Color,
)

private val LightMoney = MoneyColors(
    page = Color(0xFFF3F4F1),
    card = Color(0xFFFFFFFF),
    ink = Color(0xFF101312),
    muted = Color(0xFF5B625E),
    hero = Color(0xFF0E2E21),
    heroTile = Color(0xFF17402F),
    heroTrack = Color(0xFF2A5C47),
    mint = Color(0xFF7EE2A8),
    green = Color(0xFF1B6B49),
    field = Color(0xFFF1F2EF),
    cta = Color(0xFF101312),
    onCta = Color(0xFFFFFFFF),
    heatLow = Color(0xFFFFF5EE),
    heatMedium = Color(0xFFFFE9DA),
    heatHigh = Color(0xFFFFD9BF),
)

private val DarkMoney = LightMoney.copy(
    page = Color(0xFF1F2128),
    card = Color(0xFF2A2D36),
    ink = Color(0xFFEEF0F4),
    muted = Color(0xFFA9AFBB),
    green = Color(0xFF4CC38A),
    field = Color(0xFF353944),
    cta = Color(0xFFEEF0F4),
    onCta = Color(0xFF101312),
    heatLow = Color(0x1AF2A65A),
    heatMedium = Color(0x33F2A65A),
    heatHigh = Color(0x52F2A65A),
)

val moneyColors: MoneyColors
    @Composable get() = if (isMomentumDark) DarkMoney else LightMoney

object MoneyShapes {
    val card = RoundedCornerShape(28.dp)
    val tile = RoundedCornerShape(22.dp)
    val cell = RoundedCornerShape(16.dp)
    val pill = RoundedCornerShape(50)
}

/** ExtraBold, tightly spaced titles. */
val moneyTitle: TextStyle
    @Composable get() = MaterialTheme.typography.headlineLarge.copy(
        fontSize = 31.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.9).sp,
    )

fun bigAmount(size: Int) = TextStyle(
    fontSize = size.sp,
    lineHeight = (size + 6).sp,
    fontWeight = FontWeight.ExtraBold,
    letterSpacing = (-1.2).sp,
)

@Composable
fun MoneyCard(
    modifier: Modifier = Modifier,
    color: Color = moneyColors.card,
    padding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier = modifier, shape = MoneyShapes.card, color = color) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun RoundButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(44.dp),
        shape = CircleShape,
        color = moneyColors.card,
        contentColor = moneyColors.ink,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(20.dp))
        }
    }
}

/** The black 56dp call-to-action pill with a mint icon. */
@Composable
fun BlackPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = moneyColors
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(56.dp),
        shape = MoneyShapes.pill,
        color = if (enabled) colors.cta else colors.cta.copy(alpha = 0.35f),
        contentColor = colors.onCta,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            icon?.let { Icon(it, contentDescription = null, tint = if (isMomentumDark) colors.green else colors.mint, modifier = Modifier.size(20.dp)) }
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            trailingIcon?.let { Icon(it, contentDescription = null, tint = if (isMomentumDark) colors.green else colors.mint, modifier = Modifier.size(20.dp)) }
        }
    }
}

private val tilePalette = listOf(
    Color(0xFFFFE3D3) to Color(0xFF9A4A1E),
    Color(0xFFDDEBFF) to Color(0xFF24508F),
    Color(0xFFE8E1FF) to Color(0xFF55409A),
    Color(0xFFFFF0C7) to Color(0xFF7A5A00),
    Color(0xFFFFDDE6) to Color(0xFF9A2F4E),
    Color(0xFFDDF3F0) to Color(0xFF1F6C63),
)

/** A colored rounded tile with the payment's initial; income is always mint. */
@Composable
fun CategoryTile(title: String, isIncome: Boolean, size: Dp = 44.dp, corner: Dp = 15.dp) {
    val (background, foreground) = if (isIncome) {
        Color(0xFFD9F5E5) to Color(0xFF155A3B)
    } else {
        tilePalette[Math.floorMod(title.lowercase().hashCode(), tilePalette.size)]
    }
    TileBox(size, corner, background) {
        Text(
            title.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "₹",
            color = foreground,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size.value * 0.4f).sp,
        )
    }
}

@Composable
fun TileBox(size: Dp, corner: Dp, color: Color, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier.size(size).clip(RoundedCornerShape(corner)).background(color),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * One line of large text that shrinks (down to [minSize]) instead of wrapping or pushing its
 * neighbours, e.g. "September 2026" at a big system font on a 360dp phone.
 */
@Composable
fun FitText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    minSize: Int = 14,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = if (color == Color.Unspecified) style.color else color),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = minSize.sp, maxFontSize = style.fontSize, stepSize = 1.sp),
    )
}

@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, minSize: Int = 14) =
    FitText(AnnotatedString(text), style, modifier, color, minSize)
