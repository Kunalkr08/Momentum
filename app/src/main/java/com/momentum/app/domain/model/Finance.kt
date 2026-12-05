package com.momentum.app.domain.model

enum class FinanceTransactionType {
    EXPENSE,
    INCOME,
}

data class FinanceCategory(
    val id: String,
    val name: String,
    val iconName: String,
    val colorHex: String,
    val sortOrder: Int,
    val transactionType: FinanceTransactionType = FinanceTransactionType.EXPENSE,
    val isCustom: Boolean = false,
)

data class FinanceTransaction(
    val id: String,
    val amountMinor: Long,
    val type: FinanceTransactionType,
    val categoryId: String?,
    val merchant: String,
    val dateTimeEpochMillis: Long,
    val paymentMethod: String,
    val isRecurring: Boolean,
    val note: String,
)

data class FinanceBudget(
    val id: String,
    val categoryId: String,
    val monthKey: String,
    val limitMinor: Long,
    val warningPercent: Int = 80,
)
