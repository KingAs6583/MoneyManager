package com.fidluc.moneymanager.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.preferences.AutoLockTimeout
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.preferences.ThemeMode
import com.fidluc.moneymanager.core.utils.FiscalYearStartMonth
import com.fidluc.moneymanager.core.utils.LocaleCurrencyHelper
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.EnvelopeEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.testutil.CancellingContentProvider
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var appConfigDataStore: AppConfigDataStore
    private lateinit var accountRepository: AccountRepository
    private lateinit var envelopeRepository: EnvelopeRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        appSettingsDataStore = AppSettingsDataStore(context)
        appConfigDataStore = AppConfigDataStore(context)
        runBlocking {
            appSettingsDataStore.clear()
        }
        accountRepository = AccountRepository(accountDao)
        envelopeRepository = EnvelopeRepository(envelopeDao)

        viewModel = SettingsViewModel(
            appSettingsDataStore = appSettingsDataStore,
            database = db,
            accountRepository = accountRepository,
            envelopeRepository = envelopeRepository,
            appConfigDataStore = appConfigDataStore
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
        val firstMsg = withContext(Dispatchers.IO) {
            withTimeout(5_000L) { viewModel.userMessage.first() }
        }
        assertTrue(firstMsg.contains("Dark"))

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

        // Drain the remaining 10 confirmations (setCurrencySymbol and setDateFormat are silent)
        // so every DataStore edit finishes before tearDown.
        withContext(Dispatchers.IO) {
            withTimeout(15_000L) {
                repeat(10) { viewModel.userMessage.first() }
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

    @Test
    fun closeFiscalYearAndArchive_invalidUri_resetsBusyAndProgressAndRejectsConcurrent() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val invalidUri = Uri.parse("content://com.fidluc.moneymanager.invalid/archive.db")

        viewModel.closeFiscalYearAndArchive(
            context = context,
            fiscalYearLabel = "FY 2025-26",
            fyStartMillis = 1_743_465_600_000L,
            fyEndMillis = 1_775_001_599_000L,
            exportUri = invalidUri,
            pruneAfterExport = false
        )
        // Second concurrent call should be ignored by single-flight guard
        viewModel.closeFiscalYearAndArchive(
            context = context,
            fiscalYearLabel = "FY 2025-26",
            fyStartMillis = 1_743_465_600_000L,
            fyEndMillis = 1_775_001_599_000L,
            exportUri = invalidUri,
            pruneAfterExport = false
        )

        withContext(Dispatchers.IO) {
            withTimeout(5_000L) {
                assertFalse(viewModel.isDbMaintenanceBusy.first { !it })
                assertFalse(viewModel.fyCloseProgress.first { !it.isRunning }.isRunning)
            }
        }
        val msg = viewModel.userMessage.first()
        assertTrue(
            "Expected failure message for invalid URI, got: $msg",
            msg.contains("archive", ignoreCase = true) ||
                    msg.contains("open", ignoreCase = true) ||
                    msg.contains("No content provider", ignoreCase = true) ||
                    msg.contains("pruned", ignoreCase = true)
        )
    }

    @Test
    fun closeFiscalYearAndArchive_cancellationException_notSwallowedAndResetsGuard() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val authority = "com.fidluc.moneymanager.test.cancel.settings"
        val cancelUri = CancellingContentProvider.register(
            context = context,
            authority = authority,
            message = "Simulated archive export cancellation",
            path = "archive.db"
        )

        viewModel.closeFiscalYearAndArchive(
            context = context,
            fiscalYearLabel = "FY 2025-26",
            fyStartMillis = 1_743_465_600_000L,
            fyEndMillis = 1_775_001_599_000L,
            exportUri = cancelUri,
            pruneAfterExport = false
        )

        withContext(Dispatchers.IO) {
            withTimeout(5_000L) {
                assertFalse(viewModel.isDbMaintenanceBusy.first { !it })
                assertFalse(viewModel.fyCloseProgress.first { !it.isRunning }.isRunning)
            }
        }
        val cancelledMsg = withContext(Dispatchers.IO) {
            withTimeoutOrNull(300L) { viewModel.userMessage.first() }
        }
        assertNull(
            "CancellationException must not emit an error snackbar, got: $cancelledMsg",
            cancelledMsg
        )

        // Follow-up call must execute (proving SingleFlightGuard was released in finally)
        val invalidUri = Uri.parse("content://com.fidluc.moneymanager.invalid/archive2.db")
        viewModel.closeFiscalYearAndArchive(
            context = context,
            fiscalYearLabel = "FY 2025-26",
            fyStartMillis = 1_743_465_600_000L,
            fyEndMillis = 1_775_001_599_000L,
            exportUri = invalidUri,
            pruneAfterExport = false
        )
        val followUpMsg = withContext(Dispatchers.IO) {
            withTimeout(5_000L) { viewModel.userMessage.first() }
        }
        assertTrue(
            "Expected follow-up failure message, got: $followUpMsg",
            followUpMsg.isNotBlank()
        )
    }

    @Test
    fun displayPrefsState_defaultDateFormatMatchesDataStore() = runTest {
        val state = DisplayPreferencesUiState()
        val dataStoreDefault = withContext(Dispatchers.IO) {
            appSettingsDataStore.dateFormatFlow.first()
        }
        assertEquals("EEE, dd MMM yyyy", state.dateFormat)
        assertEquals(dataStoreDefault, state.dateFormat)
    }

    @Test
    fun resetAllDataToDefaults_resetsMilestonesAndLastCatchUpButKeepsOnboarding() = runTest {
        withContext(Dispatchers.IO) {
            appConfigDataStore.setOnboardingCompleted(true)
            appConfigDataStore.setLastCatchUpTimestamp(1_700_000_000_000L)
            appConfigDataStore.updateStreak(
                currentStreak = 7,
                longestStreak = 14,
                date = "2026-12-30",
                timestamp = 1_700_000_000_000L
            )
            appConfigDataStore.unlockBadge("FIRST_TX")
            appConfigDataStore.markBadgeCelebrated("FIRST_TX")
        }

        viewModel.resetAllDataToDefaults()

        withContext(Dispatchers.IO) {
            withTimeout(5_000L) {
                assertFalse(viewModel.isDbMaintenanceBusy.first { !it })
            }
        }
        val msg = viewModel.userMessage.first()
        assertTrue(
            "Expected reset confirmation, got: $msg",
            msg.contains("reset", ignoreCase = true)
        )

        withContext(Dispatchers.IO) {
            assertTrue(appConfigDataStore.isOnboardingCompletedFlow.first())
            assertEquals(0L, appConfigDataStore.lastCatchUpTimestampFlow.first())
            assertEquals(0, appConfigDataStore.currentStreakDaysFlow.first())
            assertEquals(0, appConfigDataStore.longestStreakDaysFlow.first())
            assertTrue(appConfigDataStore.unlockedBadgesFlow.first().isEmpty())
            assertTrue(appConfigDataStore.celebratedBadgesFlow.first().isEmpty())
        }
    }

    @Test
    fun resetAllDataToDefaults_withoutConfigDataStore_stillResetsDatabase() = runTest {
        val vmWithoutConfig = SettingsViewModel(
            appSettingsDataStore = appSettingsDataStore,
            database = db,
            accountRepository = accountRepository,
            envelopeRepository = envelopeRepository,
            appConfigDataStore = null
        )
        try {
            vmWithoutConfig.resetAllDataToDefaults()
            withContext(Dispatchers.IO) {
                withTimeout(5_000L) {
                    assertFalse(vmWithoutConfig.isDbMaintenanceBusy.first { !it })
                }
            }
            val msg = vmWithoutConfig.userMessage.first()
            assertTrue(
                "Expected reset confirmation, got: $msg",
                msg.contains("reset", ignoreCase = true) && !msg.contains(
                    "failed",
                    ignoreCase = true
                )
            )
        } finally {
            vmWithoutConfig.viewModelScope.cancel()
        }
    }

    @Test
    fun restoreAccount_doubleTap_isGuardedByKeyedFlightGuard() = runTest {
        val account = AccountEntity(
            id = 42L,
            name = "Archived Wallet",
            type = AccountType.ASSET,
            subType = AccountSubType.CASH,
            isActive = false
        )
        accountDao.insertAccount(account)

        viewModel.restoreAccount(account)
        viewModel.restoreAccount(account)

        val msg = withContext(Dispatchers.IO) {
            withTimeout(5_000L) { viewModel.userMessage.first() }
        }
        assertTrue(msg.contains("Archived Wallet"))
        val secondMsg = withContext(Dispatchers.IO) {
            withTimeoutOrNull(250L) { viewModel.userMessage.first() }
        }
        assertNull("Second rapid tap should be dropped by KeyedFlightGuard", secondMsg)
    }

    @Test
    fun restoreEnvelope_and_deleteArchivedEnvelope_doubleTap_areGuarded() = runTest {
        val envelope = EnvelopeEntity(
            id = 99L,
            name = "Old Vacation",
            isArchived = true
        )
        envelopeDao.insertEnvelope(envelope)

        viewModel.restoreEnvelope(envelope)
        viewModel.restoreEnvelope(envelope)

        val restoreMsg = withContext(Dispatchers.IO) {
            withTimeout(5_000L) { viewModel.userMessage.first() }
        }
        assertTrue(restoreMsg.contains("Old Vacation"))
        val secondRestore = withContext(Dispatchers.IO) {
            withTimeoutOrNull(250L) { viewModel.userMessage.first() }
        }
        assertNull("Second rapid restoreEnvelope should be dropped", secondRestore)

        // Delete active (unarchived) envelope reports guarded message once
        viewModel.deleteArchivedEnvelope(envelope)
        viewModel.deleteArchivedEnvelope(envelope)

        val deleteMsg = withContext(Dispatchers.IO) {
            withTimeout(5_000L) { viewModel.userMessage.first() }
        }
        assertTrue(
            "Expected archived-only guard message, got: $deleteMsg",
            deleteMsg.contains("only archived", ignoreCase = true)
        )
        val surviving = envelopeDao.getEnvelopeById(envelope.id)
        assertNotNull("Unarchived envelope must remain in DB", surviving)
        assertFalse(surviving!!.isArchived)
        val secondDelete = withContext(Dispatchers.IO) {
            withTimeoutOrNull(250L) { viewModel.userMessage.first() }
        }
        assertNull("Second rapid deleteArchivedEnvelope should be dropped", secondDelete)
    }
}
