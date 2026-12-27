package com.fidluc.moneymanager.uitest

import com.fidluc.moneymanager.feature.qalab.QaIntegrityAuditor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue

/**
 * Asserts double-entry accounting invariants and liquid cash vs envelope pool parity
 * directly inside on-device UI tests by reusing the app's internal [QaIntegrityAuditor].
 */
object LedgerInvariantAsserter {

    fun assertLedgerBalanced() = runBlocking {
        val result = QaIntegrityAuditor.runLedgerParityAudit(TestStateResetter.app.database)
        assertTrue("${result.title}: ${result.summary}", result.passed)
    }

    fun assertEnvelopePoolBalanced() = runBlocking {
        val result = QaIntegrityAuditor.runEnvelopePoolAudit(TestStateResetter.app.database)
        assertTrue("${result.title}: ${result.summary}", result.passed)
    }

    fun assertAllInvariants() {
        assertLedgerBalanced()
        assertEnvelopePoolBalanced()
    }
}
