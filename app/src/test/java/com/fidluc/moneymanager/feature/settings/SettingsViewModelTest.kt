package com.fidluc.moneymanager.feature.settings

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.preferences.ThemeMode
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var accountRepository: AccountRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        appSettingsDataStore = AppSettingsDataStore(context)
        accountRepository = AccountRepository(accountDao)
        envelopeRepository = EnvelopeRepository(envelopeDao)

        viewModel = SettingsViewModel(
            appSettingsDataStore = appSettingsDataStore,
            database = db,
            accountRepository = accountRepository,
            envelopeRepository = envelopeRepository
        )
    }

    @After
    fun tearDownViewModel() {
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun displayPrefsState_defaultCurrencyMatchesLocale() = runTest {
        val state = DisplayPreferencesUiState()
        assertEquals(LocaleCurrencyHelper.getDefaultCurrencySymbol(), state.currencySymbol)
    }

    @Test
    fun archivedItemsState_usesImmutableLists() = runTest {
        val state = ArchivedItemsUiState()
        val accounts: ImmutableList<*> = state.archivedAccounts
        val envelopes: ImmutableList<*> = state.archivedEnvelopes
        assertEquals(0, accounts.size)
        assertEquals(0, envelopes.size)
    }

    @Test
    fun displayPrefsState_initialStateIsNotNull() = runTest {
        val state = viewModel.displayPrefsState.first()
        assertNotNull(state)
        assertNotNull(state.currencySymbol)
    }

    @Test
    fun securityPrefsState_initialStateIsNotNull() = runTest {
        val state = viewModel.securityPrefsState.first()
        assertNotNull(state)
    }

    @Test
    fun preferenceMutators_persistToDataStoreAndEmitMessages() = runTest {
        viewModel.setThemeMode(ThemeMode.DARK)
        viewModel.setFirstDayOfWeek(FirstDayOfWeek.SUNDAY)
        viewModel.setFiscalYearStartMonth(FiscalYearStartMonth.JANUARY)
        viewModel.setNumberScaleSystem(NumberScaleSystem.INTERNATIONAL)
        viewModel.setCurrencySymbol("$")
        viewModel.setDateFormat("yyyy-MM-dd")
        viewModel.toggleCompactCardNumbers(false)
        viewModel.toggleWrapListItemText(true)
        viewModel.setAutoLockTimeout(AutoLockTimeout.ONE_MINUTE)
        viewModel.setPrivacyMode(PrivacyScalerMode.SCALE_10X)
        viewModel.toggleStealthMode(false)
        viewModel.toggleNotifications(false)
        viewModel.toggleMilestoneCelebrations(false)

        withContext(Dispatchers.IO) {
            withTimeout(5_000L) {
                assertEquals(
                    ThemeMode.DARK,
                    appSettingsDataStore.themeModeFlow.first { it == ThemeMode.DARK })
                assertEquals(
                    FirstDayOfWeek.SUNDAY,
                    appSettingsDataStore.firstDayOfWeekFlow.first { it == FirstDayOfWeek.SUNDAY })
                assertEquals(
                    FiscalYearStartMonth.JANUARY,
                    appSettingsDataStore.fiscalYearStartMonthEnumFlow.first { it == FiscalYearStartMonth.JANUARY })
                assertEquals(
                    NumberScaleSystem.INTERNATIONAL,
                    appSettingsDataStore.numberScaleSystemFlow.first { it == NumberScaleSystem.INTERNATIONAL })
                assertEquals("$", appSettingsDataStore.currencySymbolFlow.first { it == "$" })
                assertEquals(
                    "yyyy-MM-dd",
                    appSettingsDataStore.dateFormatFlow.first { it == "yyyy-MM-dd" })
                assertFalse(appSettingsDataStore.compactCardNumbersFlow.first { !it })
                assertTrue(appSettingsDataStore.wrapListItemTextFlow.first { it })
                assertEquals(
                    AutoLockTimeout.ONE_MINUTE,
                    appSettingsDataStore.autoLockTimeoutFlow.first { it == AutoLockTimeout.ONE_MINUTE })
                assertEquals(
                    PrivacyScalerMode.SCALE_10X,
                    appSettingsDataStore.privacyModeFlow.first { it == PrivacyScalerMode.SCALE_10X })
                assertFalse(appSettingsDataStore.stealthModeEnabledFlow.first { !it })
                assertFalse(appSettingsDataStore.notificationsFlow.first { !it })
                assertFalse(appSettingsDataStore.milestoneCelebrationsEnabledFlow.first { !it })
            }
        }

        val firstMsg = viewModel.userMessage.first()
        assertTrue(firstMsg.contains("Dark"))
    }

    @Test
    fun optimizeDatabase_completesAndResetsBusyFlags() = runTest {
        viewModel.optimizeDatabase()
        viewModel.optimizeDatabase()

        withContext(Dispatchers.IO) {
            withTimeout(5_000L) {
                assertFalse(viewModel.isOptimizingDatabase.first { !it })
                assertFalse(viewModel.isDbMaintenanceBusy.first { !it })
            }
        }
        val msg = viewModel.userMessage.first()
        assertTrue(
            "Unexpected message: $msg",
            msg.contains("optimized", ignoreCase = true) || msg.contains(
                "failed",
                ignoreCase = true
            )
        )
    }
}
