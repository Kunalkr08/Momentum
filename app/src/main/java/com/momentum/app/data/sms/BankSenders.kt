package com.momentum.app.data.sms

/** A bank that sends transaction SMS, e.g. HDFC Bank as HDFCBK. */
data class BankSender(
    val code: String,
    val bankName: String,
)

/**
 * Recognises bank SMS by the sender ID, never by the text alone.
 *
 * Indian commercial SMS come from headers like `VM-HDFCBK`, `AD-HDFCBK-S` or `JD-SBIUPI-T`:
 * a two-letter operator/circle prefix, the six-letter sender code, and (since 2023) an optional
 * one-letter category suffix. Only the code in the middle identifies the bank.
 */
object BankSenders {
    private val banksByCode: Map<String, String> = buildMap {
        listOf("HDFCBK", "HDFCBN").forEach { put(it, "HDFC Bank") }
        listOf("ICICIB", "ICICIT", "ICICIO").forEach { put(it, "ICICI Bank") }
        listOf("SBIUPI", "SBIINB", "SBIPSG", "CBSSBI", "ATMSBI", "SBIBNK").forEach { put(it, "SBI") }
        put("SBICRD", "SBI Card")
        listOf("AXISBK", "AXISBN", "AXISMR").forEach { put(it, "Axis Bank") }
        listOf("KOTAKB", "KOTAKM").forEach { put(it, "Kotak Bank") }
        put("PAYTMB", "Paytm Payments Bank")
        listOf("YESBNK", "YESBKS").forEach { put(it, "Yes Bank") }
        listOf("IDFCFB", "IDFCBK").forEach { put(it, "IDFC FIRST Bank") }
        listOf("INDUSB", "INDUSL").forEach { put(it, "IndusInd Bank") }
        listOf("PNBSMS", "PUNBNK").forEach { put(it, "PNB") }
        listOf("BOBTXN", "BOBSMS").forEach { put(it, "Bank of Baroda") }
        put("CANBNK", "Canara Bank")
        put("UNIONB", "Union Bank")
        listOf("BOIIND", "BOISMS", "BOIUPI", "BOIATM", "BOIBNK").forEach { put(it, "Bank of India") }
        put("FEDBNK", "Federal Bank")
        put("AUBANK", "AU Bank")
        put("IDBIBK", "IDBI Bank")
    }

    /** All sender codes Momentum understands. */
    val knownCodes: Set<String> get() = banksByCode.keys

    /** The six-letter sender code of [address], or null when it is not a business header. */
    fun senderCode(address: String?): String? {
        val cleaned = address?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: return null
        if (cleaned.any { it.isDigit() } && cleaned.count { it.isDigit() } > 2) return null // a phone number
        val parts = cleaned.split('-').filter { it.isNotEmpty() }
        val code = when {
            parts.size >= 2 && parts[0].length == 2 -> parts[1]
            parts.size == 1 && parts[0].length == 8 && parts[0].drop(2) in banksByCode -> parts[0].drop(2)
            parts.size == 1 -> parts[0]
            else -> parts[0]
        }
        return code.takeIf { it.length in 5..8 && it.all(Char::isLetterOrDigit) }
    }

    /** The bank behind [address], or null for personal numbers and other businesses. */
    fun match(address: String?): BankSender? {
        val code = senderCode(address) ?: return null
        return banksByCode[code]?.let { BankSender(code = code, bankName = it) }
    }

    fun bankName(code: String): String? = banksByCode[code]
}
