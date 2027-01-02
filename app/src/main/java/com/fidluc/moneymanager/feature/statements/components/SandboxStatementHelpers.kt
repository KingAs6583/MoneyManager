package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.data.portability.StatementNarrationExtractor
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.entity.MerchantRuleEntity
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.util.Calendar
import java.util.TimeZone

private val SHORT_MONTH_LABELS = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

@Immutable
data class SandboxMonthQuickPill(
    val year: Int,
    val monthZeroBased: Int,
    val label: String,
    val startMillis: Long,
    val endMillis: Long
)

@Immutable
data class LedgerTitlePreviewRow(
    val kindLabel: String,
    val title: String
)

@Immutable
data class MerchantRuleGroup(
    val categoryId: Long,
    val targetLabel: String,
    val rules: ImmutableList<MerchantRuleEntity>
)

/**
 * Generates distinct year-month quick-filter pills spanning [[minTimestamp], [maxTimestamp]].
 * Reuses a single [Calendar] instance to avoid per-month allocations in hot UI sheets.
 */
fun buildMonthQuickPills(
    minTimestamp: Long,
    maxTimestamp: Long,
    timeZone: TimeZone = TimeZone.getDefault()
): ImmutableList<SandboxMonthQuickPill> {
    if (minTimestamp <= 0L || maxTimestamp < minTimestamp) return persistentListOf()
    val cal = Calendar.getInstance(timeZone)
    cal.timeInMillis = minTimestamp
    val startYear = cal.get(Calendar.YEAR)
    val startMonth = cal.get(Calendar.MONTH)

    cal.timeInMillis = maxTimestamp
    val endYear = cal.get(Calendar.YEAR)
    val endMonth = cal.get(Calendar.MONTH)

    val out = ArrayList<SandboxMonthQuickPill>()
    var y = startYear
    var m = startMonth
    var guard = 0
    while ((y < endYear || (y == endYear && m <= endMonth)) && guard < 120) {
        cal.clear()
        cal.set(y, m, 1, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val monthStart = cal.timeInMillis

        val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(y, m, lastDay, 23, 59, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val monthEnd = cal.timeInMillis

        val shortYear = (y % 100).toString().padStart(2, '0')
        val label = "${SHORT_MONTH_LABELS[m]} $shortYear"
        out.add(
            SandboxMonthQuickPill(
                year = y,
                monthZeroBased = m,
                label = label,
                startMillis = monthStart,
                endMillis = monthEnd
            )
        )
        m++
        if (m >= 12) {
            m = 0
            y++
        }
        guard++
    }
    return out.toImmutableList()
}

/**
 * Formats a concise label for the Step 4 date filter trigger button (e.g., "Full" or "Apr 26").
 */
fun formatActiveDateFilterLabel(
    startMillis: Long?,
    endMillis: Long?,
    monthPills: List<SandboxMonthQuickPill>
): String {
    if (startMillis == null && endMillis == null) return "Full"
    val matchingPill = monthPills.firstOrNull {
        it.startMillis == startMillis && it.endMillis == endMillis
    }
    if (matchingPill != null) return matchingPill.label
    val cal = Calendar.getInstance()
    if (startMillis != null && endMillis != null) {
        cal.timeInMillis = startMillis
        val sLabel =
            "${SHORT_MONTH_LABELS[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.DAY_OF_MONTH)}"
        cal.timeInMillis = endMillis
        val eLabel =
            "${SHORT_MONTH_LABELS[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.DAY_OF_MONTH)}"
        return if (sLabel == eLabel) sLabel else "$sLabel - $eLabel"
    }
    val ts = startMillis ?: endMillis ?: return "Full"
    cal.timeInMillis = ts
    return "${SHORT_MONTH_LABELS[cal.get(Calendar.MONTH)]} ${cal.get(Calendar.DAY_OF_MONTH)}"
}

fun formatLedgerTitleForMode(
    mode: StatementSandboxRepository.LedgerTitleMode,
    merchant: String?,
    category: String,
    rawNarration: String,
    customTitle: String? = null
): String {
    val cleanCustom = customTitle?.trim().orEmpty()
    if (cleanCustom.isNotEmpty()) return cleanCustom
    val cleanCat = category.trim()
    val cleanMerchant = merchant?.trim()?.takeIf { it.isNotEmpty() }
    return when (mode) {
        StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY -> when {
            cleanCat.startsWith("Transfer:", ignoreCase = true) ||
                    cleanCat.startsWith("P2P:", ignoreCase = true) -> cleanCat

            cleanMerchant != null && cleanCat.isNotBlank() &&
                    !cleanCat.contains(
                        cleanMerchant,
                        ignoreCase = true
                    ) -> "$cleanMerchant - $cleanCat"

            cleanCat.isNotBlank() -> cleanCat
            else -> cleanMerchant ?: rawNarration
        }

        StatementSandboxRepository.LedgerTitleMode.MERCHANT_ONLY ->
            cleanMerchant ?: cleanCat.ifBlank { rawNarration }

        StatementSandboxRepository.LedgerTitleMode.CATEGORY_ONLY ->
            cleanCat.ifBlank { cleanMerchant ?: rawNarration }

        StatementSandboxRepository.LedgerTitleMode.BANK_NARRATION ->
            rawNarration
    }
}

/**
 * Produces exactly 3 distinct live preview rows so users immediately see how each
 * [StatementSandboxRepository.LedgerTitleMode] formats Merchant, Transfer/P2P, and Raw Narration rows.
 */
fun buildLedgerTitlePreviewRows(
    mode: StatementSandboxRepository.LedgerTitleMode,
    stagedRows: List<StagedSandboxRowTuple>
): ImmutableList<LedgerTitlePreviewRow> {
    val merchantSample = stagedRows.firstOrNull {
        it.suggestedCategoryId != null &&
                !it.suggestedCategoryName.startsWith("Transfer:", ignoreCase = true) &&
                !it.suggestedCategoryName.startsWith("P2P:", ignoreCase = true) &&
                it.customTitle.isNullOrBlank()
    }
    val transferSample = stagedRows.firstOrNull {
        it.suggestedCategoryName.startsWith("Transfer:", ignoreCase = true) ||
                it.suggestedCategoryName.startsWith("P2P:", ignoreCase = true)
    }
    val rawSample = stagedRows.firstOrNull {
        it.suggestedCategoryId == null && it.customTitle.isNullOrBlank()
    } ?: stagedRows.firstOrNull { it.id != merchantSample?.id && it.id != transferSample?.id }

    val row1Title = if (merchantSample != null) {
        val m = merchantSample.extractedMerchant?.trim()?.takeIf { it.isNotEmpty() }
            ?: StatementNarrationExtractor.extract(
                merchantSample.rawDescription ?: merchantSample.description
            ).extractedMerchant
        formatLedgerTitleForMode(
            mode = mode,
            merchant = m,
            category = merchantSample.suggestedCategoryName,
            rawNarration = merchantSample.rawDescription ?: merchantSample.description
        )
    } else {
        formatLedgerTitleForMode(
            mode = mode,
            merchant = "Swiggy",
            category = "Food & Dining",
            rawNarration = "UPI-SWIGGY-ORDER1234"
        )
    }

    val row2Title = if (transferSample != null) {
        formatLedgerTitleForMode(
            mode = mode,
            merchant = transferSample.extractedMerchant,
            category = transferSample.suggestedCategoryName,
            rawNarration = transferSample.rawDescription ?: transferSample.description
        )
    } else {
        formatLedgerTitleForMode(
            mode = mode,
            merchant = "Rahul",
            category = "Transfer: Rahul",
            rawNarration = "UPI-RAHUL SHARMA-PAY"
        )
    }

    val row3Title = if (rawSample != null) {
        val m = rawSample.extractedMerchant?.trim()?.takeIf { it.isNotEmpty() }
            ?: StatementNarrationExtractor.extract(
                rawSample.rawDescription ?: rawSample.description
            ).extractedMerchant
        formatLedgerTitleForMode(
            mode = mode,
            merchant = m,
            category = rawSample.suggestedCategoryName.ifBlank { "Uncategorized" },
            rawNarration = rawSample.rawDescription ?: rawSample.description
        )
    } else {
        formatLedgerTitleForMode(
            mode = mode,
            merchant = "Corner Bakery",
            category = "Snacks",
            rawNarration = "UPI-CORNER BAKERY-ORDER"
        )
    }

    return persistentListOf(
        LedgerTitlePreviewRow(kindLabel = "Merchant", title = row1Title),
        LedgerTitlePreviewRow(kindLabel = "Transfer / P2P", title = row2Title),
        LedgerTitlePreviewRow(kindLabel = "Raw Narration", title = row3Title)
    )
}

/**
 * Default "Remember rule" toggle state:
 * OFF when editing an already-classified row (prevents accidental rule overwrites),
 * ON when classifying a brand-new uncategorized row.
 */
fun defaultRememberRuleForRow(currentCategoryId: Long?): Boolean = currentCategoryId == null

fun resolveRuleTargetLabel(
    categoryId: Long,
    allAccountsById: Map<Long, AccountEntity>
): String {
    val targetAcc = allAccountsById[categoryId] ?: return "Archived Target (#$categoryId)"
    return when {
        targetAcc.subType == AccountSubType.RECEIVABLE ||
                targetAcc.subType == AccountSubType.PAYABLE -> "P2P: ${targetAcc.name}"

        targetAcc.subType != AccountSubType.EXPENSE_CATEGORY &&
                targetAcc.subType != AccountSubType.INCOME_CATEGORY -> "Transfer: ${targetAcc.name}"

        targetAcc.parentId != null -> {
            val parent = allAccountsById[targetAcc.parentId]?.name
            if (parent != null) "$parent -> ${targetAcc.name}" else targetAcc.name
        }

        else -> targetAcc.name
    }
}

fun groupAndFilterMerchantRules(
    rules: List<MerchantRuleEntity>,
    searchQuery: String,
    allAccountsById: Map<Long, AccountEntity>
): ImmutableList<MerchantRuleGroup> {
    if (rules.isEmpty()) return persistentListOf()
    val q = searchQuery.trim().lowercase()
    val grouped = HashMap<Long, ArrayList<MerchantRuleEntity>>()
    val labels = HashMap<Long, String>()

    for (rule in rules) {
        val label = labels.getOrPut(rule.categoryId) {
            resolveRuleTargetLabel(rule.categoryId, allAccountsById)
        }
        if (q.isEmpty() ||
            rule.normalizedPattern.lowercase().contains(q) ||
            label.lowercase().contains(q)
        ) {
            grouped.getOrPut(rule.categoryId) { ArrayList() }.add(rule)
        }
    }

    if (grouped.isEmpty()) return persistentListOf()
    return grouped.entries
        .map { (catId, list) ->
            MerchantRuleGroup(
                categoryId = catId,
                targetLabel = labels[catId] ?: "Target #$catId",
                rules = list.toImmutableList()
            )
        }
        .sortedWith(compareByDescending<MerchantRuleGroup> { it.rules.size }.thenBy { it.targetLabel.lowercase() })
        .toImmutableList()
}
