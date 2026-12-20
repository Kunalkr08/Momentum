package com.momentum.app.feature.finance

import com.momentum.app.core.format.formatRupees
import com.momentum.app.core.format.parseRupeesToMinor
import com.momentum.app.domain.model.spentMinor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransactionType
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val financeCategoryColors = listOf(
    "Green" to "#35A66A",
    "Lavender" to "#9B7DE3",
    "Blue" to "#5A8FE5",
    "Amber" to "#D99A36",
    "Slate" to "#7B8790",
)

private val financeCategoryIcons = listOf(
    "restaurant", "groceries", "home", "directions_car", "shopping_bag",
    "health", "movie", "receipt", "school", "flight", "wallet",
)

@Composable
fun FinanceCategoriesScreen(
    onBack: () -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (String) -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val categories = state.categories.filter { it.transactionType == FinanceTransactionType.EXPENSE }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FinanceHeader(
                title = "Expense categories",
                subtitle = "Finance / categories",
                onBack = onBack,
                action = {
                    IconButton(onClick = onAddCategory) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add category")
                    }
                },
            )
        }
        item {
            Text(
                "Organize your spending into categories that make sense to you.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        }
        if (categories.isEmpty()) {
            item {
                FinanceSurfaceCard {
                    Text("No expense categories found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(categories, key = { it.id }) { category ->
                Card(
                    modifier = Modifier.clickable { onEditCategory(category.id) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FinanceCategoryIcon(category)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(category.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (category.isCustom) "Custom" else "Default category",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Edit ${category.name}")
                    }
                }
            }
        }
        item {
            Button(onClick = onAddCategory, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("New category")
            }
        }
    }
}

@Composable
fun FinanceCategoryEditorScreen(
    categoryId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    var name by remember(categoryId) { mutableStateOf("") }
    var iconName by remember(categoryId) { mutableStateOf(financeCategoryIcons.first()) }
    var colorName by remember(categoryId) { mutableStateOf(financeCategoryColors.first().first) }
    var initialized by remember(categoryId) { mutableStateOf(categoryId == null) }
    val editingCategory = state.categories.find { it.id == categoryId }

    LaunchedEffect(categoryId, state.categories) {
        if (!initialized && editingCategory != null) {
            name = editingCategory.name
            iconName = editingCategory.iconName
            colorName = financeCategoryColors.firstOrNull { it.second.equals(editingCategory.colorHex, true) }?.first
                ?: financeCategoryColors.first().first
            initialized = true
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            FinanceHeader(
                title = if (categoryId == null) "New category" else "Category settings",
                subtitle = "Finance / categories",
                onBack = onBack,
            )
        }
        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Name") },
                placeholder = { Text("e.g. Home office") },
                singleLine = true,
            )
        }
        item { Text("Icon", style = MaterialTheme.typography.titleMedium) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                financeCategoryIcons.chunked(4).forEach { rowIcons ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowIcons.forEach { icon ->
                            val colorHex = financeCategoryColors.first { it.first == colorName }.second
                            val preview = FinanceCategory(
                                id = "preview",
                                name = name.ifBlank { "Category" },
                                iconName = icon,
                                colorHex = colorHex,
                                sortOrder = 0,
                                isCustom = true,
                            )
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { iconName = icon },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (iconName == icon) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                ),
                            ) {
                                FinanceCategoryIcon(preview, modifier = Modifier.align(Alignment.CenterHorizontally).padding(10.dp), size = 40.dp)
                            }
                        }
                        repeat(4 - rowIcons.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item { Text("Color", style = MaterialTheme.typography.titleMedium) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                financeCategoryColors.forEach { (label, colorHex) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { colorName = label }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val swatchModifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(colorHex)))
                            .then(
                                if (colorName == label) {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                        Spacer(swatchModifier)
                        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        }
        item {
            Button(
                onClick = {
                    val category = FinanceCategory(
                        id = editingCategory?.id ?: java.util.UUID.randomUUID().toString(),
                        name = name,
                        iconName = iconName,
                        colorHex = financeCategoryColors.first { it.first == colorName }.second,
                        sortOrder = editingCategory?.sortOrder ?: state.categories.size,
                        transactionType = FinanceTransactionType.EXPENSE,
                        isCustom = true,
                    )
                    scope.launch {
                        if (viewModel.saveCategory(category)) onSaved()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save category")
            }
        }
    }
}

@Composable
fun FinanceBudgetsScreen(
    onBack: () -> Unit,
    onEditBudget: (String, String) -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val expenseCategories = state.categories.filter { it.transactionType == FinanceTransactionType.EXPENSE }
    val budgetTotal = state.budgets.sumOf { it.limitMinor }
    val spentTotal = state.transactions.spentMinor()

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FinanceHeader(title = "Budgets", subtitle = "Finance / budgets", onBack = onBack)
        }
        item {
            FinanceMonthSelector(
                label = state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                onPrevious = { viewModel.changeMonth(-1) },
                onNext = { viewModel.changeMonth(1) },
            )
        }
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("MONTHLY BUDGET", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("${formatRupees(budgetTotal)} total", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    LinearProgressIndicator(
                        progress = { if (budgetTotal == 0L) 0f else (spentTotal.toFloat() / budgetTotal).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${formatRupees(spentTotal)} spent", color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("${formatRupees(budgetTotal - spentTotal)} left", color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        val budgetByCategory = state.budgets.associateBy { it.categoryId }
        expenseCategories.forEach { category ->
            val budget = budgetByCategory[category.id]
            val spent = state.transactions.filter { it.categoryId == category.id }.spentMinor()
            val progress = if (budget == null || budget.limitMinor == 0L) 0f else spent.toFloat() / budget.limitMinor
            item(key = category.id) {
                Card(
                    modifier = Modifier.clickable { onEditBudget(category.id, state.month.toString()) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FinanceCategoryIcon(category, size = 38.dp)
                            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(category.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (budget == null) "No budget set" else "${formatRupees(spent)} of ${formatRupees(budget.limitMinor)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (budget != null) {
                                Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                            }
                            Icon(Icons.Outlined.ChevronRight, contentDescription = "Edit ${category.name} budget")
                        }
                        if (budget != null) {
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = if (progress >= 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                            if (progress >= budget.warningPercent / 100f) {
                                Text(
                                    if (progress >= 1f) "Budget exceeded" else "Near limit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (progress >= 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
fun FinanceBudgetEditorScreen(
    categoryId: String,
    monthKey: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val category = state.categories.find { it.id == categoryId }
    val existing = state.budgets.find { it.categoryId == categoryId }
    var amountText by remember(categoryId, state.month) { mutableStateOf("") }
    var warning by remember(categoryId, state.month) { mutableFloatStateOf(80f) }
    var initialized by remember(categoryId, state.month) { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    LaunchedEffect(monthKey) {
        monthKey?.let(viewModel::setMonth)
    }

    LaunchedEffect(existing, categoryId, state.month) {
        if (!initialized && existing != null) {
            amountText = java.math.BigDecimal.valueOf(existing.limitMinor, 2).toPlainString()
            warning = existing.warningPercent.toFloat()
            initialized = true
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            FinanceHeader(
                title = "Edit budget",
                subtitle = "Finance / budgets",
                onBack = onBack,
            )
        }
        item {
            FinanceMonthSelector(
                label = state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                onPrevious = { viewModel.changeMonth(-1) },
                onNext = { viewModel.changeMonth(1) },
            )
        }
        item {
            FinanceSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FinanceCategoryIcon(category, size = 40.dp)
                        Text(category?.name ?: "Category unavailable", modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { char -> char.isDigit() || char == '.' }.take(12) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Monthly limit (INR)") },
                prefix = { Text("₹") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )
        }
        item {
            FinanceSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Budget warning", style = MaterialTheme.typography.titleSmall)
                    Text("Remind me when I’ve used ${warning.toInt()}% of the budget.")
                    Slider(
                        value = warning,
                        onValueChange = { warning = it },
                        valueRange = 50f..100f,
                        steps = 9,
                    )
                }
            }
        }
        if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        }
        item {
            Button(
                onClick = {
                    val minor = parseRupeesToMinor(amountText)
                    if (minor == null) {
                        viewModel.reportError("Enter a budget amount greater than ₹0.")
                    } else if (category == null) {
                        viewModel.reportError("This expense category is no longer available.")
                    } else {
                        val budget = FinanceBudget(
                            id = existing?.id ?: "budget-${category.id}-${state.month}",
                            categoryId = category.id,
                            monthKey = state.month.toString(),
                            limitMinor = minor,
                            warningPercent = warning.toInt(),
                        )
                        scope.launch {
                            if (viewModel.saveBudget(budget)) onSaved()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save budget") }
        }
        if (existing != null) {
            item {
                TextButton(onClick = { showDeleteConfirmation = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Remove budget")
                }
            }
        }
    }

    if (showDeleteConfirmation && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Remove this budget?") },
            text = { Text("Transactions will remain in your history.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (viewModel.deleteBudget(existing.id)) onBack()
                        showDeleteConfirmation = false
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirmation = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun FinanceAnalyticsScreen(
    onBack: () -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val counted = state.transactions.filterNot { it.hiddenFromTotals }
    val expenses = counted.filter { it.type == FinanceTransactionType.EXPENSE }
    val income = counted.filter { it.type == FinanceTransactionType.INCOME }
    val expenseTotal = expenses.sumOf { it.amountMinor }
    val incomeTotal = income.sumOf { it.amountMinor }
    val spendingByCategory = expenses.groupBy { it.categoryId }
        .mapValues { (_, rows) -> rows.sumOf { it.amountMinor } }
        .entries
        .sortedByDescending { it.value }
    val maxCategorySpend = spendingByCategory.maxOfOrNull { it.value } ?: 0L

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { FinanceHeader(title = "Financial analytics", subtitle = "Finance / reports", onBack = onBack) }
        item {
            FinanceMonthSelector(
                label = state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                onPrevious = { viewModel.changeMonth(-1) },
                onNext = { viewModel.changeMonth(1) },
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FinanceMetricCard("Income", formatRupees(incomeTotal), Modifier.weight(1f))
                FinanceMetricCard("Expenses", formatRupees(expenseTotal), Modifier.weight(1f))
            }
        }
        item {
            FinanceSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Income vs expenses", style = MaterialTheme.typography.titleMedium)
                    FinanceAnalyticsChart(
                        income = incomeTotal,
                        expenses = expenseTotal,
                        modifier = Modifier.fillMaxWidth().height(170.dp),
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("Income", color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        Text("Expenses", color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Text("Spending by category", style = MaterialTheme.typography.titleLarge)
        }
        if (spendingByCategory.isEmpty()) {
            item {
                FinanceSurfaceCard { Text("Category insights will appear after you record expenses.") }
            }
        } else {
            items(spendingByCategory, key = { it.key ?: "uncategorized" }) { (categoryId, amount) ->
                val category = state.categories.find { it.id == categoryId }
                FinanceSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FinanceCategoryIcon(category, size = 36.dp)
                            Text(category?.name ?: "Uncategorized", modifier = Modifier.weight(1f).padding(start = 10.dp))
                            Text(formatRupees(amount), style = MaterialTheme.typography.titleSmall)
                        }
                        LinearProgressIndicator(
                            progress = { if (maxCategorySpend == 0L) 0f else amount.toFloat() / maxCategorySpend },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FinanceMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun FinanceAnalyticsChart(
    income: Long,
    expenses: Long,
    modifier: Modifier = Modifier,
) {
    val incomeColor = MaterialTheme.colorScheme.primary
    val expenseColor = MaterialTheme.colorScheme.tertiary
    val baselineColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier = modifier) {
        val max = maxOf(income, expenses, 1L).toFloat()
        val barWidth = size.width / 5f
        val baseline = size.height - 8.dp.toPx()
        val maxHeight = size.height - 24.dp.toPx()
        val bars = listOf(income.toFloat() / max to incomeColor, expenses.toFloat() / max to expenseColor)
        bars.forEachIndexed { index, (fraction, color) ->
            // Each bar is centered in its half of the chart, matching the labels below.
            val left = size.width * (0.25f + 0.5f * index) - barWidth / 2f
            val top = baseline - maxHeight * fraction
            drawRoundRect(
                color = color.copy(alpha = 0.78f),
                topLeft = androidx.compose.ui.geometry.Offset(left, top),
                size = androidx.compose.ui.geometry.Size(barWidth, baseline - top),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
            )
        }
        val baselinePath = Path().apply {
            moveTo(0f, baseline)
            lineTo(size.width, baseline)
        }
        drawPath(baselinePath, baselineColor, style = Stroke(width = 1.dp.toPx()))
    }
}

