package com.fidluc.moneymanager.feature.statements

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.data.portability.EncryptedStatementFileException
import com.fidluc.moneymanager.core.data.portability.StatementColumnMapping
import com.fidluc.moneymanager.core.data.portability.StatementKind
import com.fidluc.moneymanager.core.data.portability.UserWorkspaceFolders
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatementImportSessionTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var application: Application
    private lateinit var appSettingsDataStore: AppSettingsDataStore
    private lateinit var sandboxRepository: StatementSandboxRepository
    private lateinit var accountRepository: AccountRepository
    private lateinit var viewModel: StatementImportViewModel

    @Before
    override fun setUp() {
        super.setUp()
        application = ApplicationProvider.getApplicationContext<Context>() as Application
        appSettingsDataStore = AppSettingsDataStore(application)
        sandboxRepository = StatementSandboxRepository(db, Dispatchers.Unconfined)
        accountRepository = AccountRepository(accountDao, Dispatchers.Unconfined)
        viewModel = StatementImportViewModel(
            application = application,
            sandboxRepository = sandboxRepository,
            accountRepository = accountRepository,
            appSettingsDataStore = appSettingsDataStore
        )
    }

    @After
    override fun tearDown() {
        viewModel.viewModelScope.cancel()
        super.tearDown()
    }

    @Test
    fun statementsFolderInitialUri_fallsBackToDownloadsWhenNoWorkspaceSet() = runTest {
        val uri = viewModel.statementsFolderInitialUri.first()
        assertEquals(UserWorkspaceFolders.buildDefaultDownloadsInitialUri(), uri)
    }

    @Test
    fun dismissPasswordPrompt_clearsPromptVisibilityErrorAndPassword() = runTest {
        viewModel.submitPdfPassword("secret-pdf-pass")
        viewModel.dismissPasswordPrompt()

        val state = viewModel.wizardUiState.first()
        assertFalse(state.isPasswordPromptVisible)
        assertNull(state.passwordError)
    }

    @Test
    fun onStatementFileSelected_wrongThenRightPdfPassword_recoversToStep2() = runTest {
        val pdfUri = Uri.parse("content://com.fidluc.moneymanager.test/bank.pdf")
        val wizardState = MutableStateFlow(WizardState())
        val isLoading = MutableStateFlow(false)
        val fakeGateway = FakeStatementParserGateway(
            displayName = "bank.pdf",
            validPassword = "correct"
        )
        val sessionDelegate = StatementImportSessionDelegate(
            scope = viewModel.viewModelScope,
            parsingDelegate = fakeGateway,
            wizardState = wizardState,
            isLoading = isLoading,
            rawDescriptionMap = ConcurrentHashMap(),
            wizardStateProvider = { StatementWizardUiState() },
            auxStateProvider = { StatementTriageAuxUiState() }
        )

        // 1. Initial selection without password -> prompt shown, no error yet
        sessionDelegate.onStatementFileSelected(pdfUri, password = null)
        withContext(Dispatchers.IO) {
            withTimeout(5_000L) { isLoading.first { !it } }
        }
        assertTrue(wizardState.value.isPasswordPromptVisible)
        assertNull(wizardState.value.passwordError)
        assertEquals("bank.pdf", wizardState.value.selectedFileName)
        assertEquals(pdfUri, wizardState.value.selectedFileUri)

        // 2. Wrong password -> prompt stays open with error message
        sessionDelegate.onStatementFileSelected(pdfUri, password = "wrong")
        withContext(Dispatchers.IO) {
            withTimeout(5_000L) { isLoading.first { !it } }
        }
        assertTrue(wizardState.value.isPasswordPromptVisible)
        assertEquals("Incorrect password. Please try again.", wizardState.value.passwordError)

        // 3. Correct password -> prompt closes, error clears, advances to step 2
        sessionDelegate.onStatementFileSelected(pdfUri, password = "correct")
        withContext(Dispatchers.IO) {
            withTimeout(5_000L) { isLoading.first { !it } }
        }
        assertFalse(wizardState.value.isPasswordPromptVisible)
        assertNull(wizardState.value.passwordError)
        assertEquals("correct", wizardState.value.pdfPassword)
        assertEquals(2, wizardState.value.importStep)
        assertFalse(isLoading.value)
    }

    @Test
    fun onStatementFileSelected_resolveDisplayNameThrows_resetsLoadingGuard() = runTest {
        val pdfUri = Uri.parse("content://com.fidluc.moneymanager.test/broken.pdf")
        val wizardState = MutableStateFlow(WizardState())
        val isLoading = MutableStateFlow(false)
        val throwingGateway = FakeStatementParserGateway(
            displayName = "broken.pdf",
            validPassword = "pw",
            throwOnResolveDisplayName = true
        )
        val sessionDelegate = StatementImportSessionDelegate(
            scope = viewModel.viewModelScope,
            parsingDelegate = throwingGateway,
            wizardState = wizardState,
            isLoading = isLoading,
            rawDescriptionMap = ConcurrentHashMap(),
            wizardStateProvider = { StatementWizardUiState() },
            auxStateProvider = { StatementTriageAuxUiState() }
        )

        sessionDelegate.onStatementFileSelected(pdfUri, password = null)
        withContext(Dispatchers.IO) {
            withTimeout(5_000L) { isLoading.first { !it } }
        }
        assertFalse(isLoading.value)
        assertTrue(wizardState.value.errorMessage?.contains("Failed to inspect statement") == true)
    }

    private class FakeStatementParserGateway(
        private val displayName: String,
        private val validPassword: String,
        private val throwOnResolveDisplayName: Boolean = false
    ) : StatementParserGateway {

        override fun resolveDisplayName(uri: Uri): String {
            if (throwOnResolveDisplayName) {
                throw IllegalStateException("Resolver exploded")
            }
            return displayName
        }

        override fun inspectFile(
            uri: Uri,
            password: String?,
            activeAccounts: List<AccountEntity>,
            selectedTargetAccountId: Long?,
            isStatementKindOverridden: Boolean,
            currentKind: StatementKind
        ): StatementInspectResult {
            if (password != validPassword) {
                throw EncryptedStatementFileException("Encrypted PDF")
            }
            return StatementInspectResult.Success(
                displayName = displayName,
                formatLabel = "PDF",
                sampleRows = listOf(listOf("Date", "Description", "Amount")),
                effectiveMapping = StatementColumnMapping(detectedFormat = "PDF"),
                autoTargetAccountId = selectedTargetAccountId
            )
        }

        override fun detectSheet(
            uri: Uri,
            sheetIndex: Int
        ): Pair<StatementColumnMapping, List<List<String>>> {
            error("Not used in PDF password test")
        }

        override suspend fun parseAndStage(
            uri: Uri,
            wizard: StatementWizardUiState,
            aux: StatementTriageAuxUiState,
            pdfPassword: String?,
            rawDescriptionMap: ConcurrentHashMap<String, Pair<String, String?>>
        ): StatementStageResult {
            error("Not used in PDF password test")
        }
    }
}

