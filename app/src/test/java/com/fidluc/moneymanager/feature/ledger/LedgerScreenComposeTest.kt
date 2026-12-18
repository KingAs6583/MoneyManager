package com.fidluc.moneymanager.feature.ledger

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerScreenComposeTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var viewModel: LedgerViewModel

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val accountRepo = AccountRepository(accountDao)
        val txRepo = TransactionRepository(
            ledgerDao,
            accountDao,
            investmentTradeDao,
            investmentDao,
            ledgerAnalyticsDao = ledgerAnalyticsDao
        )

        runBlocking {
            val bankId = accountRepo.createAccount("HDFC", AccountType.ASSET, AccountSubType.BANK)
            val foodId = accountRepo.createAccount(
                "Food",
                AccountType.EXPENSE,
                AccountSubType.EXPENSE_CATEGORY
            )
            txRepo.recordExpense(
                amount = 250.0,
                fromAccountId = bankId,
                categoryAccountId = foodId,
                envelopeId = null,
                description = "Espresso Coffee",
                timestamp = System.currentTimeMillis()
            )
        }

        viewModel = LedgerViewModel(
            transactionRepository = txRepo,
            accountRepository = accountRepo,
            appSettingsDataStore = AppSettingsDataStore(context)
        )
    }

    @After
    fun tearDownVm() {
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun ledgerScreen_rendersTransactionAndSupportsLongPressMultiSelect() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                LedgerScreen(
                    viewModel = viewModel,
                    onNavigateToAddTransaction = { _, _ -> }
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Espresso Coffee").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithText("Transactions").assertIsDisplayed()
        composeTestRule.onNodeWithText("Espresso Coffee").performTouchInput { longClick() }

        composeTestRule.onNodeWithText("1 selected").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Exit selection").performClick()
        composeTestRule.onNodeWithText("Transactions").assertIsDisplayed()
    }
}
