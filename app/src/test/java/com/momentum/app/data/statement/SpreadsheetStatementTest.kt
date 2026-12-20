package com.momentum.app.data.statement

import com.momentum.app.domain.model.FinanceTransactionType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpreadsheetStatementTest {
    private fun text(value: String) = Cell.Text(value)
    private fun num(value: Double) = Cell.Num(value)
    private fun day(d: Int) = Cell.Date(LocalDate.of(2026, 12, d))
    private val blank = Cell.Blank

    /** Bank of India's layout: a preamble with merged-looking rows, then the statement. */
    private val boiRows: List<List<Cell>> = listOf(
        listOf(text("Bank of India")),
        listOf(text("Account Statement")),
        listOf(text("Account No : 310710110003107"), blank, blank, text("Name : KUNAL KUMAR")),
        listOf(blank),
        listOf(text("Sl No"), text("Txn Date"), text("Value Date"), text("Description"), text("Cheque No"), text("Withdrawal (Dr)"), text("Deposit (Cr)"), text("Balance")),
        listOf(num(1.0), day(1), day(1), text("Opening Balance"), blank, blank, blank, num(38290.5)),
        listOf(num(2.0), day(1), day(1), text("NEFT/AXISN12345678/ACME CORP"), blank, blank, num(82000.0), num(120290.5)),
        listOf(num(3.0), day(6), day(6), text("UPI/DR/434987612060/ZOMATO/HDFC/zomato@hdfcbank"), blank, num(610.0), blank, Cell.Formula("H7-F8", 119680.5)),
        // A text amount with Indian commas, as some exports keep it.
        listOf(num(4.0), day(17), day(17), text("UPI/DR/434987612045/BIGBOWLCAFE/UTIB/bigbowlcafe@okaxis"), blank, Cell.FormulaText("TEXT(860,\"#,##0.00\")", "860.00"), blank, text("1,18,820.50")),
        listOf(blank, blank, blank, text("Closing Balance"), blank, blank, blank, num(118820.5)),
    )

    private val boiCsv = """
        Bank of India
        Account No : 310710110003107
        Sl No,Txn Date,Value Date,Description,Cheque No,Withdrawal (Dr),Deposit (Cr),Balance
        2,01-12-2026,01-12-2026,NEFT/AXISN12345678/ACME CORP,,,"82,000.00","1,20,290.50"
        3,06-12-2026,06-12-2026,UPI/DR/434987612060/ZOMATO/HDFC/zomato@hdfcbank,,610.00,,"1,19,680.50"
        4,17-12-2026,17-12-2026,UPI/DR/434987612045/BIGBOWLCAFE/UTIB/bigbowlcafe@okaxis,,860.00,,"1,18,820.50"
    """.trimIndent()

    private fun checkBoi(statement: ParsedStatement) {
        assertEquals("Bank of India", statement.bankName)
        assertEquals("3107", statement.accountLast4)
        assertEquals(3, statement.rows.size)
        assertEquals(2, statement.skipped.size)
        val (salary, zomato, cafe) = statement.rows
        assertEquals(LocalDate.of(2026, 12, 1), salary.date)
        assertEquals(FinanceTransactionType.INCOME, salary.type)
        assertEquals(8_200_000L, salary.amountMinor)
        assertEquals(11_968_050L, zomato.balanceMinor) // the formula's cached value
        assertEquals("Zomato", zomato.details.title)
        assertEquals(86_000L, cafe.amountMinor)
        assertEquals(11_882_050L, cafe.balanceMinor)
        assertEquals("Bigbowlcafe", cafe.details.title)
        assertEquals(LocalDate.of(2026, 12, 17), cafe.date)
        // The same payments as in the bank's CSV, so importing both never doubles them.
        assertEquals(
            StatementParser.parse(boiCsv, "boi.csv").rows.map { it.dedupeKey },
            statement.rows.map { it.dedupeKey },
        )
    }

    @Test
    fun readsABankOfIndiaXlsx() {
        val contents = StatementFile.read(XlsxFixture.build(listOf("Statement" to boiRows)))
        assertEquals(StatementFileType.XLSX, contents.type)
        val statement = StatementParser.parse(contents, "BOI_Dec.xlsx")
        checkBoi(statement)
        assertEquals("Statement", statement.sheetName)
        assertEquals("BOI_Dec.xlsx", statement.source)
        assertTrue(statement.rows.last().line.contains("BIGBOWLCAFE"))
    }

    @Test
    fun readsABankOfIndiaXls() {
        val contents = StatementFile.read(XlsFixture.build("Statement", boiRows))
        assertEquals(StatementFileType.XLS, contents.type)
        checkBoi(StatementParser.parse(contents, "BOI_Dec.xls"))
    }

    @Test
    fun xlsReadsLabelsRkMulrkAndSplitSharedStrings() {
        val rows = listOf(
            listOf(text("Date"), text("Particulars"), text("Debit"), text("Credit"), text("Balance")),
            listOf(day(3), text("label:UPI/DR/434987612077/SWIGGY/ICIC/swiggy@icici"), num(250.0), num(0.0), num(9750.25)),
            listOf(day(4), text("A long narration that crosses into the CONTINUE record of the table"), num(99.5), blank, num(9650.75)),
        )
        val contents = StatementFile.read(XlsFixture.build("Sheet1", rows, splitSstAfterBytes = 30))
        val table = contents.tables.single()
        assertEquals("A long narration that crosses into the CONTINUE record of the table", table.rows[2][1])
        assertEquals("250", table.rows[1][2]) // from a MULRK
        assertEquals("9750.25", table.rows[1][4]) // an RK times 100
        assertEquals("03/12/2026", table.rows[1][0]) // a date-formatted NUMBER
        val statement = StatementParser.parse(contents, "x.xls")
        assertEquals(listOf(25_000L, 9_950L), statement.rows.map { it.amountMinor })
        assertEquals("Swiggy", statement.rows[0].details.title)
    }

    @Test
    fun debitCreditVariantOnTheSecondSheet() {
        val summary = listOf(listOf(text("Summary")), listOf(text("Total spent"), num(1500.0)))
        val statement = listOf(
            listOf(text("HDFC BANK Ltd.")),
            listOf(text("Date"), text("Narration"), text("Chq./Ref.No."), text("Value Dt"), text("Withdrawal Amt."), text("Deposit Amt."), text("Closing Balance")),
            listOf(day(5), text("POS 4XXXXX1234 DMART AVENUE"), text("000012"), day(5), num(2860.0), blank, num(95000.0)),
            listOf(day(6), text("NEFT-AXISN99887766-ACME CORP"), text("AXISN99887766"), day(6), blank, num(1000.0), num(96000.0)),
        )
        val contents = StatementFile.read(XlsxFixture.build(listOf("Summary" to summary, "Transactions" to statement, "Copy" to statement)))
        val parsed = StatementParser.parse(contents, "hdfc.xlsx")
        assertEquals("Transactions", parsed.sheetName)
        assertEquals(listOf("Copy"), parsed.otherStatementSheets)
        assertEquals("hdfc.xlsx · Transactions", parsed.source)
        assertEquals("HDFC Bank", parsed.bankName)
        assertEquals(listOf(FinanceTransactionType.EXPENSE, FinanceTransactionType.INCOME), parsed.rows.map { it.type })
        assertEquals("Dmart Avenue", parsed.rows[0].details.title)
    }

    @Test
    fun dateSerialsWithoutADateFormatAndThe1904System() {
        // A date column Excel saved as plain numbers.
        val rows = listOf(
            listOf(text("Txn Date"), text("Description"), text("Debit"), text("Credit")),
            listOf(num(serial(LocalDate.of(2026, 12, 17))), text("UPI/DR/434987612045/BIGBOWLCAFE/UTIB/x@okaxis"), num(860.0), blank),
        )
        val parsed = StatementParser.parse(StatementFile.read(XlsxFixture.build(listOf("S" to rows))), "s.xlsx")
        assertEquals(LocalDate.of(2026, 12, 17), parsed.rows.single().date)

        val mac = listOf(
            listOf(text("Txn Date"), text("Description"), text("Debit"), text("Credit")),
            listOf(day(17), text("UPI/DR/434987612045/BIGBOWLCAFE/UTIB/x@okaxis"), num(860.0), blank),
        )
        val parsed1904 = StatementParser.parse(StatementFile.read(XlsxFixture.build(listOf("S" to mac), date1904 = true)), "m.xlsx")
        assertEquals(LocalDate.of(2026, 12, 17), parsed1904.rows.single().date)
    }

    @Test
    fun readsAnHtmlTableSavedAsXls() {
        val html = """
            <html><body><table>
            <tr><td colspan="4">Bank of India &amp; Account No : 310710110003107</td></tr>
            <tr><th>Txn Date</th><th>Description</th><th>Withdrawal (Dr)</th><th>Deposit (Cr)</th><th>Balance</th></tr>
            <tr><td>17-12-2026</td><td>UPI/DR/434987612045/BIGBOWLCAFE/UTIB/bigbowlcafe@okaxis</td><td>860.00</td><td>&nbsp;</td><td>1,18,820.50</td></tr>
            </table></body></html>
        """.trimIndent()
        val contents = StatementFile.read(html.toByteArray())
        assertEquals(StatementFileType.XLS, contents.type)
        val parsed = StatementParser.parse(contents, "statement.xls")
        assertEquals("Bank of India", parsed.bankName)
        assertEquals("3107", parsed.accountLast4)
        assertEquals(86_000L, parsed.rows.single().amountMinor)
        assertNull(parsed.sheetName)
    }

    @Test
    fun csvIsStillCsv() {
        val contents = StatementFile.read(boiCsv.toByteArray())
        assertEquals(StatementFileType.CSV, contents.type)
        assertEquals(3, StatementParser.parse(contents, "boi.csv").rows.size)
    }

    @Test(expected = StatementFormatException::class)
    fun aWorkbookWithoutAStatementIsRefused() {
        StatementParser.parse(StatementFile.read(XlsxFixture.build(listOf("Notes" to listOf(listOf(text("Hello")))))), "notes.xlsx")
    }

    @Test(expected = StatementFormatException::class)
    fun aDamagedXlsIsRefusedNotCrashed() {
        val bytes = XlsFixture.build("Sheet1", boiRows)
        StatementFile.read(bytes.copyOf(700))
    }
}
