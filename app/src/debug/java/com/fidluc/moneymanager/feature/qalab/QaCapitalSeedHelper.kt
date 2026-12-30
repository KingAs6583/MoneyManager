package com.fidluc.moneymanager.feature.qalab

import androidx.sqlite.db.SupportSQLiteDatabase
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.data.database.MoneyManagerDatabase
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.DebtLoanRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Debug-only seed & cleanup helper for Capital & Equity Lab.
 * Uses direct SQL lookup on QA-CAP: prefixes (Bug #2 fix) so cleanup works even on >500-row stress DBs.
 */
internal object QaCapitalSeedHelper {
    const val QA_PREFIX = "QA-CAP:"
    const val QA_REF_PREFIX = "QA-CAP-"
    const val QA_SYMBOL = "QAINFY"

    /**
     * Checks all foreign-key and logical references to `accounts(id)` before deleting a QA account.
     */
    internal fun isAccountReferenced(db: SupportSQLiteDatabase, accId: Long): Boolean =
        db.query(
            """
            SELECT 1 FROM ledger_entries WHERE account_id = ?
            UNION ALL SELECT 1 FROM asset_holdings WHERE account_id = ?
            UNION ALL SELECT 1 FROM debt_loans WHERE account_id = ?
            UNION ALL SELECT 1 FROM staged_transactions WHERE target_account_id = ? OR suggested_category_id = ?
            UNION ALL SELECT 1 FROM recurring_transactions WHERE from_account_id = ? OR to_account_id = ?
            UNION ALL SELECT 1 FROM accounts WHERE parent_id = ?
            UNION ALL SELECT 1 FROM investment_positions WHERE account_id = ? OR payout_bank_account_id = ?
            UNION ALL SELECT 1 FROM investment_trades WHERE account_id = ?
            UNION ALL SELECT 1 FROM transaction_bookmarks WHERE from_account_id = ? OR to_account_id = ? OR tax_account_id = ?
            UNION ALL SELECT 1 FROM envelope_rules WHERE income_category_id = ?
            UNION ALL SELECT 1 FROM account_fiscal_snapshots WHERE account_id = ?
            UNION ALL SELECT 1 FROM envelopes WHERE linked_account_id = ?
            UNION ALL SELECT 1 FROM merchant_rules WHERE category_id = ?
            LIMIT 1
            """.trimIndent(),
            Array(18) { accId }
        ).use { it.moveToFirst() }

    suspend fun seedSampleCapitalData(
        accountRepository: AccountRepository,
        assetRepository: AssetRepository,
        debtLoanRepository: DebtLoanRepository,
        investmentRepository: InvestmentRepository
    ): String {
        assetRepository.capitalizeAssetWithFinancing(
            assetName = "$QA_PREFIX Sample Laptop",
            category = AssetCategory.ELECTRONICS,
            purchaseDate = System.currentTimeMillis() - (90L * 86_400_000L),
            purchaseCost = 120_000.0,
            usefulLifeMonths = 36,
            depreciationMethod = DepreciationMethod.STRAIGHT_LINE,
            notes = "$QA_PREFIX Capital Test Seed",
            isOpeningBalance = true
        )

        debtLoanRepository.createLoanWithLedgerEntry(
            counterpartyName = "$QA_PREFIX Capital Bank",
            debtType = DebtType.FORMAL_LOAN,
            amount = 100_000.0,
            bankAccountId = 0L,
            interestRate = 9.5,
            tenureMonths = 24,
            paymentDueDay = 5,
            notes = "$QA_PREFIX Capital Test Seed",
            isOpeningBalance = true,
            openingRemainingAmount = 65_000.0
        )

        val accounts = accountRepository.observeAllActiveAccounts().first()
        val brokerId = accounts.firstOrNull {
            it.type == AccountType.ASSET &&
                    it.subType == AccountSubType.BROKERAGE &&
                    !it.isInternalSecurityAccount()
        }?.id ?: accountRepository.createAccount(
            name = "$QA_PREFIX Demat Vault",
            type = AccountType.ASSET,
            subType = AccountSubType.BROKERAGE
        )

        investmentRepository.buySecurityFromBrokerageWallet(
            brokerageAccountId = brokerId,
            symbol = QA_SYMBOL,
            name = "$QA_PREFIX Equity Sample",
            assetType = "EQUITY",
            intentTag = IntentTag.LONG_TERM,
            quantity = 10.0,
            buyPrice = 1400.0,
            currentPrice = 1650.0,
            isOpeningBalance = true,
            notes = "$QA_PREFIX Capital Test Seed"
        )
        return "Seeded $QA_PREFIX sample records (Asset, Loan & Holding)."
    }

    suspend fun clearQaCapitalData(
        accountRepository: AccountRepository,
        transactionRepository: TransactionRepository,
        assetRepository: AssetRepository,
        database: MoneyManagerDatabase?
    ): String {
        val qaAssets = assetRepository.observeActiveAssets().first()
            .filter { it.assetName.startsWith(QA_PREFIX) }
        val qaAssetIds = qaAssets.map { it.id }.toSet()

        if (database != null) {
            withContext(Dispatchers.IO) {
                MoneyManagerDatabase.withMaintenanceMutex {
                    val db = database.openHelper.writableDatabase
                    db.beginTransaction()
                    try {
                        // Collect linked_asset_id journals BEFORE deleting assets (ON DELETE SET NULL nulls FK — Bug A fix).
                        val journalIds = linkedSetOf<Long>()
                        db.query(
                            """
                            SELECT DISTINCT j.id FROM journal_entries j
                            LEFT JOIN ledger_entries l ON l.journal_id = j.id
                            WHERE j.reference_no LIKE ?
                               OR j.description LIKE ?
                               OR l.notes LIKE ?
                            """.trimIndent(),
                            arrayOf("$QA_REF_PREFIX%", "%$QA_PREFIX%", "%$QA_PREFIX%")
                        ).use { c ->
                            while (c.moveToNext()) journalIds.add(c.getLong(0))
                        }
                        if (qaAssetIds.isNotEmpty()) {
                            val placeholders = qaAssetIds.joinToString(",") { "?" }
                            db.query(
                                "SELECT id FROM journal_entries WHERE linked_asset_id IN ($placeholders)",
                                qaAssetIds.map { it.toString() }.toTypedArray()
                            ).use { c ->
                                while (c.moveToNext()) journalIds.add(c.getLong(0))
                            }
                        }

                        for (jId in journalIds) {
                            db.execSQL("DELETE FROM transactions_fts WHERE rowid = ?", arrayOf(jId))
                            db.execSQL(
                                "DELETE FROM envelope_transactions WHERE journal_entry_id = ?",
                                arrayOf(jId)
                            )
                            db.execSQL(
                                "DELETE FROM ledger_entries WHERE journal_id = ?",
                                arrayOf(jId)
                            )
                            db.execSQL("DELETE FROM journal_entries WHERE id = ?", arrayOf(jId))
                        }

                        db.execSQL(
                            "DELETE FROM investment_trades WHERE symbol = ? AND notes LIKE ?",
                            arrayOf(QA_SYMBOL, "%$QA_PREFIX%")
                        )
                        db.execSQL(
                            "DELETE FROM investment_positions WHERE symbol = ? AND name LIKE ?",
                            arrayOf(QA_SYMBOL, "$QA_PREFIX%")
                        )
                        db.execSQL(
                            "DELETE FROM debt_loans WHERE counterparty_name LIKE ?",
                            arrayOf("$QA_PREFIX%")
                        )
                        if (qaAssetIds.isNotEmpty()) {
                            val placeholders = qaAssetIds.joinToString(",") { "?" }
                            val idArgs = qaAssetIds.map { it.toString() }.toTypedArray()
                            db.execSQL(
                                "DELETE FROM depreciation_schedules WHERE asset_id IN ($placeholders)",
                                idArgs
                            )
                            db.execSQL(
                                "DELETE FROM asset_holdings WHERE id IN ($placeholders)",
                                idArgs
                            )
                        }

                        val qaAccIds = mutableListOf<Long>()
                        db.query(
                            "SELECT id FROM accounts WHERE name LIKE ?",
                            arrayOf("$QA_PREFIX%")
                        ).use { c ->
                            while (c.moveToNext()) qaAccIds.add(c.getLong(0))
                        }
                        for (accId in qaAccIds) {
                            if (!isAccountReferenced(db, accId)) {
                                db.execSQL("DELETE FROM accounts WHERE id = ?", arrayOf(accId))
                            }
                        }
                        db.setTransactionSuccessful()
                    } finally {
                        db.endTransaction()
                    }
                    database.invalidationTracker.refreshVersionsAsync()
                }
            }
        } else {
            val journals = transactionRepository.observeRecentTransactions(limit = 500).first()
            journals.filter { j ->
                j.journal.description.contains(QA_PREFIX) ||
                        j.journal.referenceNo.startsWith(QA_REF_PREFIX) ||
                        (j.journal.linkedAssetId != null && j.journal.linkedAssetId in qaAssetIds) ||
                        j.legs.any { it.notes.contains(QA_PREFIX) }
            }.forEach { transactionRepository.deleteTransaction(it.journal.id) }
            qaAssets.forEach { assetRepository.deleteAsset(it) }

            accountRepository.observeAllActiveAccounts().first()
                .filter { it.name.startsWith(QA_PREFIX) }
                .forEach { runCatching { accountRepository.archiveAccount(it) } }
        }
        return "Cleared $QA_PREFIX sample records (user data untouched)."
    }

    suspend fun simulateDepreciationRun(
        accountRepository: AccountRepository,
        assetRepository: AssetRepository,
        transactionRepository: TransactionRepository
    ): String {
        val qaAssets = assetRepository.observeActiveAssets().first()
            .filter { it.assetName.startsWith(QA_PREFIX) }
        if (qaAssets.isEmpty()) {
            return "No $QA_PREFIX assets found. Please seed QA Capital first."
        }
        val expenseAccountId = accountRepository.getAccountByName("Depreciation Expense")?.id
            ?: accountRepository.createAccount(
                name = "Depreciation Expense",
                type = AccountType.EXPENSE,
                subType = AccountSubType.EXPENSE_CATEGORY
            )
        var postedCount = 0
        for (asset in qaAssets) {
            val monthlyDeprec = FinancialMathUtils.roundFiat(
                if (asset.usefulLifeMonths > 0) {
                    (asset.purchaseCost - asset.salvageValue) / asset.usefulLifeMonths
                } else 1000.0
            )
            if (monthlyDeprec > 0.0) {
                transactionRepository.recordExpense(
                    amount = monthlyDeprec,
                    fromAccountId = asset.accountId,
                    categoryAccountId = expenseAccountId,
                    description = "$QA_PREFIX Simulated Depreciation: ${asset.assetName}",
                    notes = "$QA_PREFIX Simulated Depreciation",
                    referenceNo = "${QA_REF_PREFIX}DEPREC-${asset.id}",
                    linkedAssetId = asset.id,
                    timestamp = System.currentTimeMillis()
                )
                postedCount++
            }
        }
        return "Simulated depreciation posted for $postedCount $QA_PREFIX asset(s)."
    }
}
