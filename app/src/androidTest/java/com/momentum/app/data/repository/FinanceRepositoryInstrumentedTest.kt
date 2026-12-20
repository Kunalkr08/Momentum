package com.momentum.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.momentum.app.data.local.MomentumDatabase
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinanceRepositoryInstrumentedTest {
    private lateinit var database: MomentumDatabase
    private lateinit var repository: FinanceRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MomentumDatabase::class.java).build()
        repository = FinanceRepositoryImpl(database.financeDao(), SyncScheduler(context))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun transactionAndBudgetPersistAndCustomCategoryDeletionKeepsTransactionHistory() = runBlocking {
        val now = System.currentTimeMillis()
        val category = FinanceCategory(
            id = "food",
            name = "Food & Dining",
            iconName = "restaurant",
            colorHex = "#35A66A",
            sortOrder = 0,
            isCustom = true,
        )
        repository.saveCategory(category)
        val transaction = FinanceTransaction(
            id = "coffee",
            amountMinor = 42_000,
            type = FinanceTransactionType.EXPENSE,
            categoryId = category.id,
            merchant = "  Third Wave Coffee  ",
            dateTimeEpochMillis = now,
            paymentMethod = "UPI",
            isRecurring = false,
            note = "Breakfast",
        )
        repository.saveTransaction(transaction)
        repository.saveBudget(
            FinanceBudget(
                id = "food-budget",
                categoryId = category.id,
                monthKey = "2026-12",
                limitMinor = 500_000,
            ),
        )

        assertEquals(
            transaction.copy(merchant = "Third Wave Coffee"),
            repository.observeTransactions(now - 1, now + 1).first().single(),
        )
        assertEquals(500_000L, repository.observeBudgets("2026-12").first().single().limitMinor)

        repository.deleteCategory(category.id)

        assertNull(repository.getTransaction(transaction.id)?.categoryId)
        assertEquals(emptyList<FinanceBudget>(), repository.observeBudgets("2026-12").first())
    }

    @Test
    fun saveTransactionRejectsNonPositiveAmountsAndMismatchedCategoryTypes() = runBlocking {
        repository.saveCategory(
            FinanceCategory(
                id = "salary",
                name = "Salary",
                iconName = "payments",
                colorHex = "#35A66A",
                sortOrder = 0,
                transactionType = FinanceTransactionType.INCOME,
                isCustom = false,
            ),
        )
        val now = System.currentTimeMillis()
        val invalidAmount = validTransaction(now).copy(amountMinor = 0)
        try {
            repository.saveTransaction(invalidAmount)
            fail("Expected amount validation to fail.")
        } catch (_: IllegalArgumentException) {
            assertEquals(null, repository.getTransaction(invalidAmount.id))
        }

        val mismatch = validTransaction(now).copy(categoryId = "salary")
        try {
            repository.saveTransaction(mismatch)
            fail("Expected transaction/category type validation to fail.")
        } catch (_: IllegalArgumentException) {
            assertEquals(null, repository.getTransaction(mismatch.id))
        }
    }

    private fun validTransaction(now: Long) = FinanceTransaction(
        id = "invalid",
        amountMinor = 1,
        type = FinanceTransactionType.EXPENSE,
        categoryId = null,
        merchant = "Test",
        dateTimeEpochMillis = now,
        paymentMethod = "Cash",
        isRecurring = false,
        note = "",
    )
}
