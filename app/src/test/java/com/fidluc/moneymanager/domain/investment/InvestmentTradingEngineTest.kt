package com.fidluc.moneymanager.domain.investment

import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class InvestmentTradingEngineTest : BaseDatabaseTest() {

    @Test
    fun systemTradingAccounts_namingGenerators() {
        assertEquals("Portfolio: AAPL", SystemTradingAccounts.holdingAccountName("AAPL"))
        assertEquals("Trading Asset: TSLA", SystemTradingAccounts.swingAssetAccountName("TSLA"))
    }

    @Test
    fun systemTradingAccounts_getOrCreateAccount() = runBlocking {
        val accountId = SystemTradingAccounts.getOrCreateAccount(
            accDao = accountDao,
            name = SystemTradingAccounts.REALIZED_CAPITAL_GAIN,
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )

        assertNotNull(accountId)
        val fetched = accountDao.getAccountById(accountId)
        assertEquals(SystemTradingAccounts.REALIZED_CAPITAL_GAIN, fetched?.name)

        val secondFetchId = SystemTradingAccounts.getOrCreateAccount(
            accDao = accountDao,
            name = SystemTradingAccounts.REALIZED_CAPITAL_GAIN,
            type = AccountType.INCOME,
            subType = AccountSubType.INCOME_CATEGORY
        )
        assertEquals(accountId, secondFetchId)
    }

    @Test
    fun investmentTradingEngine_initialization() {
        val engine = InvestmentTradingEngine(
            investmentDao = investmentDao,
            investmentTradeDao = investmentTradeDao,
            ledgerDao = ledgerDao,
            accountDao = accountDao
        )

        assertNotNull(engine)
    }
}
