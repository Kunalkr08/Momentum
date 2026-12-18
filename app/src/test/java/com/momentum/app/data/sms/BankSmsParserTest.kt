package com.momentum.app.data.sms

import com.momentum.app.domain.model.FinanceTransactionSource
import com.momentum.app.domain.model.FinanceTransactionType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BankSmsParserTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun at(date: String, time: String = "13:42"): Long =
        LocalDateTime.parse("${date}T$time").atZone(zone).toInstant().toEpochMilli()

    private fun parse(sender: String, body: String, received: Long = at("2026-12-17")) =
        BankSmsParser.parse(sender, body, received, zone)

    // ---- HDFC ----

    @Test
    fun hdfcUpiDebit() {
        val sms = parse(
            "VM-HDFCBK-S",
            "Sent Rs.860.00\nFrom HDFC Bank A/C *4821\nTo BIGBOWLCAFE\nOn 17/12/26\nRef 434987612045\n" +
                "Not You?\nCall 18002586161/SMS BLOCK UPI to 7308080808",
        )
        assertNotNull(sms)
        sms!!
        assertEquals("HDFC Bank", sms.bank.bankName)
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(86_000L, sms.amountMinor)
        assertEquals("4821", sms.accountLast4)
        assertEquals("BIGBOWLCAFE", sms.payee)
        assertEquals("434987612045", sms.referenceNumber)
        assertEquals("UPI", sms.mode)
        assertEquals(LocalDate.of(2026, 12, 17), sms.transactionDate)
        assertEquals(at("2026-12-17"), sms.epochMillis)
    }

    @Test
    fun hdfcUpiCreditFromVpa() {
        val sms = parse(
            "AD-HDFCBK",
            "Rs.1200.00 credited to HDFC Bank A/c XX4821 on 10-12-26 from VPA amit.k@okhdfcbank (UPI 434987612046)",
            received = at("2026-12-10", "20:45"),
        )!!
        assertEquals(FinanceTransactionType.INCOME, sms.type)
        assertEquals(120_000L, sms.amountMinor)
        assertEquals("4821", sms.accountLast4)
        assertEquals("amit.k@okhdfcbank", sms.payee)
        assertEquals("amit.k@okhdfcbank", sms.vpa)
        assertEquals("434987612046", sms.referenceNumber)
    }

    @Test
    fun hdfcCardSpend() {
        val sms = parse(
            "VM-HDFCBK",
            "Spent Rs.3,499 On HDFC Bank Card 1234 At AMAZON PAY INDIA On 2026-12-12:14:18:07 Not You? " +
                "To Block+Reissue Call 18002586161/SMS BLOCK CC 1234 to 7308080808",
            received = at("2026-12-12", "14:18"),
        )!!
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(349_900L, sms.amountMinor)
        assertEquals("1234", sms.accountLast4)
        assertEquals("AMAZON PAY INDIA", sms.payee)
        assertEquals("Card", sms.mode)
        assertEquals(LocalDate.of(2026, 12, 12), sms.transactionDate)
    }

    // ---- ICICI ----

    @Test
    fun iciciUpiDebitNamesPayeeBeforeCredited() {
        val sms = parse(
            "AX-ICICIT-S",
            "ICICI Bank Acct XX123 debited for Rs 742.00 on 17-Dec-26; RAHUL VERMA credited. UPI:434987612047. " +
                "Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.",
        )!!
        assertEquals("ICICI Bank", sms.bank.bankName)
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(74_200L, sms.amountMinor)
        assertEquals("123", sms.accountLast4)
        assertEquals("RAHUL VERMA", sms.payee)
        assertEquals("434987612047", sms.referenceNumber)
        assertEquals(LocalDate.of(2026, 12, 17), sms.transactionDate)
    }

    @Test
    fun iciciCredit() {
        val sms = parse(
            "JM-ICICIB",
            "Dear Customer, Acct XX123 is credited with Rs 6000.00 on 15-Dec-26 from PIXEL STUDIO. " +
                "UPI:434987612048-ICICI Bank.",
            received = at("2026-12-15", "12:00"),
        )!!
        assertEquals(FinanceTransactionType.INCOME, sms.type)
        assertEquals(600_000L, sms.amountMinor)
        assertEquals("PIXEL STUDIO", sms.payee)
        assertEquals("434987612048", sms.referenceNumber)
    }

    // ---- SBI ----

    @Test
    fun sbiUpiDebitWithoutCurrencySymbol() {
        val sms = parse(
            "JD-SBIUPI-S",
            "Dear UPI user A/C X0937 debited by 250.0 on date 16Dec26 trf to UBER INDIA Refno 434987612049. " +
                "If not u? call 1800111109. -SBI",
            received = at("2026-12-16", "09:20"),
        )!!
        assertEquals("SBI", sms.bank.bankName)
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(25_000L, sms.amountMinor)
        assertEquals("0937", sms.accountLast4)
        assertEquals("UBER INDIA", sms.payee)
        assertEquals("434987612049", sms.referenceNumber)
        assertEquals(LocalDate.of(2026, 12, 16), sms.transactionDate)
    }

    @Test
    fun sbiCreditWithoutPayeeFallsBackToMode() {
        val sms = parse(
            "VK-SBIINB",
            "Dear SBI UPI User, ur A/cX0937 credited by Rs500 on 10Dec26 by  (Ref no 434987612050)",
            received = at("2026-12-10"),
        )!!
        assertEquals(FinanceTransactionType.INCOME, sms.type)
        assertEquals(50_000L, sms.amountMinor)
        assertEquals("0937", sms.accountLast4)
        assertNull(sms.payee)
        assertEquals("434987612050", sms.referenceNumber)
        assertEquals("Received via UPI", sms.toTransaction("id").merchant)
    }

    // ---- Axis ----

    @Test
    fun axisUpiDebitWithSlashFormat() {
        val sms = parse(
            "VK-AXISBK-S",
            "INR 1,540.00 debited\nA/c no. XX7788\n07-12-26, 11:02:44\nUPI/P2M/434987612051/TATA POWER\n" +
                "Not you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank",
            received = at("2026-12-07", "11:02"),
        )!!
        assertEquals("Axis Bank", sms.bank.bankName)
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(154_000L, sms.amountMinor)
        assertEquals("7788", sms.accountLast4)
        assertEquals("TATA POWER", sms.payee)
        assertEquals("434987612051", sms.referenceNumber)
        assertEquals("UPI", sms.mode)
    }

    @Test
    fun axisNeftSalaryCredit() {
        val sms = parse(
            "AX-AXISBK",
            "INR 82,000.00 credited to A/c no. XX7788 on 01-12-26 09:12:30 IST. Info- NEFT/AXISCN0123456789/ACME CORP. " +
                "Avl Bal- INR 1,04,310.55 - Axis Bank",
            received = at("2026-12-01", "09:12"),
        )!!
        assertEquals(FinanceTransactionType.INCOME, sms.type)
        assertEquals(8_200_000L, sms.amountMinor)
        assertEquals("NEFT", sms.mode)
        assertNull(sms.referenceNumber)
    }

    // ---- Kotak ----

    @Test
    fun kotakUpiDebitToVpa() {
        val sms = parse(
            "AD-KOTAKB-S",
            "Sent Rs.420.00 from Kotak Bank AC X5566 to swiggy@icici on 02-12-26.UPI Ref 434987612052. " +
                "Not you, https://kotak.com/KBANKT/Fraud",
            received = at("2026-12-02", "13:05"),
        )!!
        assertEquals("Kotak Bank", sms.bank.bankName)
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(42_000L, sms.amountMinor)
        assertEquals("5566", sms.accountLast4)
        assertEquals("swiggy@icici", sms.payee)
        assertEquals("swiggy@icici", sms.vpa)
        assertEquals("434987612052", sms.referenceNumber)
        assertEquals(LocalDate.of(2026, 12, 2), sms.transactionDate)
    }

    @Test
    fun kotakCredit() {
        val sms = parse(
            "VM-KOTAKB",
            "Received Rs.1,200.00 in your Kotak Bank AC X5566 from amit@okhdfcbank on 10-12-26.UPI Ref:434987612053.",
            received = at("2026-12-10"),
        )!!
        assertEquals(FinanceTransactionType.INCOME, sms.type)
        assertEquals(120_000L, sms.amountMinor)
        assertEquals("amit@okhdfcbank", sms.payee)
        assertEquals("434987612053", sms.referenceNumber)
    }

    // ---- What is skipped ----

    @Test
    fun skipsOtps() {
        assertNull(parse("VM-HDFCBK", "123456 is your OTP for txn of Rs.500.00 at AMAZON on HDFC Bank Card 1234. Valid for 5 mins."))
    }

    @Test
    fun skipsPaymentRequests() {
        assertNull(
            parse(
                "VM-HDFCBK",
                "Rahul has requested money from you on Google Pay. On approving, INR 500.00 will be debited from your HDFC Bank A/c XX4821",
            ),
        )
    }

    @Test
    fun skipsDeclinedAndFailedPayments() {
        assertNull(parse("AD-KOTAKB", "Txn of Rs.2000.00 on Kotak Bank Card X5566 at FLIPKART is declined due to insufficient balance"))
        assertNull(parse("JD-SBIUPI", "Your UPI txn of Rs.300 to zomato@hdfcbank has failed. Amount if debited will be refunded."))
    }

    @Test
    fun skipsBalanceOnlyAlerts() {
        assertNull(
            parse(
                "VM-HDFCBK",
                "Available Bal in HDFC Bank A/c XX4821 as on 17-DEC-26 is INR 25,431.20. Cheque clearing subject to realisation.",
            ),
        )
    }

    @Test
    fun skipsMessagesFromPeopleAndOtherBusinesses() {
        assertNull(parse("+919876543210", "Sent Rs.500 to you on GPay, check your HDFC Bank A/c XX4821"))
        assertNull(parse("VM-SWIGGY", "Your order of Rs.420 was paid successfully."))
    }

    @Test
    fun ignoresTheBalanceWhenItComesFirst() {
        val sms = parse("VM-HDFCBK", "Avl Bal Rs.12,000.00. Rs.500.00 debited from A/c XX4821 to VPA shop@ybl on 17-12-26")!!
        assertEquals(50_000L, sms.amountMinor)
        assertEquals("shop@ybl", sms.payee)
    }

    // ---- Dates, keys and mapping ----

    @Test
    fun usesTheWrittenDateWhenTheMessageArrivedLater() {
        val sms = parse(
            "VM-HDFCBK",
            "Sent Rs.100.00 From HDFC Bank A/C *4821 To CHAI POINT On 15/12/26 Ref 434987612054",
            received = at("2026-12-17", "08:30"),
        )!!
        assertEquals(LocalDate.of(2026, 12, 15), sms.transactionDate)
        assertEquals(at("2026-12-15", "08:30"), sms.epochMillis)
    }

    @Test
    fun theSameMessageAlwaysGetsTheSameKey() {
        val body = "Rs.500.00 debited from A/c XX4821 on 17-12-26 at CHAI POINT"
        val inbox = parse("VM-HDFCBK", body, received = at("2026-12-17", "10:00"))!!
        val live = parse("AD-HDFCBK-S", body, received = at("2026-12-17", "10:01"))!!
        assertEquals(inbox.dedupeKey, live.dedupeKey)
        val other = parse("VM-HDFCBK", body.replace("500", "501"))!!
        assertNotEquals(inbox.dedupeKey, other.dedupeKey)
    }

    @Test
    fun theBankReferenceIsTheKeyWhenThereIsOne() {
        val first = parse("VM-HDFCBK", "Sent Rs.10.00 From HDFC Bank A/C *4821 To A On 17/12/26 Ref 111122223333")!!
        val again = parse("VM-HDFCBK", "Sent Rs.10.00 From HDFC Bank A/C *4821 To A On 17/12/26 Ref 111122223333 Not You?")!!
        assertEquals("ref:EXPENSE:111122223333", first.dedupeKey)
        assertEquals(first.dedupeKey, again.dedupeKey)
    }

    @Test
    fun becomesAnSmsTransactionWithTheRawMessage() {
        val body = "Sent Rs.860.00 From HDFC Bank A/C *4821 To BIGBOWLCAFE On 17/12/26 Ref 434987612045"
        val transaction = parse("VM-HDFCBK", body)!!.toTransaction("tx-1")
        assertEquals("tx-1", transaction.id)
        assertEquals(FinanceTransactionSource.SMS, transaction.source)
        assertEquals("BIGBOWLCAFE", transaction.merchant)
        assertEquals("BIGBOWLCAFE", transaction.displayTitle)
        assertEquals(body, transaction.rawSms)
        assertEquals("VM-HDFCBK", transaction.smsSender)
        assertEquals("HDFC Bank", transaction.bankName)
        assertEquals("UPI", transaction.paymentMethod)
    }
}
