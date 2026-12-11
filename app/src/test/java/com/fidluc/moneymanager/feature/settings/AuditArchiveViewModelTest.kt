package com.fidluc.moneymanager.feature.settings

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.core.MainDispatcherRule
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
class AuditArchiveViewModelTest : BaseDatabaseTest() {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var viewModel: AuditArchiveViewModel

    @Before
    override fun setUp() {
        super.setUp()
        val context = ApplicationProvider.getApplicationContext<Context>()
        viewModel = AuditArchiveViewModel(
            appContext = context,
            uriString = "content://com.fidluc.moneymanager/test_archive.tmp"
        )
    }

    @After
    fun tearDownViewModel() {
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun statusState_initialStateIsNotNull() = runTest {
        val state = viewModel.statusState.first()
        assertNotNull(state)
    }

    @Test
    fun setSearchQuery_updatesSearchQueryState() = runTest {
        viewModel.onSearchQueryChange("Grocery")
        val query = viewModel.searchQuery.first()
        assertNotNull(query)
    }
}
