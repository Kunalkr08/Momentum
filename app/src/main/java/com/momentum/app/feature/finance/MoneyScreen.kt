package com.momentum.app.feature.finance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumCircleButton
import com.momentum.app.core.designsystem.components.MomentumProgressBar
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumScreenTitle
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.ScreenContentPadding
import com.momentum.app.core.designsystem.theme.isMomentumDark
import com.momentum.app.core.format.formatCompactRupees
import com.momentum.app.core.format.formatFinanceTime
import com.momentum.app.core.format.formatRupees
import com.momentum.app.core.format.formatSignedRupees
import com.momentum.app.core.format.prettifyPayee
import com.momentum.app.domain.model.FinanceTransaction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Money: one month at a glance, filled in from bank SMS. Replaces the old finance home. */
@Composable
fun MoneyScreen(
    onOpenPayment: (String) -> Unit,
    onOpenSmsSetup: () -> Unit,
    onAddPayment: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenTrends: () -> Unit,
    viewModel: MoneyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    // First visit: explain SMS tracking once.
    LaunchedEffect(state.isLoading, state.sms.setupSeen) {
        if (!state.isLoading && !state.sms.setupSeen) onOpenSmsSetup()
    }

    LazyColumn(
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            MoneyHeader(
                state = state,
                onOpenSmsSetup = onOpenSmsSetup,
                onAddPayment = onAddPayment,
                onOpenBudgets = onOpenBudgets,
                onOpenCategories = onOpenCategories,
                onOpenTrends = onOpenTrends,
            )
        }
        when {
            state.isLoading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            state.error != null -> item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
            else -> {
                item {
                    MonthCard(
                        state = state,
                        onPrevious = { viewModel.changeMonth(-1) },
                        onNext = { viewModel.changeMonth(1) },
                    )
                }
                item { DayByDayCard(state = state, onSelect = viewModel::selectDate) }
                item { SelectedDay(state = state, onOpenPayment = onOpenPayment, onAddPayment = onAddPayment) }
            }
        }
    }
}

@Composable
private fun MoneyHeader(
    state: MoneyState,
    onOpenSmsSetup: () -> Unit,
    onAddPayment: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenTrends: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    MomentumScreenTitle(
        title = "Money",
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MomentumCircleButton(
                    icon = Icons.Outlined.AccountBalance,
                    contentDescription = "Bank SMS settings",
                    onClick = onOpenSmsSetup,
                )
                Box {
                    MomentumCircleButton(
                        icon = Icons.Outlined.MoreVert,
                        contentDescription = "More",
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        MenuItem("Add payment by hand", Icons.Outlined.Add) { menuOpen = false; onAddPayment() }
                        MenuItem("Budgets", Icons.Outlined.PieChart) { menuOpen = false; onOpenBudgets() }
                        MenuItem("Categories", Icons.Outlined.Category) { menuOpen = false; onOpenCategories() }
                        MenuItem("Trends", Icons.Outlined.Analytics) { menuOpen = false; onOpenTrends() }
                    }
                }
            }
        },
    )
    Row(
        modifier = Modifier.padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val synced = state.sms.trackingEnabled
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (synced) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
        )
        Text(
            text = when {
                !synced -> "Added by hand · SMS sync is off"
                state.smsAccount != null -> buildString {
                    append("Synced from SMS · ")
                    append(state.smsAccount.bankName)
                    state.smsAccount.accountLast4?.let { append(" ••").append(it) }
                }
                else -> "Synced from SMS · waiting for your first bank message"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}

@Composable
private fun MonthCard(state: MoneyState, onPrevious: () -> Unit, onNext: () -> Unit) {
    MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious) { Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month") }
                Text(
                    state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onNext) { Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month") }
            }
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlowTile(
                    label = "Money in",
                    amount = formatRupees(state.summary.inMinor),
                    icon = Icons.Outlined.ArrowUpward,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                FlowTile(
                    label = "Money out",
                    amount = formatRupees(state.summary.outMinor),
                    icon = Icons.Outlined.ArrowDownward,
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            Column(modifier = Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val percent = state.summary.spentPercent
                val left = state.summary.leftMinor
                MomentumProgressBar(
                    progress = (percent ?: if (state.summary.outMinor > 0) 100 else 0) / 100f,
                    height = 8.dp,
                    color = if (left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Row {
                    Text(
                        if (percent != null) "$percent% of income spent" else "No money in yet this month",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (left >= 0) "${formatRupees(left)} left" else "${formatRupees(-left)} over",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (left >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun FlowTile(
    label: String,
    amount: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = container, contentColor = content) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                Text(label, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                amount,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DayByDayCard(state: MoneyState, onSelect: (LocalDate) -> Unit) {
    MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
                Text("Day by day", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("Amount spent each day", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { day ->
                    Text(
                        day,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val cells: List<MoneyDay?> = List(state.leadingBlanks) { null } + state.days
            cells.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { day ->
                        if (day == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            DayCell(
                                day = day,
                                selected = day.date == state.selectedDate,
                                onClick = { onSelect(day.date) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(MaterialTheme.colorScheme.primary, "Money came in", Modifier.size(6.dp))
                LegendDot(heatColor(SpendLevel.HIGH), "Heavier spending", Modifier.width(12.dp).height(8.dp))
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, swatchModifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(swatchModifier.clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Light peach tints in light mode; the same hue, translucent, on the dark slate. */
@Composable
private fun heatColor(level: SpendLevel): Color {
    if (isMomentumDark) {
        val peach = Color(0xFFF2A65A)
        return when (level) {
            SpendLevel.NONE -> MaterialTheme.colorScheme.background
            SpendLevel.LOW -> peach.copy(alpha = 0.10f)
            SpendLevel.MEDIUM -> peach.copy(alpha = 0.20f)
            SpendLevel.HIGH -> peach.copy(alpha = 0.32f)
        }
    }
    return when (level) {
        SpendLevel.NONE -> MaterialTheme.colorScheme.background
        SpendLevel.LOW -> Color(0xFFFBF3EC)
        SpendLevel.MEDIUM -> Color(0xFFF8E6D6)
        SpendLevel.HIGH -> Color(0xFFF2D3B8)
    }
}

@Composable
private fun DayCell(day: MoneyDay, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        selected -> colors.primary
        day.isFuture -> colors.surface
        else -> heatColor(day.level)
    }
    val foreground = when {
        selected -> colors.onPrimary
        day.isFuture -> colors.outline
        else -> colors.onSurface
    }
    val border = if (day.isToday && !selected) BorderStroke(1.5.dp, colors.primary) else null
    val label = buildString {
        append(day.date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())))
        append(", spent ")
        append(if (day.spentMinor > 0) formatRupees(day.spentMinor) else "nothing")
        if (day.hasIncome) append(", money came in")
    }
    Column(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .then(if (border != null) Modifier.border(border, RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(top = 5.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            day.date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = foreground,
        )
        Text(
            when {
                day.isFuture -> ""
                day.spentMinor > 0 -> formatCompactRupees(day.spentMinor)
                else -> "–"
            },
            style = MaterialTheme.typography.labelSmall,
            color = foreground.copy(alpha = 0.85f),
            maxLines = 1,
        )
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !day.hasIncome -> Color.Transparent
                        selected -> colors.onPrimary
                        else -> colors.primary
                    },
                ),
        )
    }
}

@Composable
private fun SelectedDay(state: MoneyState, onOpenPayment: (String) -> Unit, onAddPayment: () -> Unit) {
    val date = state.selectedDate
    val title = buildString {
        when (date) {
            state.today -> append("Today, ")
            state.today.minusDays(1) -> append("Yesterday, ")
            else -> append(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())).append(", ")
        }
        append(date.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())))
    }
    val day = state.selectedDay
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (day != null && (day.spentMinor > 0 || day.receivedMinor > 0)) {
                Text(
                    buildList {
                        if (day.receivedMinor > 0) add("+${formatRupees(day.receivedMinor)}")
                        if (day.spentMinor > 0) add("−${formatRupees(day.spentMinor)}")
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        MomentumSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                if (state.dayPayments.isEmpty()) {
                    Text(
                        if (state.sms.trackingEnabled) "No bank messages for this day." else "Nothing recorded for this day.",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onAddPayment, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                        Text("Add a payment by hand")
                    }
                } else {
                    state.dayPayments.forEachIndexed { index, payment ->
                        if (index > 0) MomentumRowDivider(startInset = 68.dp)
                        PaymentRow(payment, onClick = { onOpenPayment(payment.id) })
                    }
                }
            }
        }
        if (state.dayPayments.isNotEmpty()) {
            Text(
                "Tap a payment to rename it or add a note.",
                modifier = Modifier.padding(horizontal = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PaymentAvatar(payment: FinanceTransaction, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (payment.isIncome) colors.primaryContainer else colors.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            payment.displayTitle.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "₹",
            style = if (size >= 56.dp) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            color = if (payment.isIncome) colors.onPrimaryContainer else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun PaymentRow(payment: FinanceTransaction, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PaymentAvatar(payment)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (payment.isRenamed) payment.displayTitle else prettifyPayee(payment.displayTitle),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                payment.metaLine(formatFinanceTime(payment.dateTimeEpochMillis)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            formatSignedRupees(payment),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = when {
                payment.hiddenFromTotals -> MaterialTheme.colorScheme.outline
                payment.isIncome -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
