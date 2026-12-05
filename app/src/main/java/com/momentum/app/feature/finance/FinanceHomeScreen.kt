package com.momentum.app.feature.finance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.domain.model.FinanceTransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun FinanceHomeScreen(
    onBack: () -> Unit,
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
    val income = state.transactions.filter { it.type == FinanceTransactionType.INCOME }
    val spentMinor = expenses.sumOf { it.amountMinor }
    val incomeMinor = income.sumOf { it.amountMinor }
    val budgetMinor = state.budgets.sumOf { it.limitMinor }
    val today = LocalDate.now()
    val spentToday = expenses
        .filter {
            Instant.ofEpochMilli(it.dateTimeEpochMillis).atZone(ZoneId.systemDefault()).toLocalDate() == today
        }
        .sumOf { it.amountMinor }
    val percentageChange = if (state.previousMonthExpensesMinor > 0) {
        ((spentMinor - state.previousMonthExpensesMinor) * 100 / state.previousMonthExpensesMinor).toInt()
    } else {
        null
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            FinanceHeader(
                title = "Finance",
                subtitle = "06 / Personal finance",
                onBack = onBack,
                action = {
                    IconButton(onClick = onAddTransaction) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add transaction")
                    }
                },
            )
        }
        item {
            FinanceMonthSelector(
                label = state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                onPrevious = { viewModel.changeMonth(-1) },
                onNext = { viewModel.changeMonth(1) },
            )
        }
        if (state.isLoading) {
            item { CircularProgressIndicator() }
        } else if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "SPENT THIS MONTH",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            percentageChange?.let { delta ->
                                val direction = if (delta <= 0) "↓" else "↑"
                                Text(
                                    "$direction ${kotlin.math.abs(delta)}% vs last month",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Text(
                            formatRupees(spentMinor),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            FinanceStat("Income", formatRupees(incomeMinor))
                            FinanceStat("Budget left", formatRupees(budgetMinor - spentMinor))
                            FinanceStat("Spent today", formatRupees(spentToday))
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FinanceShortcut("Budgets", Icons.Outlined.Wallet, onOpenBudgets, Modifier.weight(1f))
                    FinanceShortcut("Categories", Icons.Outlined.PieChart, onOpenCategories, Modifier.weight(1f))
                    FinanceShortcut("Analytics", Icons.Outlined.Analytics, onOpenAnalytics, Modifier.weight(1f))
                }
            }
            item {
                FinanceSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Expense trend", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text("Cumulative", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        ExpenseTrendChart(
                            transactions = expenses,
                            month = state.month,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp),
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("1 ${state.month.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(state.month.atEndOfMonth().dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenTransactions(state.month.toString()) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recent transactions", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Text("See all", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "View all transactions", tint = MaterialTheme.colorScheme.primary)
                }
            }
            if (state.transactions.isEmpty()) {
                item {
                    FinanceSurfaceCard {
                        Text(
                            "No transactions this month yet. Add one to start tracking your money.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(state.transactions.take(5), key = { it.id }) { transaction ->
                    FinanceTransactionRow(
                        transaction = transaction,
                        category = state.categories.find { it.id == transaction.categoryId },
                        onClick = { onOpenTransaction(transaction.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FinanceShortcut(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultFinancePadding(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(6.dp))
            Text(title, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ExpenseTrendChart(
    transactions: List<com.momentum.app.domain.model.FinanceTransaction>,
    month: YearMonth,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val spentByDay = transactions.groupBy {
        Instant.ofEpochMilli(it.dateTimeEpochMillis).atZone(ZoneId.systemDefault()).dayOfMonth
    }.mapValues { (_, rows) -> rows.sumOf { it.amountMinor }.toFloat() }
    val dailyValues = (1..month.lengthOfMonth()).map { day -> spentByDay[day] ?: 0f }
    val cumulative = dailyValues.runningFold(0f) { total, value -> total + value }.drop(1)
    val max = (cumulative.maxOrNull() ?: 0f).coerceAtLeast(1f)

    Canvas(modifier = modifier) {
        val left = 4.dp.toPx()
        val right = size.width - 4.dp.toPx()
        val top = 6.dp.toPx()
        val bottom = size.height - 6.dp.toPx()
        val grid = androidx.compose.ui.graphics.Color.Gray.copy(alpha = 0.16f)
        repeat(3) { index ->
            val y = top + (bottom - top) * index / 2f
            drawLine(grid, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
        }
        if (cumulative.size < 2) return@Canvas
        val path = Path()
        cumulative.forEachIndexed { index, value ->
            val x = left + (right - left) * index / (cumulative.lastIndex).coerceAtLeast(1)
            val y = bottom - (bottom - top) * value / max
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(right, bottom)
            lineTo(left, bottom)
            close()
        }
        drawPath(fill, fillColor)
        drawPath(path, lineColor, style = Stroke(width = 2.dp.toPx()))
        val lastX = right
        val lastY = bottom - (bottom - top) * cumulative.last() / max
        drawCircle(lineColor, radius = 4.dp.toPx(), center = Offset(lastX, lastY))
    }
}

private fun Modifier.defaultFinancePadding(): Modifier = padding(horizontal = 10.dp, vertical = 11.dp)
