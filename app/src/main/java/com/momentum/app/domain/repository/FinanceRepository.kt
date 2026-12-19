package com.momentum.app.domain.repository

import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.ImportedAccount
import kotlinx.coroutines.flow.Flow

interface FinanceRepository {
    fun observeCategories(): Flow<List<FinanceCategory>>
    /** Every transaction in [fromEpochMillis, toEpochMillis), newest first, hidden ones included. */
    fun observeTransactions(fromEpochMillis: Long, toEpochMillis: Long): Flow<List<FinanceTransaction>>
    fun observeTransaction(id: String): Flow<FinanceTransaction?>
    /** The bank and account of the newest imported payment, or null before any import. */
    fun observeLatestImportedAccount(): Flow<ImportedAccount?>
    fun observeBudgets(monthKey: String): Flow<List<FinanceBudget>>
    suspend fun getTransaction(id: String): FinanceTransaction?
    suspend fun saveTransaction(transaction: FinanceTransaction)
    suspend fun deleteTransaction(id: String)
    /** Which of these dedupe keys are already stored. */
    suspend fun existingDedupeKeys(keys: Collection<String>): Set<String>
    /**
     * Stores imported payments, skipping any whose dedupe key is already there, so a re-import
     * never touches the user's title, description or hide flag. Returns how many were new.
     */
    suspend fun addImportedTransactions(transactions: List<FinanceTransaction>): Int
    /** Renames a payment. A blank title on an imported payment goes back to the bank's name. */
    suspend fun renameTransaction(id: String, title: String)
    suspend fun updateDescription(id: String, description: String)
    suspend fun setHiddenFromTotals(id: String, hidden: Boolean)
    suspend fun saveCategory(category: FinanceCategory)
    suspend fun deleteCategory(id: String)
    suspend fun saveBudget(budget: FinanceBudget)
    suspend fun deleteBudget(id: String)
}
