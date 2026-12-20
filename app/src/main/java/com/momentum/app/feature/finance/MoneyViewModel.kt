package com.momentum.app.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.ImportedAccount
import com.momentum.app.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class MoneyState(
    val month: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val summary: MoneySummary = MoneySummary(0, 0),
    val leadingBlanks: Int = 0,
    val days: List<MoneyDay> = emptyList(),
    val dayPayments: List<FinanceTransaction> = emptyList(),
    /** The bank account of the newest import, or null before the first statement. */
    val account: ImportedAccount? = null,
    /** The last day of the newest statement; days after it have no bank data yet. */
    val statementEnd: LocalDate? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val selectedDay: MoneyDay? get() = days.firstOrNull { it.date == selectedDate }
    val importReminder: ImportReminder? get() = importReminder(month, statementEnd, today)
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class MoneyViewModel @Inject constructor(
    private val finance: FinanceRepository,
    private val clock: Clock,
) : ViewModel() {
    private val zone: ZoneId get() = clock.zone
    private val today: LocalDate get() = LocalDate.now(clock)
    private val month = MutableStateFlow(YearMonth.from(today))
    private val selectedDate = MutableStateFlow(today)

    private val monthTransactions = month.flatMapLatest { month ->
        finance.observeTransactions(
            month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        )
    }

    val state: StateFlow<MoneyState> = combine(
        month,
        selectedDate,
        monthTransactions,
        finance.observeLatestImportedAccount(),
    ) { month, selected, transactions, account ->
        val today = today
        MoneyState(
            month = month,
            today = today,
            selectedDate = selected,
            summary = MoneyMonth.summary(transactions),
            leadingBlanks = MoneyMonth.leadingBlanks(month),
            days = MoneyMonth.days(month, transactions, today, zone),
            dayPayments = MoneyMonth.paymentsOn(selected, transactions, zone),
            account = account,
            statementEnd = account?.let {
                java.time.Instant.ofEpochMilli(it.lastPaymentEpochMillis).atZone(zone).toLocalDate()
            },
            isLoading = false,
        )
    }
        .catch { exception -> emit(MoneyState(isLoading = false, error = exception.message ?: "Could not load your money.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyState())

    fun changeMonth(by: Long) {
        val next = month.value.plusMonths(by)
        month.value = next
        selectedDate.value = MoneyMonth.defaultSelection(next, today)
    }

    /** Opens [date]'s month with that day selected, e.g. after an import. */
    fun show(date: LocalDate) {
        month.value = YearMonth.from(date)
        selectedDate.value = date
    }

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
    }
}
