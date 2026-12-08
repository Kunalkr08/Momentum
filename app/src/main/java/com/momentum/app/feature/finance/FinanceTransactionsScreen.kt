package com.momentum.app.feature.finance

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionType
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch

@Composable
fun FinanceTransactionsScreen(
    monthKey: String?,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var showCategories by remember { mutableStateOf(false) }
    LaunchedEffect(monthKey) {
        monthKey?.let(viewModel::setMonth)
    }
    val grouped = state.transactions.groupBy {
        Instant.ofEpochMilli(it.dateTimeEpochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            FinanceHeader(
                title = "Transactions",
                subtitle = "Finance / transactions",
                onBack = onBack,
                action = {
                    IconButton(onClick = onAdd) {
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
        item {
            SearchInput(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.transactionTypeFilter == null,
                    onClick = { viewModel.setTransactionType(null) },
                    label = { Text("All types") },
                )
                FilterChip(
                    selected = state.transactionTypeFilter == FinanceTransactionType.EXPENSE,
                    onClick = { viewModel.setTransactionType(FinanceTransactionType.EXPENSE) },
                    label = { Text("Expense") },
                )
                FilterChip(
                    selected = state.transactionTypeFilter == FinanceTransactionType.INCOME,
                    onClick = { viewModel.setTransactionType(FinanceTransactionType.INCOME) },
                    label = { Text("Income") },
                )
                FilterChip(
                    selected = state.categoryFilter != null,
                    onClick = { showCategories = true },
                    label = { Text("Category") },
                )
            }
        }
        if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        }
        if (state.transactions.isEmpty()) {
            item {
                FinanceSurfaceCard {
                    Text(
                        if (state.isLoading) "Loading transactions…" else "No transactions match these filters.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        grouped.forEach { (date, transactions) ->
            item(key = date.toString()) {
                Text(
                    financeDateHeading(date),
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(transactions, key = { it.id }) { transaction ->
                FinanceTransactionRow(
                    transaction = transaction,
                    category = state.categories.find { it.id == transaction.categoryId },
                    onClick = { onOpenTransaction(transaction.id) },
                )
            }
        }
    }
    if (showCategories) {
        AlertDialog(
            onDismissRequest = { showCategories = false },
            title = { Text("Filter by category") },
            text = {
                Column {
                    CategoryFilterRow("All categories", selected = state.categoryFilter == null, onClick = {
                        viewModel.setCategoryFilter(null)
                        showCategories = false
                    })
                    state.categories.forEach { category ->
                        CategoryFilterRow(category.name, selected = state.categoryFilter == category.id, onClick = {
                            viewModel.setCategoryFilter(category.id)
                            showCategories = false
                        })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCategories = false }) { Text("Done") } },
        )
    }
}

@Composable
private fun SearchInput(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Search merchants or notes") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        shape = MaterialTheme.shapes.large,
    )
}

@Composable
private fun CategoryFilterRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}

@Composable
fun FinanceTransactionDetailScreen(
    transactionId: String,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val transactionFlow = remember(transactionId) { viewModel.observeTransaction(transactionId) }
    val entry by transactionFlow.collectAsState(initial = null)
    val loadedEntry = entry
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            FinanceHeader(
                title = "Transaction details",
                subtitle = "Finance / transactions",
                onBack = onBack,
                action = {
                    IconButton(onClick = { loadedEntry?.let { onEdit(it.id) } }, enabled = loadedEntry != null) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit transaction")
                    }
                },
            )
        }
        if (loadedEntry == null) {
            item {
                Text(
                    if (state.isLoading) "Loading transaction…" else "This transaction is no longer available.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val category = state.categories.find { it.id == loadedEntry.categoryId }
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "${if (loadedEntry.type == FinanceTransactionType.EXPENSE) "−" else "+"}${formatRupees(loadedEntry.amountMinor)}",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(loadedEntry.merchant, style = MaterialTheme.typography.titleLarge)
                        Text(
                            formatFinanceDateTime(loadedEntry.dateTimeEpochMillis),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                    }
                }
            }
            item {
                FinanceSurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("DETAILS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        FinanceDetailLine("Category", category?.name ?: "Uncategorized")
                        FinanceDetailLine("Payment method", loadedEntry.paymentMethod)
                        FinanceDetailLine("Recurring", if (loadedEntry.isRecurring) "Yes" else "No")
                    }
                }
            }
            if (loadedEntry.note.isNotBlank()) {
                item {
                    FinanceSurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("NOTE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(loadedEntry.note)
                        }
                    }
                }
            }
            if (state.error != null) {
                item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
            }
            item {
                TextButton(
                    onClick = { showDeleteConfirmation = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Delete transaction")
                }
            }
        }
    }
    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = { Text("Delete transaction?") },
            text = { Text("This transaction will be removed from your finance history.") },
            confirmButton = {
                TextButton(
                    enabled = !isDeleting,
                    onClick = {
                        isDeleting = true
                        scope.launch {
                            if (viewModel.deleteTransaction(transactionId)) onBack()
                            isDeleting = false
                            showDeleteConfirmation = false
                        }
                    },
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirmation = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FinanceDetailLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun FinanceTransactionEditorScreen(
    transactionId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var transactionType by remember(transactionId) { mutableStateOf(FinanceTransactionType.EXPENSE) }
    var amountText by remember(transactionId) { mutableStateOf("") }
    var merchant by remember(transactionId) { mutableStateOf("") }
    var note by remember(transactionId) { mutableStateOf("") }
    var paymentMethod by remember(transactionId) { mutableStateOf("UPI") }
    var selectedCategoryId by remember(transactionId) { mutableStateOf<String?>(null) }
    var date by remember(transactionId) { mutableStateOf(LocalDate.now()) }
    var time by remember(transactionId) { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var recurring by remember(transactionId) { mutableStateOf(false) }
    var loaded by remember(transactionId) { mutableStateOf(transactionId == null) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showPaymentPicker by remember { mutableStateOf(false) }
    val filteredCategories = state.categories.filter { it.transactionType == transactionType }

    LaunchedEffect(transactionId) {
        if (transactionId != null) {
            val existing = viewModel.getTransaction(transactionId)
            if (existing != null) {
                transactionType = existing.type
                amountText = BigDecimal.valueOf(existing.amountMinor, 2).toPlainString()
                merchant = existing.merchant
                note = existing.note
                paymentMethod = existing.paymentMethod
                selectedCategoryId = existing.categoryId
                val local = Instant.ofEpochMilli(existing.dateTimeEpochMillis).atZone(ZoneId.systemDefault())
                date = local.toLocalDate()
                time = local.toLocalTime().withSecond(0).withNano(0)
                recurring = existing.isRecurring
            }
            loaded = true
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            FinanceHeader(
                title = if (transactionId == null) "Add transaction" else "Edit transaction",
                subtitle = "Finance / transactions",
                onBack = onBack,
            )
        }
        item {
            Text("Record an expense or income in INR.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!loaded) {
            item { Text("Loading transaction…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item {
                Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    FinanceTransactionType.entries.forEach { type ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = if (transactionType == type) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            onClick = {
                                transactionType = type
                                selectedCategoryId = null
                            },
                        ) {
                            Text(type.name.lowercase().replaceFirstChar(Char::uppercase), modifier = Modifier.padding(vertical = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = if (transactionType == type) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    }
                }
            }
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AMOUNT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("₹", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            OutlinedTextField(
                                value = amountText,
                                onValueChange = { value ->
                                    amountText = value.filter { it.isDigit() || it == '.' }.take(12)
                                },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text("0.00") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                            Text("INR", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }
            item {
                FinanceFormChoice(
                    label = "Category",
                    value = filteredCategories.find { it.id == selectedCategoryId }?.name ?: "Choose a category",
                    onClick = { showCategoryPicker = true },
                )
            }
            item {
                FinanceFormChoice(
                    label = "Merchant / description",
                    value = merchant.ifBlank { "Add a merchant or description" },
                    onClick = { },
                    content = {
                        OutlinedTextField(
                            value = merchant,
                            onValueChange = { merchant = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("e.g. Third Wave Coffee") },
                            singleLine = true,
                        )
                    },
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FinanceFormChoice(
                        label = "Date",
                        value = date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())),
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, year, month, day -> date = LocalDate.of(year, month + 1, day) },
                                date.year,
                                date.monthValue - 1,
                                date.dayOfMonth,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                        icon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                    )
                    FinanceFormChoice(
                        label = "Time",
                        value = time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())),
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, hour, minute -> time = LocalTime.of(hour, minute) },
                                time.hour,
                                time.minute,
                                false,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                        icon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
                    )
                }
            }
            item {
                FinanceFormChoice(
                    label = "Payment method",
                    value = paymentMethod,
                    onClick = { showPaymentPicker = true },
                )
            }
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Recurring", style = MaterialTheme.typography.titleSmall)
                            Text("Mark as a recurring transaction", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = recurring, onCheckedChange = { recurring = it })
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Note") },
                    placeholder = { Text("Add a note (optional)") },
                    minLines = 2,
                )
            }
            if (state.error != null) {
                item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
            }
            item {
                androidx.compose.material3.Button(
                    onClick = {
                        val minor = parseRupeesToMinor(amountText)
                        if (minor == null) {
                            viewModel.reportError("Enter an amount greater than ₹0.")
                        } else {
                            scope.launch {
                                val transaction = FinanceTransaction(
                                    id = transactionId ?: UUID.randomUUID().toString(),
                                    amountMinor = minor,
                                    type = transactionType,
                                    categoryId = selectedCategoryId,
                                    merchant = merchant,
                                    dateTimeEpochMillis = LocalDateTime.of(date, time)
                                        .atZone(ZoneId.systemDefault())
                                        .toInstant()
                                        .toEpochMilli(),
                                    paymentMethod = paymentMethod,
                                    isRecurring = recurring,
                                    note = note.trim(),
                                )
                                if (viewModel.saveTransaction(transaction)) onSaved()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (transactionId == null) "Save transaction" else "Save changes")
                }
            }
        }
    }
    if (showCategoryPicker) {
        AlertDialog(
            onDismissRequest = { showCategoryPicker = false },
            title = { Text("Choose a category") },
            text = {
                Column {
                    filteredCategories.forEach { category ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedCategoryId = category.id
                                showCategoryPicker = false
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FinanceCategoryIcon(category, size = 36.dp)
                            Text(category.name, modifier = Modifier.padding(start = 12.dp))
                            Spacer(Modifier.weight(1f))
                            if (selectedCategoryId == category.id) {
                                Icon(Icons.Outlined.ChevronRight, contentDescription = "Selected")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCategoryPicker = false }) { Text("Done") } },
        )
    }
    if (showPaymentPicker) {
        AlertDialog(
            onDismissRequest = { showPaymentPicker = false },
            title = { Text("Payment method") },
            text = {
                Column {
                    listOf("UPI", "Bank", "Card", "Cash", "Transit card").forEach { method ->
                        CategoryFilterRow(method, selected = paymentMethod == method, onClick = {
                            paymentMethod = method
                            showPaymentPicker = false
                        })
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPaymentPicker = false }) { Text("Done") } },
        )
    }
}

@Composable
private fun FinanceFormChoice(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (content == null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (content != null) {
                content()
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    icon?.invoke()
                    if (icon == null) Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

private fun financeDateHeading(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "Today, ${date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))}"
        today.minusDays(1) -> "Yesterday, ${date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))}"
        else -> date.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
    }
}
