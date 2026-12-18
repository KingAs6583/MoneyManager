package com.fidluc.moneymanager.feature.ledger

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.RecurringTransactionRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarScreenComposeTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var viewModel: CalendarViewModel

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        viewModel = CalendarViewModel(
            initialYearMonthMillis = System.currentTimeMillis(),
            transactionRepository = TransactionRepository(
                ledgerDao,
                accountDao,
                investmentTradeDao,
                investmentDao,
                ledgerAnalyticsDao = ledgerAnalyticsDao
            ),
            accountRepository = AccountRepository(accountDao),
            recurringTransactionRepository = RecurringTransactionRepository(recurringTransactionDao),
            debtLoanRepository = DebtLoanRepository(debtLoanDao, accountDao, ledgerDao),
            appSettingsDataStore = AppSettingsDataStore(context)
        )
    }

    @After
    fun tearDownVm() {
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun calendarScreen_rendersFilterChipsAndOpensDayDetailSheet() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                CalendarScreen(
                    viewModel = viewModel,
                    onNavigateBack = {},
                    onAddTransaction = {},
                    onTransactionClick = {},
                    onRecurringClick = {},
                    onDueEventClick = {}
                )
            }
        }

        composeTestRule.onNodeWithText("All").assertIsDisplayed()
        composeTestRule.onNodeWithText("Transactions").assertIsDisplayed()
        composeTestRule.onNodeWithText("Recurring").assertIsDisplayed()
        composeTestRule.onNodeWithText("Due Dates").assertIsDisplayed()

        composeTestRule.onNodeWithText("All").performClick()

        val targetDay = "15"
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeTestRule.onNodeWithText(targetDay).assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText(targetDay).performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Add").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }
}
