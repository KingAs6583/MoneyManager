package com.fidluc.moneymanager.core.ui.components

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.data.database.entity.LedgerPostingTags
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.EntryType
import kotlin.math.abs

/**
 * Pure Kotlin helper for resolving display headline amounts and account routing
 * on multi-leg journal entries (e.g., 4-leg bad debt recoveries and split expenses).
 */
object JournalDisplayResolver {

    data class BadDebtRecoveryInfo(
        val incomeAccountId: Long?,
        val depositAccountId: Long?
    )

    fun isBadDebtRecovery(legs: List<LedgerEntryEntity>): Boolean =
        legs.any { it.postingTag == LedgerPostingTags.BAD_DEBT_RECOVERY }

    fun resolveBadDebtRecoveryInfo(
        legs: List<LedgerEntryEntity>,
        accountMap: Map<Long, AccountEntity>
    ): BadDebtRecoveryInfo? {
        if (!isBadDebtRecovery(legs)) return null
        val recoveryLeg = legs.firstOrNull {
            it.entryType == EntryType.CREDIT &&
                    it.postingTag == LedgerPostingTags.BAD_DEBT_RECOVERY
        }
        val depositLeg = legs.firstOrNull { leg ->
            if (leg.entryType != EntryType.DEBIT) return@firstOrNull false
            if (leg.postingTag == LedgerPostingTags.BAD_DEBT_RECOVERY_REINSTATEMENT) {
                return@firstOrNull false
            }
            val subType = accountMap[leg.accountId]?.subType
            subType == AccountSubType.BANK || subType == AccountSubType.CASH
        } ?: legs.firstOrNull { leg ->
            leg.entryType == EntryType.DEBIT &&
                    leg.postingTag != LedgerPostingTags.BAD_DEBT_RECOVERY_REINSTATEMENT &&
                    accountMap[leg.accountId]?.subType != AccountSubType.RECEIVABLE
        }
        return BadDebtRecoveryInfo(
            incomeAccountId = recoveryLeg?.accountId,
            depositAccountId = depositLeg?.accountId
        )
    }

    /**
     * Resolves the headline display amount for a transaction card or detail header:
     * 1. For bad debt recovery journals (including legacy pre-reinstatement-tag rows),
     *    returns the CREDIT amount tagged `BAD_DEBT_RECOVERY` (avoids double-counting
     *    the pass-through reinstatement debit + bank deposit debit).
     * 2. For multi-leg journals viewed from a specific account (`viewingAccountId`),
     *    returns that account's leg magnitude (or dominant/net side if present on both sides).
     * 3. Otherwise, sums all `DEBIT` legs (standard balanced transaction total).
     */
    fun resolveDisplayAmount(
        legs: List<LedgerEntryEntity>,
        viewingAccountId: Long? = null
    ): Double {
        if (isBadDebtRecovery(legs)) {
            return legs
                .filter {
                    it.entryType == EntryType.CREDIT &&
                            it.postingTag == LedgerPostingTags.BAD_DEBT_RECOVERY
                }
                .sumOf { it.amount }
        }

        if (viewingAccountId != null && viewingAccountId > 0L && legs.size > 2) {
            val matching = legs.filter { it.accountId == viewingAccountId }
            if (matching.isNotEmpty()) {
                val debitSum =
                    matching.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
                val creditSum =
                    matching.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
                return when {
                    debitSum > 0.0 && creditSum == 0.0 -> debitSum
                    creditSum > 0.0 && debitSum == 0.0 -> creditSum
                    else -> abs(debitSum - creditSum).takeIf { it > 0.005 } ?: maxOf(
                        debitSum,
                        creditSum
                    )
                }
            }
        }

        return legs.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
    }

    /**
     * Determines whether a multi-leg journal viewed from a P2P account represents
     * a receivable/payable share inside a split expense (so cards show the contact's
     * perspective instead of the parent expense's outflow).
     */
    fun isP2pSplitLegView(
        legs: List<LedgerEntryEntity>,
        accountMap: Map<Long, AccountEntity>,
        viewingAccountId: Long?
    ): Boolean {
        if (viewingAccountId == null || viewingAccountId <= 0L || legs.size <= 2) return false
        val viewingAccount = accountMap[viewingAccountId] ?: return false
        val viewingSubType = viewingAccount.subType
        if (viewingSubType != AccountSubType.RECEIVABLE && viewingSubType != AccountSubType.PAYABLE) {
            return false
        }
        val isTaxWithholdingAccount = viewingSubType == AccountSubType.RECEIVABLE &&
                (viewingAccount.name.equals("Tax Withholding", ignoreCase = true) ||
                        viewingAccount.name.equals("Advance Tax", ignoreCase = true) ||
                        viewingAccount.name.equals("TDS Receivable", ignoreCase = true) ||
                        viewingAccount.name.equals("TDS", ignoreCase = true))
        return !isTaxWithholdingAccount
    }

    fun dominantEntryTypeForAccount(
        legs: List<LedgerEntryEntity>,
        viewingAccountId: Long
    ): EntryType? {
        val matching = legs.filter { it.accountId == viewingAccountId }
        if (matching.isEmpty()) return null
        val debitSum = matching.filter { it.entryType == EntryType.DEBIT }.sumOf { it.amount }
        val creditSum = matching.filter { it.entryType == EntryType.CREDIT }.sumOf { it.amount }
        return if (debitSum >= creditSum) EntryType.DEBIT else EntryType.CREDIT
    }
}
