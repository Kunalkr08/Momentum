package com.momentum.app.feature.finance

import com.momentum.app.core.designsystem.components.habitAccentColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumListCard
import com.momentum.app.core.designsystem.components.MomentumProgressBar
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumScreenTitle
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.ScreenContentPadding
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.domain.model.FinanceTransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun FinanceHomeScreen(
    onAddTransaction: () -> Unit,
    onOpenTransactions: (String) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val expenses = state.transactions.filter { it.type == FinanceTransactionType.EXPENSE }
    val incomeMinor = state.transactions.filter { it.type == FinanceTransactionType.INCOME }.sumOf { it.amountMinor }
    val spentMinor = expenses.sumOf { it.amountMinor }
    val budgetMinor = state.budgets.sumOf { it.limitMinor }
    val today = LocalDate.now()
    val spentToday = expenses
        .filter { Instant.ofEpochMilli(it.dateTimeEpochMillis).atZone(ZoneId.systemDefault()).toLocalDate() == today }
        .sumOf { it.amountMinor }
    val percentageChange = if (state.previousMonthExpensesMinor > 0) {
        ((spentMinor - state.previousMonthExpensesMinor) * 100 / state.previousMonthExpensesMinor).toInt()
    } else {
        null
    }
    val categoryTotals = state.categories.mapNotNull { category ->
        val amount = expenses.filter { it.categoryId == category.id }.sumOf { it.amountMinor }
        category.takeIf { amount > 0 }?.let { it to amount }
    }.sortedByDescending { it.second }

    LazyColumn(
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            MomentumScreenTitle(
                title = "Finance",
                trailing = {
                    Button(
                        onClick = onAddTransaction,
                        modifier = Modifier.height(44.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 16.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("Add", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
                    }
                },
            )
        }
        if (state.isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        } else {
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 20.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { viewModel.changeMonth(-1) }) {
                                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month")
                            }
                            Text(
                                state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                            IconButton(onClick = { viewModel.changeMonth(1) }) {
                                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month")
                            }
                        }
                        Column(modifier = Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Spent this month", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatRupees(spentMinor), style = MaterialTheme.typography.displaySmall)
                                percentageChange?.let { delta ->
                                    Text(
                                        "${if (delta <= 0) "↓" else "↑"} ${kotlin.math.abs(delta)}% vs last month",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (budgetMinor > 0) {
                                val used = spentMinor.toFloat() / budgetMinor
                                MomentumProgressBar(
                                    progress = used,
                                    height = 10.dp,
                                    color = if (used > 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "${(used * 100).toInt()}% of ${formatRupees(budgetMinor)} budget",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        if (budgetMinor >= spentMinor) "${formatRupees(budgetMinor - spentMinor)} left" else "${formatRupees(spentMinor - budgetMinor)} over",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (budgetMinor >= spentMinor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    )
                                }
                            } else {
                                Text(
                                    "Set a budget to see how much you have left.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                                MiniStat("Income", "+${formatRupees(incomeMinor)}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                MiniStat("Spent today", formatRupees(spentToday), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FinanceShortcut("Budgets", Icons.Outlined.PieChart, onOpenBudgets, Modifier.weight(1f))
                    FinanceShortcut("Categories", Icons.Outlined.Category, onOpenCategories, Modifier.weight(1f))
                    FinanceShortcut("Trends", Icons.Outlined.Analytics, onOpenAnalytics, Modifier.weight(1f))
                }
            }
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Where it went", style = MaterialTheme.typography.titleLarge)
                        if (categoryTotals.isEmpty()) {
                            Text("Category spending will appear here.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            val top = categoryTotals.first().second.toFloat().coerceAtLeast(1f)
                            categoryTotals.take(5).forEach { (category, amount) ->
                                val accent = habitAccentColor(category.colorHex)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    FinanceCategoryIcon(category, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row {
                                            Text(category.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(formatRupees(amount), style = MaterialTheme.typography.titleMedium)
                                        }
                                        MomentumProgressBar(progress = amount / top, color = accent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                SectionHeader(
                    title = "Recent",
                    trailing = if (state.transactions.isEmpty()) null else "See all",
                    onTrailingClick = { onOpenTransactions(state.month.toString()) },
                )
            }
            if (state.transactions.isEmpty()) {
                item {
                    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No transactions this month yet. Tap Add to record your first one.",
                            modifier = Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                item {
                    val recent = state.transactions.take(5)
                    MomentumListCard {
                        recent.forEachIndexed { index, transaction ->
                            FinanceTransactionRow(
                                transaction = transaction,
                                category = state.categories.find { it.id == transaction.categoryId },
                                onClick = { onOpenTransaction(transaction.id) },
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                            if (index < recent.lastIndex) MomentumRowDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FinanceShortcut(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp), maxLines = 1)
        }
    }
}
