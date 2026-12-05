package com.momentum.app.domain.repository

import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionType
import kotlinx.coroutines.flow.Flow

interface FinanceRepository {
    fun observeCategories(): Flow<List<FinanceCategory>>
    fun observeTransactions(
        fromEpochMillis: Long,
        toEpochMillis: Long,
        search: String = "",
        type: FinanceTransactionType? = null,
        categoryId: String? = null,
    ): Flow<List<FinanceTransaction>>
    fun observeTransaction(id: String): Flow<FinanceTransaction?>
    fun observeBudgets(monthKey: String): Flow<List<FinanceBudget>>
    suspend fun getTransaction(id: String): FinanceTransaction?
    suspend fun saveTransaction(transaction: FinanceTransaction)
    suspend fun deleteTransaction(id: String)
    suspend fun saveCategory(category: FinanceCategory)
    suspend fun deleteCategory(id: String)
    suspend fun saveBudget(budget: FinanceBudget)
    suspend fun deleteBudget(id: String)
}
