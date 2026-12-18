package com.momentum.app.data.sms

import com.momentum.app.domain.model.FinanceTransactionType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Bank of India messages in the shapes BOI sends (sender BOIIND, BOIUPI, BOISMS). */
class BankOfIndiaSmsTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun at(date: String, time: String = "13:42"): Long =
        LocalDateTime.parse("${date}T$time").atZone(zone).toInstant().toEpochMilli()

    private fun parse(sender: String, body: String, received: Long = at("2026-12-17")) =
        BankSmsParser.parse(sender, body, received, zone)

    @Test
    fun recognisesBoiSenders() {
        assertEquals("Bank of India", BankSenders.match("VM-BOIIND-S")?.bankName)
        assertEquals("Bank of India", BankSenders.match("JD-BOIUPI")?.bankName)
        assertEquals("Bank of India", BankSenders.match("AD-BOISMS-T")?.bankName)
    }

    @Test
    fun upiDebitCreditedToPayeeViaUpi() {
        val sms = parse(
            "VM-BOIUPI-S",
            "Rs.250.00 debited A/cXX1234 and credited to ZOMATO via UPI Ref No 434987612060 on 17Dec26. " +
                "Call 18001031906, if not done by you. -Bank of India",
        )!!
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(25_000L, sms.amountMinor)
        assertEquals("1234", sms.accountLast4)
        assertEquals("ZOMATO", sms.payee)
        assertEquals("434987612060", sms.referenceNumber)
        assertEquals("UPI", sms.mode)
        assertEquals(LocalDate.of(2026, 12, 17), sms.transactionDate)
    }

    @Test
    fun upiCreditDoesNotMistakeTheChannelForThePayer() {
        val sms = parse(
            "VM-BOIIND",
            "BOI - Rs.1200.00 Credited to your Ac XX1234 on 10-12-26 by UPI ref No.434987612061.Avl Bal 25,430.50",
            received = at("2026-12-10"),
        )!!
        assertEquals(FinanceTransactionType.INCOME, sms.type)
        assertEquals(120_000L, sms.amountMinor)
        assertEquals("1234", sms.accountLast4)
        assertNull(sms.payee)
        assertEquals("434987612061", sms.referenceNumber)
        assertEquals("Received via UPI", sms.toTransaction("id").merchant)
    }

    @Test
    fun atmWithdrawal() {
        val sms = parse(
            "AD-BOIIND",
            "Rs.2000.00 withdrawn at ATM S1ANBI12 from A/cXX1234 on 12-12-26 13:05. Avl Bal Rs.18,430.50 -Bank of India",
            received = at("2026-12-12", "13:05"),
        )!!
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(200_000L, sms.amountMinor)
        assertEquals("ATM", sms.mode)
        assertEquals("1234", sms.accountLast4)
    }

    @Test
    fun posCardSpend() {
        val sms = parse(
            "VM-BOIIND",
            "Your A/c XX1234 debited Rs.1,540.00 on 07-12-26 for POS txn at DMART. Avl Bal Rs.16,890.50 -BOI",
            received = at("2026-12-07"),
        )!!
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(154_000L, sms.amountMinor)
        assertEquals("DMART", sms.payee)
        assertEquals("Card", sms.mode)
    }

    @Test
    fun neftSalaryCreditWithAlphanumericReference() {
        val sms = parse(
            "VM-BOIIND",
            "Your A/c XX1234 credited with Rs.82,000.00 on 01-12-26 by NEFT from ACME CORP. Ref no AXISN12345678. " +
                "Avl Bal Rs.98,890.50 -Bank of India",
            received = at("2026-12-01", "09:12"),
        )!!
        assertEquals(FinanceTransactionType.INCOME, sms.type)
        assertEquals(8_200_000L, sms.amountMinor)
        assertEquals("ACME CORP", sms.payee)
        assertEquals("AXISN12345678", sms.referenceNumber)
        assertEquals("NEFT", sms.mode)
    }

    @Test
    fun impsCreditStopsThePayerNameBeforeTheSignature() {
        val sms = parse(
            "VM-BOIIND",
            "Your A/c XX1234 credited Rs.6,000.00 on 15-12-26 by IMPS Ref no 434987612062 from PIXEL STUDIO -BOI",
            received = at("2026-12-15"),
        )!!
        assertEquals(FinanceTransactionType.INCOME, sms.type)
        assertEquals(600_000L, sms.amountMinor)
        assertEquals("PIXEL STUDIO", sms.payee)
        assertEquals("434987612062", sms.referenceNumber)
        assertEquals("IMPS", sms.mode)
    }

    @Test
    fun plainDebitWithReference() {
        val sms = parse(
            "VM-BOIIND",
            "Your A/c XX1234 debited Rs.699.00 on 04-12-26 Ref no 434987612063 -Bank of India",
            received = at("2026-12-04"),
        )!!
        assertEquals(FinanceTransactionType.EXPENSE, sms.type)
        assertEquals(69_900L, sms.amountMinor)
        assertEquals("434987612063", sms.referenceNumber)
        assertEquals(LocalDate.of(2026, 12, 4), sms.transactionDate)
    }

    @Test
    fun skipsBoiOtpAndBalanceMessages() {
        assertNull(parse("VM-BOIIND", "OTP for your BOI txn of Rs.500.00 is 482913. Do not share it with anyone."))
        assertNull(parse("VM-BOIIND", "Avl Bal in your A/c XX1234 is Rs.25,430.50 as on 17-12-26 -Bank of India"))
    }

    @Test
    fun theSameSmsGetsTheSameIdOnEveryPhone() {
        val body = "Rs.250.00 debited A/cXX1234 and credited to ZOMATO via UPI Ref No 434987612060 on 17Dec26. -Bank of India"
        val onePhone = parse("VM-BOIUPI-S", body)!!.toTransaction()
        val otherPhone = parse("JD-BOIUPI-T", body, received = at("2026-12-17", "13:44"))!!.toTransaction()
        assertEquals(onePhone.dedupeKey, otherPhone.dedupeKey)
        assertEquals(onePhone.id, otherPhone.id)
    }
}
