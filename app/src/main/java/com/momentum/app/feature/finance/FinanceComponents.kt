package com.momentum.app.feature.finance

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
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionType
import java.math.BigInteger
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun FinanceHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(32.dp).clickable(onClick = onBack),
            shape = RoundedCornerShape(9.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", modifier = Modifier.size(17.dp))
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                subtitle.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.25.sp,
            )
            Text(title, style = MaterialTheme.typography.headlineLarge)
        }
        action?.invoke()
    }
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
    val accent = category?.colorHex?.let { hex ->
        Color(android.graphics.Color.parseColor(hex))
    } ?: MaterialTheme.colorScheme.primary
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
fun FinanceTransactionRow(
    transaction: FinanceTransaction,
    category: FinanceCategory?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FinanceCategoryIcon(category, size = 40.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(transaction.merchant, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                category?.name ?: "Uncategorized",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "${if (transaction.type == FinanceTransactionType.EXPENSE) "−" else "+"}${formatRupees(transaction.amountMinor)}",
            style = MaterialTheme.typography.titleSmall,
            color = if (transaction.type == FinanceTransactionType.EXPENSE) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.primary
            },
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun FinanceStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun FinanceSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(modifier = Modifier.padding(16.dp)) { content() }
    }
}

fun formatRupees(amountMinor: Long): String {
    val absoluteMinor = BigInteger.valueOf(amountMinor).abs()
    val parts = absoluteMinor.divideAndRemainder(BigInteger.valueOf(100))
    val number = formatIndianDigits(parts[0].toString())
    val sign = if (amountMinor < 0) "−" else ""
    val paise = parts[1].toInt()
    return if (paise == 0) "${sign}₹$number" else "${sign}₹$number.${paise.toString().padStart(2, '0')}"
}

private fun formatIndianDigits(digits: String): String {
    if (digits.length <= 3) return digits
    val groups = mutableListOf(digits.takeLast(3))
    var remaining = digits.dropLast(3)
    while (remaining.length > 2) {
        groups.add(0, remaining.takeLast(2))
        remaining = remaining.dropLast(2)
    }
    groups.add(0, remaining)
    return groups.joinToString(",")
}

fun parseRupeesToMinor(value: String): Long? =
    try {
        BigDecimal(value.trim())
            .setScale(2, RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact()
            .takeIf { it > 0 }
    } catch (exception: NumberFormatException) {
        null
    } catch (exception: ArithmeticException) {
        null
    }

fun formatFinanceDateTime(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a", Locale.getDefault())
    return Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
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
