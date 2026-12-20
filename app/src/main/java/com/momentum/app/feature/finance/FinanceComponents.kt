package com.momentum.app.feature.finance

import com.momentum.app.core.designsystem.components.habitAccentColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalGroceryStore
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.momentum.app.domain.model.FinanceCategory

@Composable
fun FinanceHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    action: (@Composable () -> Unit)? = null,
) {
    com.momentum.app.core.designsystem.components.MomentumBackHeader(
        eyebrow = subtitle,
        title = title,
        onBack = onBack,
        action = action,
    )
}

@Composable
fun FinanceMonthSelector(
    label: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevious, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month")
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
        IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month")
        }
    }
}

@Composable
fun FinanceCategoryIcon(
    category: FinanceCategory?,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 44.dp,
) {
    // Category colors are pastels; darken them in light mode so icons stay readable.
    val accent = category?.colorHex?.let { hex -> habitAccentColor(hex) } ?: MaterialTheme.colorScheme.primary
    val icon = financeIcon(category?.iconName.orEmpty())
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(accent.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(size * 0.5f),
            tint = accent,
        )
    }
}

@Composable
fun FinanceSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    com.momentum.app.core.designsystem.components.MomentumSurface(modifier = modifier) {
        Box(modifier = Modifier.padding(16.dp)) { content() }
    }
}

fun financeIcon(iconName: String): ImageVector = when (iconName.lowercase()) {
    "restaurant" -> Icons.Outlined.Restaurant
    "groceries" -> Icons.Outlined.LocalGroceryStore
    "home" -> Icons.Outlined.Home
    "directions_car" -> Icons.Outlined.DirectionsCar
    "shopping_bag" -> Icons.Outlined.ShoppingBag
    "health" -> Icons.Outlined.MedicalServices
    "movie" -> Icons.Outlined.Movie
    "receipt" -> Icons.AutoMirrored.Outlined.ReceiptLong
    "school" -> Icons.Outlined.School
    "flight" -> Icons.Outlined.Flight
    "payments" -> Icons.Outlined.Payments
    "wallet" -> Icons.Outlined.AccountBalanceWallet
    else -> Icons.Outlined.Category
}
