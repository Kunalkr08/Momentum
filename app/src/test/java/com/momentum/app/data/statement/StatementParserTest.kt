package com.momentum.app.data.statement

import com.momentum.app.domain.model.FinanceTransactionSource
import com.momentum.app.domain.model.FinanceTransactionType
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementParserTest {
    private val boi = """
        Bank of India
        Account Statement
        Account No : 310710110003107,Name : KUNAL KUMAR
        Statement Period : 01-12-2026 to 18-12-2026
        ,
        Sl No,Txn Date,Value Date,Description,Cheque No,Withdrawal (Dr),Deposit (Cr),Balance
        1,01-12-2026,01-12-2026,Opening Balance,,,,"38,290.50"
        2,01-12-2026,01-12-2026,NEFT/AXISN12345678/ACME CORP,,,"82,000.00","1,20,290.50"
        3,01-12-2026,01-12-2026,UPI/DR/434987612001/MR SHARMA/SBIN/sharma.rent@oksbi,,"18,000.00",,"1,02,290.50"
        4,06-12-2026,06-12-2026,UPI/DR/434987612060/ZOMATO/HDFC/zomato@hdfcbank,,610.00,,"1,01,680.50"
        5,10-12-2026,10-12-2026,UPI/CR/434987612083/AMIT KUMAR/SBIN/amitk@oksbi,,,"1,200.00","1,02,880.50"
        6,12-12-2026,12-12-2026,ATM WDL/S1ANBI12/NEW DELHI,,"2,000.00",,"1,00,880.50"
        7,15-12-2026,15-12-2026,IMPS/P2A/434987612062/PIXEL STUDIO,,,"6,000.00","1,06,880.50"
        8,17-12-2026,17-12-2026,UPI/DR/434987612045/BIGBOWLCAFE/UTIB/bigbowlcafe@okaxis,,860.00,,"1,06,020.50"
        ,,,Closing Balance,,,,"1,06,020.50"
    """.trimIndent()

    @Test
    fun readsABankOfIndiaStatement() {
        val statement = StatementParser.parse(boi, "BOI_Statement_Dec2026.csv")
        assertEquals("Bank of India", statement.bankName)
        assertEquals("3107", statement.accountLast4)
        assertEquals("Bank of India", statement.profileName)
        assertEquals(7, statement.rows.size)
        assertEquals(2, statement.skipped.size)
        assertEquals(LocalDate.of(2026, 12, 1), statement.firstDate)
        assertEquals(LocalDate.of(2026, 12, 17), statement.lastDate)

        val salary = statement.rows[0]
        assertEquals(FinanceTransactionType.INCOME, salary.type)
        assertEquals(8_200_000L, salary.amountMinor)
        assertEquals(12_029_050L, salary.balanceMinor)
        assertEquals("Acme Corp", salary.details.title)
        assertEquals("NEFT", salary.details.mode)
        assertEquals("AXISN12345678", salary.details.reference)

        val cafe = statement.rows.last()
        assertEquals(FinanceTransactionType.EXPENSE, cafe.type)
        assertEquals(86_000L, cafe.amountMinor)
        assertEquals("Bigbowlcafe", cafe.details.title)
        assertEquals("UPI", cafe.details.mode)
        assertEquals("434987612045", cafe.details.reference)
        assertEquals("bigbowlcafe@okaxis", cafe.details.vpa)
        assertEquals("ref:EXPENSE:434987612045", cafe.dedupeKey)
        assertEquals(9, cafe.rowNumber - 5)
        assertTrue(cafe.line.contains("BIGBOWLCAFE"))

        assertEquals("ATM withdrawal", statement.rows.first { it.details.mode == "ATM" }.details.title)
        assertEquals("Amit Kumar", statement.rows.first { it.type == FinanceTransactionType.INCOME && it.details.mode == "UPI" }.details.title)
    }

    @Test
    fun becomesAnImportedTransactionKeepingTheStatementLine() {
        val statement = StatementParser.parse(boi, "BOI_Statement_Dec2026.csv")
        val row = statement.rows.last()
        val zone = ZoneId.of("Asia/Kolkata")
        val renamed = row.toTransaction(statement, title = "Lunch with team", zone = zone)
        assertEquals(FinanceTransactionSource.CSV_IMPORT, renamed.source)
        assertEquals("Bigbowlcafe", renamed.merchant)
        assertEquals("Lunch with team", renamed.customTitle)
        assertEquals("Lunch with team", renamed.displayTitle)
        assertEquals("BOI_Statement_Dec2026.csv", renamed.statementFile)
        assertEquals(row.rowNumber, renamed.statementRowNumber)
        assertEquals(10_602_050L, renamed.balanceAfterMinor)
        assertEquals("Bank of India", renamed.bankName)
        assertEquals(LocalDate.of(2026, 12, 17), java.time.Instant.ofEpochMilli(renamed.dateTimeEpochMillis).atZone(zone).toLocalDate())
        assertNull(row.toTransaction(statement, zone = zone).customTitle)
    }

    @Test
    fun theSameLineGetsTheSameKeyAndIdInAnOverlappingStatement() {
        val december = StatementParser.parse(boi, "dec.csv")
        val overlap = """
            Txn Date,Description,Debit,Credit,Balance
            17/12/26,UPI/DR/434987612045/BIGBOWLCAFE/UTIB/bigbowlcafe@okaxis,860.00,,106020.50
            18/12/26,UPI/DR/434987612099/UBER INDIA/UTIB/uber@axisbank,238.00,,105782.50
        """.trimIndent()
        val later = StatementParser.parse(overlap, "later.csv")
        assertEquals(december.rows.last().dedupeKey, later.rows.first().dedupeKey)
        assertEquals(december.rows.last().id, later.rows.first().id)
        assertEquals(LocalDate.of(2026, 12, 17), later.rows.first().date)
    }

    @Test
    fun rowsWithoutAReferenceAreKeyedByTheirContent() {
        val csv = """
            Date,Narration,Withdrawal Amt.,Deposit Amt.,Closing Balance
            05-Dec-2026,POS 4XXXXX1234 DMART AVENUE,"2,860.00",,"95,000.00"
            05-Dec-2026,CHRG SMS ALERT,15.00,,"94,985.00"
            05-Dec-2026,CHRG SMS ALERT,15.00,,"94,970.00"
        """.trimIndent()
        val statement = StatementParser.parse(csv, "hdfc.csv")
        assertEquals(3, statement.rows.size)
        assertEquals("Dmart Avenue", statement.rows[0].details.title)
        assertEquals("Card", statement.rows[0].details.mode)
        assertEquals("Bank charges", statement.rows[1].details.title)
        assertTrue(statement.rows.all { it.dedupeKey.startsWith("csv:") })
        assertNotEquals(statement.rows[1].dedupeKey, statement.rows[2].dedupeKey)
        assertEquals(StatementParser.parse(csv, "again.csv").rows.map { it.dedupeKey }, statement.rows.map { it.dedupeKey })
    }

    @Test
    fun oneAmountColumnWithDrCrMarker() {
        val csv = """
            Transaction Date;Particulars;Amount;Dr/Cr;Balance
            15/12/2026;UPI-ZOMATO-zomato@hdfcbank-HDFC0000001-434987612060-PAYMENT;610.00;DR;1000.00
            16/12/2026;NEFT-AXISN99887766-ACME CORP;82000.00;CR;83000.00
        """.trimIndent()
        val statement = StatementParser.parse(csv, "statement.csv")
        assertEquals(2, statement.rows.size)
        assertEquals(FinanceTransactionType.EXPENSE, statement.rows[0].type)
        assertEquals(61_000L, statement.rows[0].amountMinor)
        assertEquals("Zomato", statement.rows[0].details.title)
        assertEquals("434987612060", statement.rows[0].details.reference)
        assertEquals(FinanceTransactionType.INCOME, statement.rows[1].type)
        assertNull(statement.bankName)
    }

    @Test
    fun aMappingChosenByTheUserWins() {
        val csv = """
            When,What,Out,In
            01/12/2026,Rent,18000,
            02/12/2026,Refund,,500
        """.trimIndent()
        val mapping = ColumnMapping(date = 0, narration = 1, debit = 2, credit = 3)
        val statement = StatementParser.parse(csv, "custom.csv", mapping)
        assertEquals(2, statement.rows.size)
        assertEquals(1_800_000L, statement.rows[0].amountMinor)
        assertNull(statement.profileName)
        assertEquals(mapping, StatementImporter.decodeMapping(StatementImporter.encodeMapping(mapping)))
    }

    @Test(expected = StatementFormatException::class)
    fun aFileWithoutAmountsIsRefused() {
        StatementParser.parse("Name,Phone\nAmit,98765\n", "contacts.csv")
    }

    @Test
    fun parsesIndianDatesAndAmounts() {
        assertEquals(LocalDate.of(2026, 12, 17), StatementParser.parseDate("17/12/2026"))
        assertEquals(LocalDate.of(2026, 12, 17), StatementParser.parseDate("17-12-2026"))
        assertEquals(LocalDate.of(2026, 12, 17), StatementParser.parseDate("17-Dec-2026"))
        assertEquals(LocalDate.of(2026, 12, 17), StatementParser.parseDate("17/12/26"))
        assertEquals(LocalDate.of(2026, 12, 17), StatementParser.parseDate("17 Dec 2026"))
        assertEquals(LocalDate.of(2026, 12, 17), StatementParser.parseDate("17-12-2026 13:42:10"))
        assertNull(StatementParser.parseDate("Total"))
        assertEquals(15_400_050L, StatementParser.parseAmountMinor("1,54,000.50"))
        assertEquals(86_000L, StatementParser.parseAmountMinor("₹ 860"))
        assertEquals(-86_000L, StatementParser.parseAmountMinor("-860.00"))
        assertNull(StatementParser.parseAmountMinor(""))
        assertNull(StatementParser.parseAmountMinor("-"))
    }

    @Test
    fun readsQuotedCsvCells() {
        val table = CsvTable.read("\uFEFFa,\"b, with comma\",\"say \"\"hi\"\"\"\r\nc,d,e\r\n")
        assertEquals(listOf("a", "b, with comma", "say \"hi\""), table.rows[0])
        assertEquals(listOf("c", "d", "e"), table.rows[1])
    }

    @Test
    fun cleansNarrationsIntoTitles() {
        assertEquals("Bigbowlcafe", Narration.read("UPI/DR/434987612045/BIGBOWLCAFE/UTIB/x@okaxis").title)
        assertEquals("Pixel Studio", Narration.read("IMPS/P2A/434987612062/PIXEL STUDIO").title)
        assertEquals("Interest", Narration.read("Int.Pd:31-12-2026").title)
        assertEquals("swiggy", Narration.read("UPI/DR/434987612077/1234567/UTIB/swiggy@icici").title)
        assertEquals("Auto-debit", Narration.read("ACH/AIRTEL/ACH12345").mode)
    }
}
