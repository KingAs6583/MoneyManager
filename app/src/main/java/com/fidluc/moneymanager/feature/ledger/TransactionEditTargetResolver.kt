package com.fidluc.moneymanager.feature.ledger

import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.isInternalSecurityAccount
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.JournalWithLegs
import com.fidluc.moneymanager.data.repository.TransactionRepository

internal sealed interface TransactionEditTarget {
    data class Asset(val assetId: Long) : TransactionEditTarget
    data class DebtOrLoan(val accountId: Long, val isOpeningBalance: Boolean) :
        TransactionEditTarget

    data class Account(val accountId: Long) : TransactionEditTarget
    data class SecurityTrade(val brokerAccountId: Long?) : TransactionEditTarget
    data object MultiLegJournal : TransactionEditTarget
    data object StandardTransaction : TransactionEditTarget
}

private val TDS_ACCOUNT_NAMES = setOf(
    "tax withholding / receivable",
    "tds receivable",
    "tax deducted at source (tds)"
)

internal fun AccountEntity.isTdsWithholdingReceivable(): Boolean {
    return subType == AccountSubType.RECEIVABLE &&
            (id == 9L || name.trim().lowercase() in TDS_ACCOUNT_NAMES)
}

internal fun AccountEntity.isAdvanceOrTdsTaxReceivable(): Boolean {
    if (subType != AccountSubType.RECEIVABLE) return false
    return isTdsWithholdingReceivable() ||
            id == 8L ||
            name.contains("tax withholding", ignoreCase = true) ||
            name.contains("advance tax", ignoreCase = true) ||
            name.contains("advance / estimated tax", ignoreCase = true) ||
            name.contains("tds", ignoreCase = true)
}

internal fun isTdsWithholdingAccount(account: AccountEntity?): Boolean {
    return account?.isTdsWithholdingReceivable() == true
}

internal fun isLoanOriginationDescription(description: String): Boolean {
    val normalized = description.trim()
    return normalized.startsWith("Loan disbursed from ", ignoreCase = true) ||
            normalized.startsWith("Loan disbursed to seller from ", ignoreCase = true) ||
            normalized.startsWith("Loan Disbursal", ignoreCase = true) ||
            normalized.startsWith("Opening Balance:", ignoreCase = true)
}

internal fun resolveTransactionEditTarget(
    transaction: JournalWithLegs,
    accountMap: Map<Long, AccountEntity>
): TransactionEditTarget {
    val hasIncomeLeg = transaction.legs.any { accountMap[it.accountId]?.type == AccountType.INCOME }
    val hasExpenseLeg =
        transaction.legs.any { accountMap[it.accountId]?.type == AccountType.EXPENSE }
    val hasEquityLeg = transaction.legs.any { accountMap[it.accountId]?.type == AccountType.EQUITY }

    // Only treat genuine opening-balance entries as account-edit targets; never misroute
    // income/expense transactions (such as TDS-bearing income entries).
    val isOpeningBalance = hasEquityLeg &&
            !hasIncomeLeg &&
            !hasExpenseLeg &&
            (transaction.legs.size == 2 ||
                    transaction.journal.description.startsWith(
                        "Opening Balance:",
                        ignoreCase = true
                    ))

    val assetId = transaction.journal.linkedAssetId
    val isPhysicalAssetTx = assetId != null && transaction.legs.any {
        accountMap[it.accountId]?.subType == AccountSubType.PHYSICAL_ASSET
    }

    // Formal loans (including EMI + interest expense legs) should always route to the loan screen.
    // Receivables/payables only route to debt/loan screens when they are not TDS withholding legs
    // and not part of an income/expense transaction.
    val formalLoanAccountId = transaction.legs.firstOrNull {
        accountMap[it.accountId]?.subType == AccountSubType.LOAN
    }?.accountId
    val personalDebtAccountId = if (!hasExpenseLeg && !hasIncomeLeg) {
        transaction.legs.firstOrNull { leg ->
            val acc = accountMap[leg.accountId]
            acc != null &&
                    !isTdsWithholdingAccount(acc) &&
                    (acc.subType == AccountSubType.RECEIVABLE || acc.subType == AccountSubType.PAYABLE)
        }?.accountId
    } else {
        null
    }
    val debtOrLoanAccountId = formalLoanAccountId ?: personalDebtAccountId

    val openingNonEquityAccountId = if (isOpeningBalance) {
        transaction.legs.firstOrNull {
            accountMap[it.accountId]?.type != AccountType.EQUITY
        }?.accountId
    } else {
        null
    }
    val isSecurityTx = transaction.legs.any {
        accountMap[it.accountId]?.isInternalSecurityAccount() == true
    }
    val brokerAccountId = if (isSecurityTx) {
        transaction.legs.firstOrNull { leg ->
            val acc = accountMap[leg.accountId]
            acc != null && !acc.isInternalSecurityAccount() && acc.type == AccountType.ASSET
        }?.accountId
    } else {
        null
    }

    val hasTdsLeg = transaction.legs.any { isTdsWithholdingAccount(accountMap[it.accountId]) }
    val isExplicitMultiLeg =
        transaction.journal.referenceNo == TransactionRepository.MULTI_LEG_JOURNAL_REF
    val isBalanceSheetMultiLeg =
        transaction.legs.size >= 3 && !hasTdsLeg && !hasIncomeLeg && !hasExpenseLeg

    return when {
        isExplicitMultiLeg -> TransactionEditTarget.MultiLegJournal
        isPhysicalAssetTx -> TransactionEditTarget.Asset(assetId)
        debtOrLoanAccountId != null -> TransactionEditTarget.DebtOrLoan(
            accountId = debtOrLoanAccountId,
            isOpeningBalance = isOpeningBalance
        )

        openingNonEquityAccountId != null -> TransactionEditTarget.Account(openingNonEquityAccountId)
        isSecurityTx -> TransactionEditTarget.SecurityTrade(brokerAccountId)
        isBalanceSheetMultiLeg -> TransactionEditTarget.MultiLegJournal
        else -> TransactionEditTarget.StandardTransaction
    }
}
