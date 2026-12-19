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

/** Where a transaction came from. */
enum class FinanceTransactionSource {
    /** Typed in by hand. */
    MANUAL,

    /** A line of a bank statement CSV the user imported. */
    CSV_IMPORT,

    /** Read from a bank SMS by an earlier test build; kept so those payments still show. */
    SMS,
}

/**
 * One payment in or out.
 *
 * [merchant] is the payee as entered by hand, or the name cleaned from the statement's narration;
 * [customTitle] is the user's own name for an imported payment and wins over it. [note] is the
 * user's description. The bank and statement fields are only set on imported payments.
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
    /** The UPI ID on the other side, when the narration has one. */
    val vpa: String? = null,
    val referenceNumber: String? = null,
    /** The statement's own description of the payment, as the bank wrote it. */
    val narration: String? = null,
    val balanceAfterMinor: Long? = null,
    val statementFile: String? = null,
    val statementRowNumber: Int? = null,
    /** The statement row as it was in the file, for "Original statement line". */
    val statementLine: String? = null,
    val dedupeKey: String? = null,
) {
    /** The name to show: the user's rename, else the payee. */
    val displayTitle: String
        get() = customTitle?.takeIf { it.isNotBlank() } ?: merchant

    val isRenamed: Boolean
        get() = !customTitle.isNullOrBlank() && customTitle != merchant

    /** Came from a bank statement (or an SMS test build), not typed in. */
    val isImported: Boolean
        get() = source != FinanceTransactionSource.MANUAL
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

/** The bank account of the newest import, e.g. Bank of India ••3107, and its last payment's date. */
data class ImportedAccount(
    val bankName: String,
    val accountLast4: String?,
    val lastPaymentEpochMillis: Long,
)
