package com.momentum.app.feature.finance

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionType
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

data class FinanceState(
    val month: YearMonth = YearMonth.now(),
    val categories: List<FinanceCategory> = emptyList(),
    val transactions: List<FinanceTransaction> = emptyList(),
    val budgets: List<FinanceBudget> = emptyList(),
    val previousMonthExpensesMinor: Long = 0,
    val searchQuery: String = "",
    val transactionTypeFilter: FinanceTransactionType? = null,
    val categoryFilter: String? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel @Inject constructor(
    private val repository: FinanceRepository,
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val searchQuery = MutableStateFlow("")
    private val transactionType = MutableStateFlow<FinanceTransactionType?>(null)
    private val categoryFilter = MutableStateFlow<String?>(null)
    private val error = MutableStateFlow<String?>(null)

    private val transactions = combine(
        selectedMonth,
        searchQuery,
        transactionType,
        categoryFilter,
    ) { month, search, type, categoryId ->
        TransactionQuery(month, search, type, categoryId)
    }.flatMapLatest { query ->
        repository.observeTransactions(
            fromEpochMillis = query.month.atDay(1).startOfDayEpoch(),
            toEpochMillis = query.month.plusMonths(1).atDay(1).startOfDayEpoch(),
            search = query.search,
            type = query.type,
            categoryId = query.categoryId,
        )
    }

    private val previousMonthExpenses = selectedMonth.flatMapLatest { month ->
        val previous = month.minusMonths(1)
        repository.observeTransactions(
            fromEpochMillis = previous.atDay(1).startOfDayEpoch(),
            toEpochMillis = previous.plusMonths(1).atDay(1).startOfDayEpoch(),
            type = FinanceTransactionType.EXPENSE,
        )
    }

    private val baseFinanceState = combine(
        selectedMonth,
        repository.observeCategories(),
        transactions,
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

    private val filterState = combine(searchQuery, transactionType, categoryFilter) { search, type, categoryId ->
        FilterState(search, type, categoryId)
    }

    private val financeState = combine(baseFinanceState, previousMonthExpenses, filterState) { data, previous, filters ->
        data.copy(
            previousMonthExpensesMinor = previous.sumOf { it.amountMinor },
            searchQuery = filters.search,
            transactionTypeFilter = filters.type,
            categoryFilter = filters.categoryId,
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

    fun setSearchQuery(value: String) {
        searchQuery.value = value
    }

    fun setTransactionType(value: FinanceTransactionType?) {
        transactionType.value = value
    }

    fun setCategoryFilter(value: String?) {
        categoryFilter.value = value
    }

    fun clearFilters() {
        searchQuery.value = ""
        transactionType.value = null
        categoryFilter.value = null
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

    private data class TransactionQuery(
        val month: YearMonth,
        val search: String,
        val type: FinanceTransactionType?,
        val categoryId: String?,
    )

    private data class FilterState(
        val search: String,
        val type: FinanceTransactionType?,
        val categoryId: String?,
    )

    private fun LocalDate.startOfDayEpoch(): Long =
        atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

