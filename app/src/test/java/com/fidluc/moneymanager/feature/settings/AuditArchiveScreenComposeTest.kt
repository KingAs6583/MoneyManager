package com.fidluc.moneymanager.feature.settings

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.data.portability.FiscalYearArchiveEngine
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.ui.theme.MoneyManagerTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class AuditArchiveScreenComposeTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var archiveFile: File
    private lateinit var viewModel: AuditArchiveViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME).delete()
        val db = Room.databaseBuilder(
            context,
            MoneyManagerDatabase::class.java,
            MoneyManagerDatabase.DATABASE_NAME
        )
            .allowMainThreadQueries()
            .build()
        archiveFile = File(context.cacheDir, "test_fy_audit.db")

        runBlocking {
            val bankId = db.accountDao().insertAccount(
                AccountEntity(name = "SBI", type = AccountType.ASSET, subType = AccountSubType.BANK)
            )
            val foodId = db.accountDao().insertAccount(
                AccountEntity(
                    name = "Dining",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )
            )
            val ts = 1_705_000_000_000L
            db.ledgerDao().insertBalancedTransaction(
                JournalEntryEntity(timestamp = ts, description = "Archived Dinner"),
                listOf(
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = foodId,
                        amount = 450.0,
                        entryType = EntryType.DEBIT
                    ),
                    LedgerEntryEntity(
                        journalId = 0,
                        accountId = bankId,
                        amount = 450.0,
                        entryType = EntryType.CREDIT
                    )
                )
            )
            FileOutputStream(archiveFile).use { out ->
                FiscalYearArchiveEngine.closeFiscalYearAndArchive(
                    context = context,
                    database = db,
                    fiscalYearLabel = "2023-24",
                    fyStartMillis = 1_700_000_000_000L,
                    fyEndMillis = 1_710_000_000_000L,
                    exportOutputStream = out,
                    password = null,
                    pruneAfterExport = false
                )
            }
        }
        db.close()

        viewModel = AuditArchiveViewModel(
            appContext = context,
            uriString = Uri.fromFile(archiveFile).toString()
        )
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        archiveFile.delete()
        context.getDatabasePath(MoneyManagerDatabase.DATABASE_NAME).delete()
        File(context.filesDir, "backups").deleteRecursively()
        FiscalYearArchiveEngine.cleanupReadOnlyTempFiles(context)
    }

    @Test
    fun auditArchiveScreen_rendersLoadedArchiveAndFiltersBySearch() {
        composeTestRule.setContent {
            MoneyManagerTheme {
                AuditArchiveScreen(
                    viewModel = viewModel,
                    onNavigateBack = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeTestRule.onNodeWithText("FY 2023-24").assertIsDisplayed()
                composeTestRule.onNodeWithText("Archived Dinner").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithText("Search archived transactions...")
            .performTextInput("Nomatch")
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Archived Dinner").assertDoesNotExist()
                true
            }.getOrDefault(false)
        }
    }
}
