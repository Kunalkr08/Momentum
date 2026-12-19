package com.momentum.app.feature.finance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.format.formatRupees
import com.momentum.app.domain.model.FinanceTransaction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/** One payment: rename it, describe it, see where it came from, or leave it out of the totals. */
@Composable
fun PaymentDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: PaymentDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val description by viewModel.description.collectAsState()
    val payment = state.payment
    val colors = moneyColors
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(payment?.id) { payment?.let { viewModel.loadDescription(it.note) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.page),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back to month", onBack)
                Spacer(Modifier.weight(1f))
                Box {
                    RoundButton(Icons.Outlined.MoreHoriz, "More options", { menuOpen = true }, enabled = payment != null)
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (payment?.isImported == false) {
                            DropdownMenuItem(
                                text = { Text("Edit amount and details") },
                                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                onClick = { menuOpen = false; onEdit(payment.id) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete payment") },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                            onClick = { menuOpen = false; confirmDelete = true },
                        )
                    }
                }
            }
        }
        when {
            state.isLoading -> Unit
            payment == null -> item { Text("This payment is no longer available.", color = colors.muted) }
            else -> {
                item { HeroCard(payment, onRename = viewModel::rename) }
                item { DescriptionCard(text = description ?: payment.note, onChange = viewModel::onDescriptionChange) }
                if (payment.isImported) item { FactsGrid(payment) }
                payment.statementLine?.let { line -> item { StatementLineCard(line, payment.statementRowNumber) } }
                if (state.error != null) item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
                item { HideRow(payment.hiddenFromTotals, onChange = viewModel::setHidden) }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this payment?") },
            text = {
                Text(
                    if (payment?.isImported == true) {
                        "It is removed from Momentum. Importing the same statement again brings it back; " +
                            "to just leave it out of your totals, use Hide from totals instead."
                    } else {
                        "It is removed from your money history."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { if (viewModel.delete()) onBack() }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HeroCard(payment: FinanceTransaction, onRename: (String) -> Boolean) {
    val colors = moneyColors
    var editing by rememberSaveable(payment.id) { mutableStateOf(false) }
    val date = Instant.ofEpochMilli(payment.dateTimeEpochMillis).atZone(ZoneId.systemDefault())
    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CategoryTile(payment.displayTitle, payment.isIncome, size = 48.dp, corner = 16.dp)
            Column {
                Text(
                    (if (payment.isIncome) "Received · " else "Paid · ") +
                        date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                )
                Text(
                    buildList {
                        add(payment.paymentMethod)
                        payment.bankName?.let { add(it + (payment.accountLast4?.let { last4 -> " ••$last4" } ?: "")) }
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
        }
        FitText(
            (if (payment.isIncome) "+" else "−") + formatRupees(payment.amountMinor),
            style = bigAmount(44),
            color = if (payment.isIncome) colors.green else colors.ink,
            minSize = 24,
            modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
        )
        if (editing) {
            TitleEditor(
                initial = payment.displayTitle,
                onSave = { title -> if (onRename(title)) editing = false },
            )
        } else {
            Surface(
                onClick = { editing = true },
                shape = MoneyShapes.pill,
                color = colors.field,
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        payment.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(colors.cta),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = colors.onCta, modifier = Modifier.size(14.dp)) }
                }
            }
        }
        if (payment.isImported && payment.isRenamed) {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Bank's name: " + (payment.narrationName ?: payment.merchant),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    " · Use this",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.green,
                    modifier = Modifier.clickable { onRename("") },
                )
            }
        }
    }
}

/** The bank's own spelling of the payee, e.g. BIGBOWLCAFE, when the narration has it. */
private val FinanceTransaction.narrationName: String?
    get() = narration?.split('/', '-')?.map { it.trim() }
        ?.firstOrNull { it.equals(merchant, ignoreCase = true) }

@Composable
private fun TitleEditor(initial: String, onSave: (String) -> Unit) {
    val colors = moneyColors
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .weight(1f)
                .clip(MoneyShapes.cell)
                .background(colors.field)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.ink, fontWeight = FontWeight.Bold),
                cursorBrush = SolidColor(colors.green),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSave(value.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Surface(onClick = { onSave(value.text) }, shape = MoneyShapes.pill, color = colors.cta, contentColor = colors.onCta) {
            Text("Save", modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DescriptionCard(text: String, onChange: (String) -> Unit) {
    val colors = moneyColors
    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Description",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            Text("Saved as you type", style = MaterialTheme.typography.labelSmall, color = colors.muted)
        }
        Spacer(Modifier.size(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .clip(MoneyShapes.cell)
                .background(colors.field)
                .padding(14.dp),
        ) {
            if (text.isEmpty()) {
                Text("What was this for? Who was it with?", style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
            BasicTextField(
                value = text,
                onValueChange = onChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.ink),
                cursorBrush = SolidColor(colors.green),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FactsGrid(payment: FinanceTransaction) {
    val facts = listOf(
        (if (payment.isIncome) "Received from" else "Paid to") to (payment.vpa ?: payment.merchant),
        (if (payment.paymentMethod == "UPI") "UPI reference" else "Reference") to (payment.referenceNumber ?: "—"),
        "Balance after" to (payment.balanceAfterMinor?.let(::formatRupees) ?: "—"),
        "Imported from" to (payment.statementFile ?: payment.bankName ?: "Bank statement"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        facts.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, value) -> FactTile(label, value, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FactTile(label: String, value: String, modifier: Modifier) {
    val colors = moneyColors
    Surface(modifier = modifier, shape = MoneyShapes.tile, color = colors.card) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.muted)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatementLineCard(line: String, rowNumber: Int?) {
    val colors = moneyColors
    var open by rememberSaveable { mutableStateOf(false) }
    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Original statement line",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = colors.muted)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    line,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.field).padding(12.dp),
                )
                rowNumber?.let { Text("Row $it of the file", style = MaterialTheme.typography.labelSmall, color = colors.muted) }
            }
        }
    }
}

@Composable
private fun HideRow(hidden: Boolean, onChange: (Boolean) -> Unit) {
    val colors = moneyColors
    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hide from totals", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.ink)
                Text("For transfers between your own accounts", style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
            Switch(
                checked = hidden,
                onCheckedChange = onChange,
                colors = SwitchDefaults.colors(checkedTrackColor = colors.green, checkedThumbColor = colors.card),
            )
        }
    }
}
