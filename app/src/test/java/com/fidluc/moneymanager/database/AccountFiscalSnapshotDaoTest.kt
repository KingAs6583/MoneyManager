package com.fidluc.moneymanager.database

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.AccountFiscalSnapshotEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class AccountFiscalSnapshotDaoTest : BaseDatabaseTest() {

    private var accountId: Long = 0L

    @Before
    override fun setUp() {
        super.setUp()
        runBlocking {
            accountId = accountDao.insertAccount(
                AccountEntity(
                    name = "Primary Savings",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BANK,
                    currency = "USD"
                )
            )
        }
    }

    @Test
    fun insertAndGetSnapshot() = runBlocking {
        val snapshot = AccountFiscalSnapshotEntity(
            accountId = accountId,
            fiscalYear = "2024-2025",
            fyStartTimestamp = 1711929600000L,
            fyEndTimestamp = 1743465599000L,
            openingBalance = 1000.0,
            totalDebit = 500.0,
            totalCredit = 200.0,
            closingBalance = 1300.0,
            isClosed = true
        )

        accountFiscalSnapshotDao.insertSnapshot(snapshot)

        val retrieved = accountFiscalSnapshotDao.getSnapshot(accountId, "2024-2025")
        assertNotNull(retrieved)
        assertEquals("2024-2025", retrieved?.fiscalYear)
        assertEquals(1300.0, retrieved?.closingBalance ?: 0.0, 0.01)
    }

    @Test
    fun getLatestClosedSnapshot() = runBlocking {
        val oldSnapshot = AccountFiscalSnapshotEntity(
            accountId = accountId,
            fiscalYear = "2023-2024",
            fyStartTimestamp = 1680307200000L,
            fyEndTimestamp = 1711929599000L,
            closingBalance = 800.0,
            isClosed = true
        )
        val newSnapshot = AccountFiscalSnapshotEntity(
            accountId = accountId,
            fiscalYear = "2024-2025",
            fyStartTimestamp = 1711929600000L,
            fyEndTimestamp = 1743465599000L,
            closingBalance = 1500.0,
            isClosed = true
        )

        accountFiscalSnapshotDao.insertSnapshots(listOf(oldSnapshot, newSnapshot))

        val latest = accountFiscalSnapshotDao.getLatestClosedSnapshot(accountId)
        assertNotNull(latest)
        assertEquals("2024-2025", latest?.fiscalYear)
        assertEquals(1500.0, latest?.closingBalance ?: 0.0, 0.01)
    }

    @Test
    fun observeSnapshotsForAccount() = runBlocking {
        val snapshot = AccountFiscalSnapshotEntity(
            accountId = accountId,
            fiscalYear = "2024-2025",
            fyStartTimestamp = 1711929600000L,
            fyEndTimestamp = 1743465599000L,
            closingBalance = 1200.0
        )
        accountFiscalSnapshotDao.insertSnapshot(snapshot)

        val list = accountFiscalSnapshotDao.observeSnapshotsForAccount(accountId).first()
        assertEquals(1, list.size)
        assertEquals("2024-2025", list[0].fiscalYear)
    }

    @Test
    fun deleteSnapshotsByAccount() = runBlocking {
        val snapshot = AccountFiscalSnapshotEntity(
            accountId = accountId,
            fiscalYear = "2024-2025",
            fyStartTimestamp = 1711929600000L,
            fyEndTimestamp = 1743465599000L,
            closingBalance = 1200.0
        )
        accountFiscalSnapshotDao.insertSnapshot(snapshot)

        accountFiscalSnapshotDao.deleteSnapshotsByAccount(accountId)

        val retrieved = accountFiscalSnapshotDao.getSnapshot(accountId, "2024-2025")
        assertNull(retrieved)
    }
}
