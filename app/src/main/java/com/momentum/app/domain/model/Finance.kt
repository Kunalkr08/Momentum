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

/** Where a transaction came from: typed in by hand, or read from a bank SMS. */
enum class FinanceTransactionSource {
    MANUAL,
    SMS,
}

/**
 * One payment in or out.
 *
 * [merchant] is the payee as entered by hand or as the bank SMS names it; [customTitle] is the
 * user's own name for an SMS payment and wins over it. [note] is the user's description.
 * Bank fields ([bankName], [accountLast4], [counterparty], [referenceNumber], [rawSms], [smsSender])
 * are only set on SMS payments and never leave the phone.
 */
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
    val source: FinanceTransactionSource = FinanceTransactionSource.MANUAL,
    val customTitle: String? = null,
    val hiddenFromTotals: Boolean = false,
    val bankName: String? = null,
    val accountLast4: String? = null,
    val counterparty: String? = null,
    val referenceNumber: String? = null,
    val rawSms: String? = null,
    val smsSender: String? = null,
    val dedupeKey: String? = null,
) {
    /** The name to show: the user's rename, else the payee. */
    val displayTitle: String
        get() = customTitle?.takeIf { it.isNotBlank() } ?: merchant

    val isRenamed: Boolean
        get() = !customTitle.isNullOrBlank() && customTitle != merchant

    val isFromSms: Boolean
        get() = source == FinanceTransactionSource.SMS
}

/** Money spent, leaving out payments the user hid from totals. */
fun Iterable<FinanceTransaction>.spentMinor(): Long =
    filter { it.type == FinanceTransactionType.EXPENSE && !it.hiddenFromTotals }.sumOf { it.amountMinor }

/** Money received, leaving out payments the user hid from totals. */
fun Iterable<FinanceTransaction>.receivedMinor(): Long =
    filter { it.type == FinanceTransactionType.INCOME && !it.hiddenFromTotals }.sumOf { it.amountMinor }

data class FinanceBudget(
    val id: String,
    val categoryId: String,
    val monthKey: String,
    val limitMinor: Long,
    val warningPercent: Int = 80,
)

/** A bank account seen in SMS, e.g. HDFC Bank ••4821. */
data class SmsAccount(
    val bankName: String,
    val accountLast4: String?,
)
