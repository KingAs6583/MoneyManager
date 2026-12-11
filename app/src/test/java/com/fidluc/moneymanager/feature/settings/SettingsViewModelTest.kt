package com.fidluc.moneymanager.feature.settings

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.EnvelopeRepository
import com.fidluc.moneymanager.database.BaseDatabaseTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertNotNull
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
}
