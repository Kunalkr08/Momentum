package com.momentum.app.domain.repository

import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.SmsAccount
import kotlinx.coroutines.flow.Flow

interface FinanceRepository {
    fun observeCategories(): Flow<List<FinanceCategory>>
    /** Every transaction in [fromEpochMillis, toEpochMillis), newest first, hidden ones included. */
    fun observeTransactions(fromEpochMillis: Long, toEpochMillis: Long): Flow<List<FinanceTransaction>>
    fun observeTransaction(id: String): Flow<FinanceTransaction?>
    /** The bank and account of the newest SMS payment, or null before any was imported. */
    fun observeLatestSmsAccount(): Flow<SmsAccount?>
    fun observeBudgets(monthKey: String): Flow<List<FinanceBudget>>
    suspend fun getTransaction(id: String): FinanceTransaction?
    suspend fun saveTransaction(transaction: FinanceTransaction)
    suspend fun deleteTransaction(id: String)
    /** Stores an SMS payment unless it is already there. Returns true when it was new. */
    suspend fun addSmsTransaction(transaction: FinanceTransaction): Boolean
    /** Renames a payment. A blank title on an SMS payment goes back to the bank's payee name. */
    suspend fun renameTransaction(id: String, title: String)
    suspend fun updateDescription(id: String, description: String)
    suspend fun setHiddenFromTotals(id: String, hidden: Boolean)
    suspend fun saveCategory(category: FinanceCategory)
    suspend fun deleteCategory(id: String)
    suspend fun saveBudget(budget: FinanceBudget)
    suspend fun deleteBudget(id: String)
}
