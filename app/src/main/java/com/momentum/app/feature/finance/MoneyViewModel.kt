package com.momentum.app.feature.finance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.SmsAccount
import com.momentum.app.domain.repository.BankSmsRepository
import com.momentum.app.domain.repository.BankSmsSettings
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
    val smsAccount: SmsAccount? = null,
    val sms: BankSmsSettings = BankSmsSettings(),
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val selectedDay: MoneyDay? get() = days.firstOrNull { it.date == selectedDate }
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class MoneyViewModel @Inject constructor(
    private val finance: FinanceRepository,
    bankSms: BankSmsRepository,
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
        finance.observeLatestSmsAccount(),
        bankSms.observeSettings(),
    ) { month, selected, transactions, account, sms ->
        val today = today
        MoneyState(
            month = month,
            today = today,
            selectedDate = selected,
            summary = MoneyMonth.summary(transactions),
            leadingBlanks = MoneyMonth.leadingBlanks(month),
            days = MoneyMonth.days(month, transactions, today, zone),
            dayPayments = MoneyMonth.paymentsOn(selected, transactions, zone),
            smsAccount = account,
            sms = sms,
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

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
    }
}
