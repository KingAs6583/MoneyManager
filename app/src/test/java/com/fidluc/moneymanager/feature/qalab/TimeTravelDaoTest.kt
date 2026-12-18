package com.fidluc.moneymanager.feature.qalab

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.data.database.entity.RecurringTransactionEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class TimeTravelDaoTest : BaseDatabaseTest() {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Test
    fun shiftActiveDueDatesBack_onlyShiftsActiveRecurringRules() = runTest(testDispatcher) {
        val bankId = accountDao.insertAccount(
            AccountEntity(name = "Bank", type = AccountType.ASSET, subType = AccountSubType.BANK)
        )
        val expId = accountDao.insertAccount(
            AccountEntity(
                name = "Rent",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        )
        val baseTime = 1_700_000_000_000L
        val shiftMs = TimeUnit.DAYS.toMillis(31)

        val activeId = recurringTransactionDao.insertRecurring(
            RecurringTransactionEntity(
                title = "Active Rent",
                amount = 10000.0,
                fromAccountId = bankId,
                toAccountId = expId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = baseTime,
                isActive = true
            )
        )
        val pausedId = recurringTransactionDao.insertRecurring(
            RecurringTransactionEntity(
                title = "Paused Sub",
                amount = 500.0,
                fromAccountId = bankId,
                toAccountId = expId,
                frequency = RecurrenceFrequency.MONTHLY,
                nextDueDate = baseTime,
                isActive = false
            )
        )

        val shiftedCount = recurringTransactionDao.shiftActiveDueDatesBack(shiftMs)
        assertEquals(1, shiftedCount)

        val all = recurringTransactionDao.getAllRecurring()
        assertEquals(baseTime - shiftMs, all.first { it.id == activeId }.nextDueDate)
        assertEquals(baseTime, all.first { it.id == pausedId }.nextDueDate)
    }

    @Test
    fun shiftPendingDepreciationDatesBack_onlyShiftsUnexecutedSchedules() =
        runTest(testDispatcher) {
            val assetAccId = accountDao.insertAccount(
                AccountEntity(
                    name = "Laptop",
                    type = AccountType.ASSET,
                    subType = AccountSubType.PHYSICAL_ASSET
                )
            )
            val assetId = assetDao.insertAsset(
                AssetHoldingEntity(
                    accountId = assetAccId,
                    assetName = "MacBook",
                    category = AssetCategory.ELECTRONICS,
                    purchaseDate = 1_700_000_000_000L,
                    purchaseCost = 100_000.0,
                    usefulLifeMonths = 36,
                    depreciationMethod = DepreciationMethod.STRAIGHT_LINE
                )
            )
            val baseTime = 1_700_000_000_000L
            val shiftMs = TimeUnit.DAYS.toMillis(31)

            assetDao.insertSchedules(
                listOf(
                    DepreciationScheduleEntity(
                        assetId = assetId,
                        periodIndex = 1,
                        periodTimestamp = baseTime,
                        depreciationAmount = 2000.0,
                        accumulatedDepreciation = 2000.0,
                        bookValue = 98000.0,
                        isExecuted = true
                    ),
                    DepreciationScheduleEntity(
                        assetId = assetId,
                        periodIndex = 2,
                        periodTimestamp = baseTime + shiftMs,
                        depreciationAmount = 2000.0,
                        accumulatedDepreciation = 4000.0,
                        bookValue = 96000.0,
                        isExecuted = false
                    )
                )
            )

            val shiftedCount = assetDao.shiftPendingDepreciationDatesBack(shiftMs)
            assertEquals(1, shiftedCount)

            val pending = assetDao.observePendingSchedules(baseTime).first()
            assertEquals(1, pending.size)
            assertEquals(2, pending.first().periodIndex)
            assertEquals(baseTime, pending.first().periodTimestamp)
        }
}
