package com.momentum.app.data.repository

import com.momentum.app.data.local.dao.FinanceDao
import com.momentum.app.data.local.toDomain
import com.momentum.app.data.local.toEntity
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionSource
import com.momentum.app.domain.model.FinanceTransactionType
import com.momentum.app.domain.model.SmsAccount
import com.momentum.app.domain.repository.FinanceRepository
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FinanceRepositoryImpl @Inject constructor(
    private val dao: FinanceDao,
    private val syncScheduler: SyncScheduler,
) : FinanceRepository {
    override fun observeCategories(): Flow<List<FinanceCategory>> =
        dao.observeCategories().map { rows -> rows.map { it.toDomain() } }

    override fun observeTransactions(fromEpochMillis: Long, toEpochMillis: Long): Flow<List<FinanceTransaction>> {
        require(fromEpochMillis < toEpochMillis) { "The end of the range must be after its start." }
        return dao.observeTransactions(fromEpochMillis, toEpochMillis).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeLatestSmsAccount(): Flow<SmsAccount?> =
        dao.observeLatestSmsAccount().map { row ->
            row?.bankName?.let { bank -> SmsAccount(bankName = bank, accountLast4 = row.accountLast4) }
        }

    override fun observeTransaction(id: String): Flow<FinanceTransaction?> =
        dao.observeTransaction(id).map { it?.toDomain() }

    override fun observeBudgets(monthKey: String): Flow<List<FinanceBudget>> {
        YearMonth.parse(monthKey)
        return dao.observeBudgets(monthKey).map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun getTransaction(id: String): FinanceTransaction? =
        dao.getTransaction(id)?.toDomain()

    override suspend fun saveTransaction(transaction: FinanceTransaction) {
        require(transaction.amountMinor > 0) { "Transaction amount must be greater than zero." }
        require(transaction.merchant.isNotBlank()) { "Add a merchant or description." }
        require(transaction.paymentMethod.isNotBlank()) { "Choose a payment method." }
        transaction.categoryId?.let { categoryId ->
            val category = requireNotNull(dao.getCategory(categoryId)) { "Choose an available category." }
            require(category.transactionType == transaction.type) {
                "Choose a category for this transaction type."
            }
        }
        val existing = dao.getTransaction(transaction.id)?.toDomain()
        // The editor only knows the hand-entered fields; keep the SMS and user fields it does not show.
        val merged = existing?.let {
            transaction.copy(
                source = it.source,
                dedupeKey = it.dedupeKey,
                customTitle = it.customTitle,
                hiddenFromTotals = it.hiddenFromTotals,
                bankName = it.bankName,
                accountLast4 = it.accountLast4,
                counterparty = it.counterparty,
                referenceNumber = it.referenceNumber,
                rawSms = it.rawSms,
                smsSender = it.smsSender,
            )
        } ?: transaction
        dao.upsertTransaction(merged.copy(merchant = merged.merchant.trim()).toEntity())
        if (merged.source == FinanceTransactionSource.MANUAL) syncScheduler.enqueueNow()
    }

    override suspend fun deleteTransaction(id: String) {
        val wasManual = dao.getTransaction(id)?.source == FinanceTransactionSource.MANUAL
        dao.deleteTransaction(id)
        if (wasManual) syncScheduler.enqueueNow()
    }

    override suspend fun addSmsTransaction(transaction: FinanceTransaction): Boolean {
        require(transaction.source == FinanceTransactionSource.SMS) { "Only SMS payments are added this way." }
        requireNotNull(transaction.dedupeKey) { "An SMS payment needs a dedupe key." }
        require(transaction.amountMinor > 0) { "Transaction amount must be greater than zero." }
        return dao.insertTransactionIfNew(transaction.toEntity()) != -1L
    }

    override suspend fun renameTransaction(id: String, title: String) {
        val existing = requireNotNull(dao.getTransaction(id)) { "This payment is no longer available." }
        val trimmed = title.trim()
        if (existing.source == FinanceTransactionSource.SMS) {
            dao.updateCustomTitle(id, trimmed.takeIf { it.isNotEmpty() && it != existing.merchant })
        } else {
            require(trimmed.isNotEmpty()) { "Add a name for this payment." }
            dao.updateMerchant(id, trimmed)
            syncScheduler.enqueueNow()
        }
    }

    override suspend fun updateDescription(id: String, description: String) {
        val existing = dao.getTransaction(id) ?: return
        if (existing.note == description) return
        dao.updateNote(id, description)
        if (existing.source == FinanceTransactionSource.MANUAL) syncScheduler.enqueueNow()
    }

    override suspend fun setHiddenFromTotals(id: String, hidden: Boolean) {
        dao.updateHiddenFromTotals(id, hidden)
    }

    override suspend fun saveCategory(category: FinanceCategory) {
        require(category.name.isNotBlank()) { "Category name cannot be blank." }
        require(category.colorHex.matches(Regex("^#[0-9A-Fa-f]{6}$"))) {
            "Choose a valid six-digit hex color."
        }
        dao.upsertCategory(category.copy(name = category.name.trim()).toEntity())
        syncScheduler.enqueueNow()
    }

    override suspend fun deleteCategory(id: String) {
        require(dao.getCategory(id)?.isCustom == true) { "Only custom categories can be deleted." }
        dao.deleteCategory(id)
        syncScheduler.enqueueNow()
    }

    override suspend fun saveBudget(budget: FinanceBudget) {
        YearMonth.parse(budget.monthKey)
        require(budget.limitMinor > 0) { "Budget amount must be greater than zero." }
        require(budget.warningPercent in 1..100) { "Budget warning must be between 1 and 100 percent." }
        require(dao.getCategory(budget.categoryId)?.transactionType == FinanceTransactionType.EXPENSE) {
            "Budgets can only be set for expense categories."
        }
        dao.upsertBudget(budget.toEntity())
        syncScheduler.enqueueNow()
    }

    override suspend fun deleteBudget(id: String) {
        dao.deleteBudget(id)
        syncScheduler.enqueueNow()
    }
}
