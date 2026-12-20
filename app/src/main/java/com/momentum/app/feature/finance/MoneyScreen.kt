package com.momentum.app.feature.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.SouthWest
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.format.formatCompactRupees
import com.momentum.app.core.format.formatRupees
import com.momentum.app.core.format.formatSignedRupees
import com.momentum.app.domain.model.FinanceTransaction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Money: one month at a glance, filled in from imported bank statements. */
@Composable
fun MoneyScreen(
    showDay: LocalDate?,
    onDayShown: () -> Unit,
    onOpenPayment: (String) -> Unit,
    onImportStatement: () -> Unit,
    onAddPayment: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenTrends: () -> Unit,
    viewModel: MoneyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val colors = moneyColors

    LaunchedEffect(showDay) {
        if (showDay != null) {
            viewModel.show(showDay)
            onDayShown()
        }
    }

    Box(Modifier.fillMaxSize().background(colors.page)) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                MoneyHeader(
                    state = state,
                    onPrevious = { viewModel.changeMonth(-1) },
                    onNext = { viewModel.changeMonth(1) },
                    onImport = onImportStatement,
                    onAddPayment = onAddPayment,
                    onOpenBudgets = onOpenBudgets,
                    onOpenCategories = onOpenCategories,
                    onOpenTrends = onOpenTrends,
                )
            }
            when {
                state.isLoading -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.green)
                    }
                }
                state.error != null -> item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
                else -> {
                    item { HeroCard(state) }
                    state.importReminder?.let { reminder ->
                        item { ImportReminderCard(reminder, state.today, onImport = onImportStatement) }
                    }
                    item { DayByDayCard(state = state, onSelect = viewModel::selectDate) }
                    item { SelectedDay(state = state, onOpenPayment = onOpenPayment) }
                }
            }
        }
    }
}

@Composable
private fun MoneyHeader(
    state: MoneyState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onImport: () -> Unit,
    onAddPayment: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenTrends: () -> Unit,
) {
    val colors = moneyColors
    var menuOpen by remember { mutableStateOf(false) }
    Column {
        // Line 1: which account, and the menu. Line 2: the month, which shrinks to fit beside its buttons.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.account?.let { account ->
                    account.bankName + (account.accountLast4?.let { " ••$it" } ?: "")
                } ?: "No statement yet",
                style = MaterialTheme.typography.labelLarge,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.MoreHoriz, contentDescription = "More", tint = colors.ink)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    MenuItem("Import statement", Icons.Outlined.FileUpload) { menuOpen = false; onImport() }
                    MenuItem("Add payment by hand", Icons.Outlined.Add) { menuOpen = false; onAddPayment() }
                    MenuItem("Budgets", Icons.Outlined.PieChart) { menuOpen = false; onOpenBudgets() }
                    MenuItem("Categories", Icons.Outlined.Category) { menuOpen = false; onOpenCategories() }
                    MenuItem("Trends", Icons.Outlined.Analytics) { menuOpen = false; onOpenTrends() }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FitText(
                text = buildAnnotatedString {
                    append(state.month.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()))
                    withStyle(SpanStyle(color = colors.muted.copy(alpha = 0.55f))) { append(" ${state.month.year}") }
                },
                style = moneyTitle,
                color = colors.ink,
                minSize = 18,
                modifier = Modifier.weight(1f),
            )
            RoundButton(Icons.Outlined.ChevronLeft, "Previous month", onPrevious)
            RoundButton(Icons.Outlined.ChevronRight, "Next month", onNext)
        }
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, contentDescription = null) }, onClick = onClick)
}

@Composable
private fun HeroCard(state: MoneyState) {
    val colors = moneyColors
    val left = state.summary.leftMinor
    MoneyCard(modifier = Modifier.fillMaxWidth(), color = colors.hero, padding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Left this month", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.7f))
                FitText(
                    (if (left < 0) "−" else "") + formatRupees(kotlin.math.abs(left)),
                    style = bigAmount(40),
                    color = Color.White,
                    minSize = 22,
                )
            }
            state.statementEnd?.let { end ->
                Surface(shape = MoneyShapes.pill, color = colors.heroTile, contentColor = colors.mint) {
                    Text(
                        "Up to " + end.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        val percent = state.summary.spentPercent
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(colors.heroTrack)) {
            Box(
                Modifier
                    .fillMaxWidth(((percent ?: if (state.summary.outMinor > 0) 100 else 0) / 100f).coerceIn(0f, 1f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(if (left < 0) Color(0xFFFF9C8A) else colors.mint),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (percent != null) "$percent% of money in is spent" else "No money in yet this month",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HeroTile("Money in", formatRupees(state.summary.inMinor), Icons.Outlined.SouthWest, colors.mint, Modifier.weight(1f))
            HeroTile("Money out", formatRupees(state.summary.outMinor), Icons.Outlined.NorthEast, Color.White, Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroTile(label: String, amount: String, icon: ImageVector, accent: Color, modifier: Modifier) {
    val colors = moneyColors
    Surface(modifier = modifier, shape = MoneyShapes.tile, color = colors.heroTile) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp)) }
                Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
            }
            FitText(
                amount,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                minSize = 12,
            )
        }
    }
}

@Composable
private fun DayByDayCard(state: MoneyState, onSelect: (LocalDate) -> Unit) {
    val colors = moneyColors
    MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(start = 12.dp, end = 12.dp, top = 18.dp, bottom = 14.dp)) {
        Row(modifier = Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Day by day",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            Legend(Modifier.size(7.dp).clip(CircleShape).background(colors.green), "In")
            Spacer(Modifier.width(12.dp))
            Legend(Modifier.width(14.dp).height(9.dp).clip(RoundedCornerShape(3.dp)).background(colors.heatHigh), "Big spend")
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { day ->
                Text(
                    day,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.muted,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        val noDataAfter = state.statementEnd?.takeIf { !it.isAfter(state.today) } ?: state.today
        val cells: List<MoneyDay?> = List(state.leadingBlanks) { null } + state.days
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            cells.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    week.forEach { day ->
                        if (day == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            DayCell(
                                day = day,
                                selected = day.date == state.selectedDate,
                                noData = day.date.isAfter(noDataAfter),
                                onClick = { onSelect(day.date) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Legend(swatch: Modifier, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(swatch)
        Text(label, style = MaterialTheme.typography.labelSmall, color = moneyColors.muted)
    }
}

@Composable
private fun heat(level: SpendLevel): Color {
    val colors = moneyColors
    return when (level) {
        SpendLevel.NONE -> colors.card
        SpendLevel.LOW -> colors.heatLow
        SpendLevel.MEDIUM -> colors.heatMedium
        SpendLevel.HIGH -> colors.heatHigh
    }
}

@Composable
private fun DayCell(day: MoneyDay, selected: Boolean, noData: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = moneyColors
    val background = when {
        selected -> colors.hero
        noData -> colors.card
        else -> heat(day.level)
    }
    val foreground = when {
        selected -> Color.White
        noData -> colors.muted.copy(alpha = 0.5f)
        else -> colors.ink
    }
    val label = buildString {
        append(day.date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())))
        append(", spent ")
        append(if (day.spentMinor > 0) formatRupees(day.spentMinor) else "nothing")
        if (day.hasIncome) append(", money came in")
    }
    Column(
        modifier = modifier
            .height(54.dp)
            .clip(MoneyShapes.cell)
            .background(background)
            .then(if (day.isToday && !selected) Modifier.border(1.5.dp, colors.ink, MoneyShapes.cell) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(top = 6.dp, bottom = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            day.date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = foreground,
        )
        Text(
            if (!noData && day.spentMinor > 0) formatCompactRupees(day.spentMinor) else "",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = foreground.copy(alpha = 0.75f),
            maxLines = 1,
        )
        Box(
            Modifier.size(5.dp).clip(CircleShape).background(
                when {
                    !day.hasIncome -> Color.Transparent
                    selected -> colors.mint
                    else -> colors.green
                },
            ),
        )
    }
}

/** The slim "statement ends …" card under the summary; the whole card opens the import. */
@Composable
private fun ImportReminderCard(reminder: ImportReminder, today: LocalDate, onImport: () -> Unit) {
    val colors = moneyColors
    val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    val (title, subtitle) = when (reminder) {
        ImportReminder.NoStatement -> "No statement yet" to "Import your bank statement to fill your calendar"
        is ImportReminder.Behind -> "Statement ends ${reminder.end.format(dayMonth)}" to
            if (reminder.fillFrom == today) {
                "Import a newer one to fill in today"
            } else {
                "Import a newer one to fill ${reminder.fillFrom.format(dayMonth)} onwards"
            }
    }
    Surface(
        onClick = onImport,
        shape = RoundedCornerShape(22.dp),
        color = colors.card,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.ink)
                Text(subtitle, fontSize = 12.sp, color = colors.muted)
            }
            Box(
                Modifier
                    .height(40.dp)
                    .clip(MoneyShapes.pill)
                    .background(colors.cta)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Import", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onCta, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SelectedDay(state: MoneyState, onOpenPayment: (String) -> Unit) {
    val colors = moneyColors
    val date = state.selectedDate
    val day = state.selectedDay
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            if (day != null && (day.spentMinor > 0 || day.receivedMinor > 0)) {
                Surface(shape = MoneyShapes.pill, color = colors.card) {
                    Text(
                        buildList {
                            if (day.receivedMinor > 0) add("+${formatRupees(day.receivedMinor)}")
                            if (day.spentMinor > 0) add("−${formatRupees(day.spentMinor)}")
                        }.joinToString(" · "),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink,
                    )
                }
            }
        }
        MoneyCard(modifier = Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
            if (state.dayPayments.isEmpty()) {
                Text(
                    if (state.account == null) "No payments yet." else "No payments on this day.",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                )
            } else {
                state.dayPayments.forEach { payment -> PaymentRow(payment, onClick = { onOpenPayment(payment.id) }) }
            }
        }
    }
}

@Composable
private fun PaymentRow(payment: FinanceTransaction, onClick: () -> Unit) {
    val colors = moneyColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryTile(payment.displayTitle, payment.isIncome)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                payment.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                payment.metaLine(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            formatSignedRupees(payment),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = when {
                payment.hiddenFromTotals -> colors.muted
                payment.isIncome -> colors.green
                else -> colors.ink
            },
        )
    }
}

/** The longest months at a narrow width and a large system font must stay on one line. */
@Preview(name = "Header 360dp, font 1.3", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun MoneyHeaderNarrowPreview() {
    Column(Modifier.background(moneyColors.page).padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(9, 11, 12).forEach { month ->
            MoneyHeader(
                state = MoneyState(
                    month = java.time.YearMonth.of(2026, month),
                    account = com.momentum.app.domain.model.ImportedAccount("Bank of India", "3107", 0L),
                    isLoading = false,
                ),
                onPrevious = {}, onNext = {}, onImport = {}, onAddPayment = {}, onOpenBudgets = {}, onOpenCategories = {}, onOpenTrends = {},
            )
        }
        HeroCard(
            MoneyState(
                summary = MoneySummary(inMinor = 1_25_00_000L, outMinor = 3_86_400L),
                statementEnd = LocalDate.of(2026, 12, 18),
                isLoading = false,
            ),
        )
    }
}

@Preview(name = "Import reminder states", widthDp = 360, showBackground = true)
@Composable
private fun ImportReminderPreview() {
    val today = LocalDate.of(2026, 12, 20)
    Column(Modifier.background(moneyColors.page).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ImportReminderCard(ImportReminder.NoStatement, today) {}
        ImportReminderCard(ImportReminder.Behind(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 19)), today) {}
        ImportReminderCard(ImportReminder.Behind(LocalDate.of(2026, 12, 19), today), today) {}
    }
}
