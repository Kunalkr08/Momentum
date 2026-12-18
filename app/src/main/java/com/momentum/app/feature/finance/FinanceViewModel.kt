package com.momentum.app.feature.finance

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** Month data for the manual editor and the budgets, categories and trends screens. */
data class FinanceState(
    val month: YearMonth = YearMonth.now(),
    val categories: List<FinanceCategory> = emptyList(),
    val transactions: List<FinanceTransaction> = emptyList(),
    val budgets: List<FinanceBudget> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel @Inject constructor(
    private val repository: FinanceRepository,
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val error = MutableStateFlow<String?>(null)

    private val financeState = combine(
        selectedMonth,
        repository.observeCategories(),
        selectedMonth.flatMapLatest { month ->
            repository.observeTransactions(month.atDay(1).startOfDayEpoch(), month.plusMonths(1).atDay(1).startOfDayEpoch())
        },
        selectedMonth.flatMapLatest { repository.observeBudgets(it.toString()) },
    ) { month, categories, transactions, budgets ->
        FinanceState(
            month = month,
            categories = categories,
            transactions = transactions,
            budgets = budgets,
            isLoading = false,
        )
    }

    val state: StateFlow<FinanceState> = combine(financeState, error) { data, message ->
        data.copy(error = message)
    }
        .catch { exception ->
            emit(FinanceState(isLoading = false, error = exception.message ?: "Could not load finance data."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceState())

    fun changeMonth(amount: Long) {
        selectedMonth.value = selectedMonth.value.plusMonths(amount)
    }

    fun setMonth(monthKey: String) {
        selectedMonth.value = YearMonth.parse(monthKey)
    }

    suspend fun getTransaction(id: String): FinanceTransaction? = repository.getTransaction(id)

    fun observeTransaction(id: String): Flow<FinanceTransaction?> = repository.observeTransaction(id)

    fun reportError(message: String) {
        error.value = message
    }

    suspend fun saveTransaction(transaction: FinanceTransaction): Boolean =
        try {
            error.value = null
            repository.saveTransaction(transaction)
            true
        } catch (exception: IllegalArgumentException) {
            error.value = exception.message ?: "Check the transaction details."
            false
        } catch (exception: SQLiteException) {
            error.value = exception.message ?: "Could not save this transaction."
            false
        }

    suspend fun deleteTransaction(id: String): Boolean =
        runOperation("Could not delete this transaction.") { repository.deleteTransaction(id) }

    suspend fun saveCategory(category: FinanceCategory): Boolean =
        runOperation("Could not save this category.") { repository.saveCategory(category) }

    suspend fun deleteCategory(id: String): Boolean =
        runOperation("Could not delete this category.") { repository.deleteCategory(id) }

    suspend fun saveBudget(budget: FinanceBudget): Boolean =
        runOperation("Could not save this budget.") { repository.saveBudget(budget) }

    suspend fun deleteBudget(id: String): Boolean =
        runOperation("Could not delete this budget.") { repository.deleteBudget(id) }

    fun clearError() {
        error.value = null
    }

    private suspend fun runOperation(
        fallback: String,
        operation: suspend () -> Unit,
    ): Boolean =
        try {
            error.value = null
            operation()
            true
        } catch (exception: IllegalArgumentException) {
            error.value = exception.message ?: fallback
            false
        } catch (exception: SQLiteException) {
            error.value = exception.message ?: fallback
            false
        }

    private fun LocalDate.startOfDayEpoch(): Long =
        atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

