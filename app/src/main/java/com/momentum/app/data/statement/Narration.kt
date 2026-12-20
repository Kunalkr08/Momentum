package com.momentum.app.data.statement

import java.util.Locale

/** What a statement's narration says about a payment, besides its amount. */
data class NarrationDetails(
    /** A short, readable payee name to start the title with, e.g. "Bigbowlcafe". */
    val title: String,
    /** UPI, NEFT, IMPS, RTGS, ATM, Card, Auto-debit, Cheque or Bank. */
    val mode: String,
    val reference: String?,
    val vpa: String?,
)

/**
 * Reads bank narrations such as
 * `UPI/DR/434987612045/BIGBOWLCAFE/UTIB/bigbowlcafe@okaxis` (Bank of India),
 * `UPI-ZOMATO-zomato@hdfcbank-HDFC0000001-434987612060-PAYMENT` (HDFC),
 * `NEFT/AXISN12345678/ACME CORP`, `IMPS/P2A/434987612062/PIXEL STUDIO`, `ATM WDL/S1ANBI12/NEW DELHI`
 * and `POS 4xxxxx1234 DMART AVENUE`.
 */
object Narration {
    private val vpaRegex = Regex("""[A-Za-z0-9._-]{2,}@[A-Za-z][A-Za-z0-9.]{1,}""")
    private val upiRefRegex = Regex("""(?<![0-9])(\d{12})(?![0-9])""")
    private val utrRegex = Regex("""\b([A-Z]{4}[0-9A-Z]{8,18})\b""")
    private val ifscRegex = Regex("""^[A-Z]{4}0[A-Z0-9]{6}$""")
    private val bankCodeRegex = Regex("""^[A-Z]{4}$""")

    fun read(narration: String): NarrationDetails {
        val text = narration.trim().replace(Regex("""\s+"""), " ")
        val upper = text.uppercase(Locale.ROOT)
        val mode = mode(upper)
        val vpa = vpaRegex.find(text)?.value?.lowercase(Locale.ROOT)
        val reference = upiRefRegex.find(text)?.groupValues?.get(1)
            ?: if (mode in setOf("NEFT", "IMPS", "RTGS")) utrRegex.find(upper)?.groupValues?.get(1) else null
        return NarrationDetails(title = title(text, upper, mode, vpa), mode = mode, reference = reference, vpa = vpa)
    }

    private fun mode(upper: String): String = when {
        upper.startsWith("UPI") || "/UPI/" in upper || " UPI " in " $upper " -> "UPI"
        upper.startsWith("NEFT") || "NEFT" in upper.take(12) -> "NEFT"
        upper.startsWith("IMPS") || "MMT/IMPS" in upper -> "IMPS"
        upper.startsWith("RTGS") -> "RTGS"
        upper.startsWith("ATM") || "ATM WDL" in upper || "NWD" in upper.take(6) || "CASH WDL" in upper -> "ATM"
        upper.startsWith("POS") || "ECOM" in upper.take(8) || "DEBIT CARD" in upper -> "Card"
        upper.startsWith("ACH") || upper.startsWith("NACH") || "SI " in upper.take(4) -> "Auto-debit"
        upper.startsWith("CHQ") || upper.startsWith("CLG") || "CHEQUE" in upper -> "Cheque"
        else -> "Bank"
    }

    private fun title(text: String, upper: String, mode: String, vpa: String?): String {
        when {
            mode == "ATM" -> return "ATM withdrawal"
            Regex("""\b(INT\.?PD|INTEREST|INT CR)\b""").containsMatchIn(upper) -> return "Interest"
            Regex("""\b(CHRG|CHARGES|SMS ALERT|GST|AMC)\b""").containsMatchIn(upper) && mode == "Bank" ->
                return "Bank charges"
        }
        val parts = text.split('/', '-', ':', '*').map { it.trim() }.filter { it.isNotEmpty() }
        val name = parts.drop(1).firstOrNull { isName(it) }
            ?: parts.firstOrNull { isName(it) && it.uppercase(Locale.ROOT) !in channelWords }
            ?: vpa?.substringBefore('@')
            ?: text
        return prettify(name.removePrefix("POS ").let { if (mode == "Card") cardMerchant(it) else it })
    }

    /** A piece of the narration that reads like a person or shop, not a code, number or channel. */
    private fun isName(part: String): Boolean {
        val upper = part.uppercase(Locale.ROOT)
        if (upper in channelWords) return false
        if ('@' in part) return false
        if (ifscRegex.matches(upper) || bankCodeRegex.matches(upper)) return false
        val letters = part.count(Char::isLetter)
        val digits = part.count(Char::isDigit)
        return letters >= 3 && digits <= letters / 3
    }

    /** "4XXXXX1234 DMART AVENUE" → "DMART AVENUE". */
    private fun cardMerchant(part: String): String =
        part.split(' ').dropWhile { word -> word.any(Char::isDigit) || word.uppercase(Locale.ROOT) in channelWords }
            .joinToString(" ").ifBlank { part }

    private val channelWords = setOf(
        "UPI", "DR", "CR", "NEFT", "IMPS", "RTGS", "P2A", "P2M", "P2P", "MMT", "POS", "ECOM", "ACH", "NACH",
        "TRANSFER", "BY TRANSFER", "TO TRANSFER", "PAYMENT", "PAY", "SENT", "RECEIVED", "UPIINTENT", "UPI INTENT",
        "COLLECT", "REQ", "TXN", "INB", "MB", "IB", "FT", "TRF", "TO", "BY", "FROM", "NA",
    )

    /** "AMIT KUMAR" → "Amit Kumar"; mixed-case names are left as written. */
    fun prettify(name: String): String {
        val trimmed = name.trim().take(60)
        if (trimmed.any(Char::isLowerCase)) return trimmed
        return trimmed.lowercase(Locale.ROOT).split(' ').filter { it.isNotEmpty() }.joinToString(" ") { word ->
            word.replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }
}
