package com.momentum.app.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.ScreenContentPadding
import com.momentum.app.core.format.formatFinanceDateTime
import com.momentum.app.core.format.formatFinanceTime
import com.momentum.app.core.format.formatSignedRupees
import com.momentum.app.core.format.prettifyPayee
import com.momentum.app.domain.model.FinanceTransaction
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
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(payment?.id) { payment?.let { viewModel.loadDescription(it.note) } }

    LazyColumn(
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to month")
                }
                Text(
                    "Payment",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(onClick = { menuOpen = true }, enabled = payment != null) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (payment?.isFromSms == false) {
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
            payment == null -> item {
                Text("This payment is no longer available.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> {
                item { HeaderCard(payment, onRename = viewModel::rename) }
                item {
                    DescriptionCard(
                        text = description ?: payment.note,
                        onChange = viewModel::onDescriptionChange,
                    )
                }
                item { DetailsCard(payment) }
                payment.rawSms?.let { sms -> item { OriginalSmsCard(payment, sms) } }
                if (state.error != null) {
                    item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
                }
                item {
                    OutlinedButton(
                        onClick = { viewModel.setHidden(!payment.hiddenFromTotals) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(
                            if (payment.hiddenFromTotals) "Count in totals again" else "Hide from totals",
                            color = if (payment.hiddenFromTotals) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                if (payment.hiddenFromTotals) {
                    item {
                        Text(
                            "Hidden payments stay in the day's list but are left out of money in, money out and budgets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this payment?") },
            text = {
                Text(
                    if (payment?.isFromSms == true) {
                        "It is removed from Momentum. The bank message stays on your phone; " +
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
private fun HeaderCard(payment: FinanceTransaction, onRename: (String) -> Boolean) {
    var editing by rememberSaveable(payment.id) { mutableStateOf(false) }
    var draft by rememberSaveable(payment.id) { mutableStateOf(payment.displayTitle) }
    val shownTitle = if (payment.isRenamed) payment.displayTitle else prettifyPayee(payment.displayTitle)
    MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PaymentAvatar(payment, size = 56.dp)
            if (!editing) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        shownTitle,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    FilledTonalIconButton(
                        onClick = { draft = payment.displayTitle; editing = true },
                        modifier = Modifier.size(36.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Rename payment", modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Payment name", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val save = { if (onRename(draft)) editing = false }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it.take(60) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { save() }),
                        )
                        Button(onClick = save, shape = RoundedCornerShape(14.dp), modifier = Modifier.height(52.dp)) {
                            Text("Save")
                        }
                    }
                    if (payment.isFromSms) {
                        Text(
                            "From SMS: “${payment.merchant}”",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (!editing && payment.isFromSms && payment.isRenamed) {
                Text(
                    "From SMS: “${payment.merchant}”",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                formatSignedRupees(payment),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = if (payment.isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "${if (payment.isIncome) "Received" else "Paid"} · ${formatFinanceDateTime(payment.dateTimeEpochMillis)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DescriptionCard(text: String, onChange: (String) -> Unit) {
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Description", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = text,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                placeholder = { Text("What was this for? e.g. Team lunch, my share for 4 people") },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    focusedContainerColor = MaterialTheme.colorScheme.background,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                minLines = 3,
            )
            Text(
                "Only you see this. Saved automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailsCard(payment: FinanceTransaction) {
    val rows = buildList {
        payment.bankName?.let { bank ->
            add("Account" to (bank + (payment.accountLast4?.let { " ••$it" } ?: "")))
        }
        add((if (payment.isIncome) "Received via" else "Paid via") to payment.paymentMethod)
        payment.counterparty?.let { add((if (payment.isIncome) "From" to it else "To" to it)) }
        payment.referenceNumber?.let {
            add((if (payment.paymentMethod == "UPI") "UPI reference" else "Reference") to it)
        }
        if (!payment.isFromSms && payment.isRecurring) add("Recurring" to "Yes")
    }
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) MomentumRowDivider(startInset = 0.dp)
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f).padding(start = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OriginalSmsCard(payment: FinanceTransaction, sms: String) {
    var open by rememberSaveable(payment.id) { mutableStateOf(false) }
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Surface(onClick = { open = !open }, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("Original bank message", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        if (open) "Hide" else "Show",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (open) {
                Column(
                    modifier = Modifier
                        .padding(bottom = 14.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "From ${payment.smsSender ?: payment.bankName.orEmpty()} · ${formatFinanceTime(payment.dateTimeEpochMillis)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(sms, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
