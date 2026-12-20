package com.momentum.app.feature.finance

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.format.formatRupees
import com.momentum.app.data.statement.ColumnMapping
import com.momentum.app.data.statement.ParsedStatement
import com.momentum.app.data.statement.StatementRow
import com.momentum.app.domain.model.FinanceTransactionType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Import a bank statement (CSV or Excel): pick the file, check its rows, import. The file never leaves the phone. */
@Composable
fun StatementImportScreen(
    onClose: () -> Unit,
    onImported: (LocalDate?) -> Unit,
    viewModel: StatementImportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.onFilePicked(uri)
    }
    val pick = { picker.launch(STATEMENT_TYPES) }

    BackHandler(enabled = state.step == ImportStep.CHECK) { viewModel.back() }
    LaunchedEffect(state.importedUpTo, state.importedCount) {
        if (state.importedUpTo != null) onImported(state.importedUpTo)
    }

    Box(Modifier.fillMaxSize().background(moneyColors.page)) {
        when (state.step) {
            ImportStep.PICK -> PickStep(state, onClose = onClose, onPick = pick, onContinue = viewModel::toCheck)
            ImportStep.CHECK -> CheckStep(
                state = state,
                onBack = { viewModel.back() },
                onToggle = viewModel::toggle,
                onRename = viewModel::rename,
                onChangeColumns = viewModel::changeColumns,
                onImport = viewModel::import,
            )
        }
    }
}

/**
 * CSV and Excel, under the names apps report them by. Some file managers call every download
 * application/octet-stream, so that is accepted too; the file's bytes decide how it is read.
 */
private val STATEMENT_TYPES = arrayOf(
    "text/csv",
    "text/comma-separated-values",
    "application/csv",
    "text/plain",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "application/octet-stream",
)

@Composable
private fun TopProgress(step: Int, onClose: () -> Unit, closeIcon: Boolean = true) {
    val colors = moneyColors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        RoundButton(
            if (closeIcon) Icons.Outlined.Close else Icons.AutoMirrored.Outlined.ArrowBack,
            if (closeIcon) "Close" else "Back",
            onClose,
        )
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(2) { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(if (index < step) colors.ink else colors.ink.copy(alpha = 0.12f)),
                )
            }
        }
        Text("$step of 2", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.muted)
    }
}

@Composable
private fun PickStep(state: StatementImportState, onClose: () -> Unit, onPick: () -> Unit, onContinue: () -> Unit) {
    val colors = moneyColors
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { TopProgress(step = 1, onClose = onClose) }
            item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Import your bank statement", style = moneyTitle, color = colors.ink)
                    Text(
                        "Choose the CSV or Excel file your bank gives you. You'll check every payment before anything is added.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.muted,
                    )
                }
            }
            item {
                Surface(
                    onClick = onPick,
                    shape = MoneyShapes.card,
                    color = colors.hero,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        TileBox(52.dp, 18.dp, colors.mint) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = colors.hero)
                        }
                        Column {
                            Text(
                                if (state.preview == null) "Choose statement file" else "Choose another file",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                            )
                            Text("CSV or Excel · Files, Downloads or Google Drive", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                        }
                    }
                }
            }
            if (state.isReading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.green)
                    }
                }
            }
            state.preview?.let { preview -> item { FileChip(preview.statement) } }
            state.error?.let { message -> item { ErrorCard(message) } }
            item { BankStepsCard(state.preview?.statement?.bankName ?: "Bank of India") }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(colors.page).padding(start = 18.dp, end = 18.dp, bottom = 20.dp, top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.muted, modifier = Modifier.size(14.dp))
                Text("Read on your phone. The file isn't uploaded.", style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            BlackPill(
                text = "Continue",
                trailingIcon = Icons.AutoMirrored.Outlined.ArrowForward,
                onClick = onContinue,
                enabled = state.preview != null && !state.isReading,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FileChip(statement: ParsedStatement) {
    val colors = moneyColors
    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TileBox(44.dp, 14.dp, colors.field) {
                Text(statement.fileType.label, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = colors.green, maxLines = 1)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    statement.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        statement.bankName ?: "Bank not recognised",
                        statement.sheetName?.takeIf { statement.otherStatementSheets.isNotEmpty() }?.let { "Sheet \"$it\"" },
                        "${statement.rows.size} rows",
                        dateRange(statement.firstDate, statement.lastDate),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Outlined.CheckCircle, contentDescription = "File read", tint = colors.green)
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    MoneyCard(modifier = Modifier.fillMaxWidth(), color = Color(0xFFFBE9E7), padding = PaddingValues(16.dp)) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF8C1D18))
    }
}

@Composable
private fun BankStepsCard(bankName: String) {
    val colors = moneyColors
    val steps = if (bankName == "Bank of India") {
        listOf(
            "Open BOI Mobile or Star Connect internet banking and go to your account statement.",
            "Pick the dates you want and download as Excel or CSV.",
            "Come back here and choose the file from Downloads or Drive.",
        )
    } else {
        listOf(
            "Open your bank's app or internet banking and find the account statement.",
            "Pick the dates you want and download it as Excel or CSV.",
            "Come back here and choose the file from Downloads or Drive.",
        )
    }
    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
        Text(
            "Get the statement from $bankName",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = colors.ink,
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            steps.forEachIndexed { index, text ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(colors.field), contentAlignment = Alignment.Center) {
                        Text("${index + 1}", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = colors.ink)
                    }
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.muted, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CheckStep(
    state: StatementImportState,
    onBack: () -> Unit,
    onToggle: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onChangeColumns: (ColumnMapping) -> Unit,
    onImport: () -> Unit,
) {
    val colors = moneyColors
    val statement = state.preview?.statement ?: return
    var mappingOpen by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { TopProgress(step = 2, onClose = onBack, closeIcon = false) }
            item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Check and import", style = moneyTitle, color = colors.ink)
                    Text(
                        listOfNotNull(
                            statement.source,
                            statement.accountLast4?.let { "••$it" },
                            dateRange(statement.firstDate, statement.lastDate),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("To import", state.includedRows.size, dark = true, modifier = Modifier.weight(1f))
                    StatTile("Already in", state.alreadyImportedCount, dark = false, modifier = Modifier.weight(1f))
                    StatTile("Not payments", state.skippedCount, dark = false, modifier = Modifier.weight(1f))
                }
            }
            item { ColumnsCard(statement, onChange = { mappingOpen = true }) }
            if (statement.otherStatementSheets.isNotEmpty()) {
                item {
                    Text(
                        "Read from sheet \"${statement.sheetName}\". Other sheets that look like statements: " +
                            statement.otherStatementSheets.joinToString(", ") + ".",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
            state.error?.let { message -> item { ErrorCard(message) } }
            item {
                Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.Bottom) {
                    Text(
                        "Payments",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "−${formatRupees(state.includedOutMinor)} · +${formatRupees(state.includedInMinor)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.muted,
                    )
                }
            }
            if (state.newRows.isEmpty()) {
                item {
                    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(18.dp)) {
                        Text(
                            "Every payment in this file is already in Momentum.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }
                }
            }
            items(state.newRows, key = { it.dedupeKey }) { row ->
                ImportRow(
                    row = row,
                    title = state.titleOf(row),
                    included = row.dedupeKey !in state.excluded,
                    onToggle = { onToggle(row.dedupeKey) },
                    onRename = { onRename(row.dedupeKey, it) },
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(colors.page).padding(start = 18.dp, end = 18.dp, bottom = 20.dp, top = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val count = state.includedRows.size
            BlackPill(
                text = when {
                    state.isImporting -> "Importing…"
                    count == 1 -> "Import 1 payment"
                    else -> "Import $count payments"
                },
                icon = Icons.Outlined.Check,
                onClick = onImport,
                enabled = count > 0 && !state.isImporting,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("You can rename any payment later too", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
    if (mappingOpen) {
        ColumnMappingDialog(
            statement = statement,
            onDismiss = { mappingOpen = false },
            onApply = { mapping -> mappingOpen = false; onChangeColumns(mapping) },
        )
    }
}

@Composable
private fun StatTile(label: String, value: Int, dark: Boolean, modifier: Modifier) {
    val colors = moneyColors
    Surface(modifier = modifier, shape = MoneyShapes.tile, color = if (dark) colors.hero else colors.card) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FitText(value.toString(), style = bigAmount(26), color = if (dark) Color.White else colors.ink, minSize = 16)
            FitText(label, style = MaterialTheme.typography.labelMedium, color = if (dark) colors.mint else colors.muted, minSize = 9)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnsCard(statement: ParsedStatement, onChange: () -> Unit) {
    val colors = moneyColors
    val m = statement.mapping
    fun header(index: Int) = statement.headers.getOrNull(index)?.takeIf { it.isNotBlank() }
    val chips = listOfNotNull(
        header(m.date)?.let { "Date: $it" },
        header(m.narration)?.let { "Description: $it" },
        header(m.debit)?.let { "Out: $it" },
        header(m.credit)?.let { "In: $it" },
        header(m.amount)?.let { "Amount: $it" },
        header(m.drCr)?.let { "Dr/Cr: $it" },
        header(m.balance)?.let { "Balance: $it" },
    )
    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                statement.profileName?.let { "Columns read as $it" } ?: "Columns",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onChange) { Text("Change", color = colors.green, fontWeight = FontWeight.Bold) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEach { chip ->
                Text(
                    chip,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink,
                    modifier = Modifier.clip(MoneyShapes.pill).background(colors.field).padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ImportRow(
    row: StatementRow,
    title: String,
    included: Boolean,
    onToggle: () -> Unit,
    onRename: (String) -> Unit,
) {
    val colors = moneyColors
    var editing by rememberSaveable(row.dedupeKey) { mutableStateOf(false) }
    val isIncome = row.type == FinanceTransactionType.INCOME
    Surface(
        shape = MoneyShapes.tile,
        color = colors.card,
        modifier = Modifier.fillMaxWidth().alpha(if (included) 1f else 0.65f),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (included) colors.cta else Color.Transparent)
                    .then(if (included) Modifier else Modifier.border(1.5.dp, colors.muted.copy(alpha = 0.5f), CircleShape))
                    .clickable(role = Role.Checkbox, onClick = onToggle)
                    .semantics { contentDescription = if (included) "Included, tap to skip" else "Skipped, tap to include" },
                contentAlignment = Alignment.Center,
            ) {
                if (included) Icon(Icons.Outlined.Check, contentDescription = null, tint = colors.onCta, modifier = Modifier.size(15.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (editing) {
                    InlineTitleField(title, onDone = { onRename(it); editing = false })
                } else {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { editing = true },
                    )
                }
                Text(
                    row.date.format(DateTimeFormatter.ofPattern("dd/MM", Locale.getDefault())) + " · " + row.narration,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                (if (isIncome) "+" else "−") + formatRupees(row.amountMinor),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (isIncome) colors.green else colors.ink,
            )
        }
    }
}

@Composable
private fun InlineTitleField(initial: String, onDone: (String) -> Unit) {
    val colors = moneyColors
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleSmall.copy(color = colors.ink, fontWeight = FontWeight.Bold),
        cursorBrush = SolidColor(colors.green),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone(text) }),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.field)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .focusRequester(focus),
    )
}

private enum class MappingField(val label: String) {
    DATE("Date"), NARRATION("Description"), DEBIT("Money out"), CREDIT("Money in"),
    AMOUNT("Amount (one column)"), DR_CR("Dr/Cr marker"), BALANCE("Balance"),
}

private fun ColumnMapping.get(field: MappingField) = when (field) {
    MappingField.DATE -> date
    MappingField.NARRATION -> narration
    MappingField.DEBIT -> debit
    MappingField.CREDIT -> credit
    MappingField.AMOUNT -> amount
    MappingField.DR_CR -> drCr
    MappingField.BALANCE -> balance
}

private fun ColumnMapping.with(field: MappingField, index: Int) = when (field) {
    MappingField.DATE -> copy(date = index)
    MappingField.NARRATION -> copy(narration = index)
    MappingField.DEBIT -> copy(debit = index)
    MappingField.CREDIT -> copy(credit = index)
    MappingField.AMOUNT -> copy(amount = index)
    MappingField.DR_CR -> copy(drCr = index)
    MappingField.BALANCE -> copy(balance = index)
}

/** Lets the user say which column is which; Momentum remembers it for this bank's files. */
@Composable
private fun ColumnMappingDialog(statement: ParsedStatement, onDismiss: () -> Unit, onApply: (ColumnMapping) -> Unit) {
    var mapping by remember { mutableStateOf(statement.mapping) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Which column is which?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MappingField.entries.forEach { field ->
                    MappingRow(field.label, statement.headers, mapping.get(field)) { mapping = mapping.with(field, it) }
                }
                if (!mapping.isUsable) {
                    Text(
                        "Choose a date, a description and money out/in (or one amount column).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(mapping) }, enabled = mapping.isUsable) { Text("Use these columns") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MappingRow(label: String, headers: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = moneyColors
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Box {
            Text(
                headers.getOrNull(selected)?.ifBlank { "Column ${selected + 1}" } ?: "None",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(MoneyShapes.pill)
                    .background(colors.field)
                    .clickable { open = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("None") }, onClick = { open = false; onSelect(-1) })
                headers.forEachIndexed { index, header ->
                    DropdownMenuItem(
                        text = { Text(header.ifBlank { "Column ${index + 1}" }) },
                        onClick = { open = false; onSelect(index) },
                    )
                }
            }
        }
    }
}

private fun dateRange(first: LocalDate?, last: LocalDate?): String? {
    if (first == null || last == null) return null
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    return when {
        first == last -> first.format(dayMonth)
        first.month == last.month && first.year == last.year -> "${first.dayOfMonth}–${last.format(dayMonth)}"
        else -> "${first.format(dayMonth)} – ${last.format(dayMonth)}"
    }
}
