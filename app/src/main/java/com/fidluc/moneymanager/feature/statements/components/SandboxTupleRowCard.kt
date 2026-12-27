package com.fidluc.moneymanager.feature.statements.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.data.portability.StatementNarrationExtractor
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.dao.StagedSandboxRowTuple
import com.fidluc.moneymanager.data.database.entity.StagedDuplicateStatus
import com.fidluc.moneymanager.data.database.model.NarrationQuality
import com.fidluc.moneymanager.data.database.model.StatementMatchSource
import com.fidluc.moneymanager.data.repository.StatementSandboxRepository
import com.fidluc.moneymanager.feature.statements.SandboxDescriptionGroup
import com.fidluc.moneymanager.ui.theme.financialColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SandboxTupleRowCard(
    row: StagedSandboxRowTuple,
    isReadyPreviewTab: Boolean,
    ledgerTitleMode: StatementSandboxRepository.LedgerTitleMode,
    isMultiSelectMode: Boolean,
    isBulkSelected: Boolean,
    onToggleBulkSelect: () -> Unit,
    onToggleIncluded: () -> Unit,
    onOpenClassifier: () -> Unit,
    onAttachToExisting: (() -> Unit)? = null
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    val dateFormatPattern = LocalDateFormat.current
    val dateLabel = remember(row.timestamp, dateFormatPattern) {
        DateUtils.formatDate(row.timestamp, dateFormatPattern, Locale.US)
    }
    val previewTitle = remember(
        row.customTitle,
        row.description,
        row.extractedMerchant,
        row.rawDescription,
        row.suggestedCategoryName,
        isReadyPreviewTab,
        ledgerTitleMode
    ) {
        val catLabel = row.suggestedCategoryName.trim()
        val merchantLabel = row.extractedMerchant?.trim()?.takeIf { it.isNotEmpty() }
            ?: StatementNarrationExtractor.extract(
                row.rawDescription ?: row.description
            ).extractedMerchant
        when {
            !row.customTitle.isNullOrBlank() -> row.customTitle
            isReadyPreviewTab && ledgerTitleMode == StatementSandboxRepository.LedgerTitleMode.MERCHANT_AND_CATEGORY -> {
                when {
                    catLabel.startsWith("Transfer:", ignoreCase = true) ||
                            catLabel.startsWith("P2P:", ignoreCase = true) -> catLabel

                    merchantLabel != null && catLabel.isNotBlank() &&
                            !catLabel.contains(merchantLabel, ignoreCase = true) ->
                        "$merchantLabel · $catLabel"

                    catLabel.isNotBlank() -> catLabel
                    else -> merchantLabel ?: row.description
                }
            }

            isReadyPreviewTab && ledgerTitleMode == StatementSandboxRepository.LedgerTitleMode.MERCHANT_ONLY ->
                merchantLabel ?: catLabel.ifBlank { row.description }

            isReadyPreviewTab && ledgerTitleMode == StatementSandboxRepository.LedgerTitleMode.CATEGORY_ONLY ->
                catLabel.ifBlank { merchantLabel ?: row.description }

            else -> row.description
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { if (isMultiSelectMode) onToggleBulkSelect() else onOpenClassifier() },
                onLongClick = onToggleBulkSelect
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = if (isMultiSelectMode) isBulkSelected else row.isSelectedForMove,
                onCheckedChange = { if (isMultiSelectMode) onToggleBulkSelect() else onToggleIncluded() },
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = row.accountName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (row.duplicateStatus != StagedDuplicateStatus.NONE) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = finColors.goldContainer
                        ) {
                            Text(
                                text = if (row.duplicateStatus == StagedDuplicateStatus.EXACT_DUPLICATE) "EXACT DUP" else "SAME DATE+AMT",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = finColors.onGoldContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Text(
                    text = previewTitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (previewTitle != row.description) {
                    Text(
                        text = "Bank: ${row.description}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (row.suggestedCategoryId == null) finColors.goldContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onOpenClassifier() }
                    ) {
                        Text(
                            text = "${row.suggestedCategoryName.ifBlank { "Uncategorized" }} ▾",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (row.suggestedCategoryId == null) finColors.onGoldContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    val matchBadge = when (row.matchSource) {
                        StatementMatchSource.LEARNED_RULE -> "Rule"
                        StatementMatchSource.HISTORY -> "History"
                        StatementMatchSource.LOAN_EMI -> "Loan EMI"
                        StatementMatchSource.USER_TOKEN -> "Category"
                        StatementMatchSource.KEYWORD -> "Keyword"
                        StatementMatchSource.TRANSFER_GUARD -> "Transfer"
                        StatementMatchSource.NONE -> null
                    }
                    if (matchBadge != null && row.suggestedCategoryId != null) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = matchBadge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (!row.paymentRail.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = row.paymentRail,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (row.narrationQuality == NarrationQuality.UNCLEAR) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = finColors.gold.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "Unclear",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = finColors.onGoldContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (!row.includeRawInNotes) {
                        Text(
                            text = "Narration Off",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!row.linkedAssetName.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "Service: ${row.linkedAssetName}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (!row.extractedReference.isNullOrBlank()) {
                    Text(
                        text = "Ref: ${row.extractedReference}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (row.duplicateStatus != StagedDuplicateStatus.NONE &&
                    (!row.matchedDescription.isNullOrBlank() || onAttachToExisting != null)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!row.matchedDescription.isNullOrBlank()) {
                            Text(
                                text = "Matches: ${row.matchedDescription}",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = finColors.onGoldContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (onAttachToExisting != null &&
                            (!row.extractedReference.isNullOrBlank() || !row.paymentRail.isNullOrBlank() || !row.rawDescription.isNullOrBlank())
                        ) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.clickable { onAttachToExisting() }
                            ) {
                                Text(
                                    text = "Attach Ref",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (row.creditAmount > 0.0) {
                Text(
                    text = "+${privacyFormatter.formatExact(row.creditAmount)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = finColors.income,
                    maxLines = 1,
                    softWrap = false
                )
            } else {
                Text(
                    text = "-${privacyFormatter.formatExact(row.debitAmount)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = finColors.rose,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun SandboxDescriptionGroupCard(
    group: SandboxDescriptionGroup,
    onClassifyGroup: () -> Unit,
    onOpenRowClassifier: (StagedSandboxRowTuple) -> Unit,
    modifier: Modifier = Modifier
) {
    val finColors = MaterialTheme.financialColors
    val privacyFormatter = LocalFinancialPrivacyFormatter.current
    var expanded by remember(group.patternKey) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = group.displayTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (group.dupCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = finColors.rose.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${group.dupCount} DUP(S)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = finColors.rose,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${group.rowCount} record(s) · key: \"${group.patternKey}\" · ${if (expanded) "Hide ▲" else "Show ▼"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (group.totalDebit > 0.0) {
                        Text(
                            text = "-${privacyFormatter.formatExact(group.totalDebit)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.rose,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (group.totalCredit > 0.0) {
                        Text(
                            text = "+${privacyFormatter.formatExact(group.totalCredit)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (expanded) {
                val dateFormatPattern = LocalDateFormat.current
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                group.rows.forEach { row ->
                    val dateText = DateUtils.formatDate(row.timestamp, dateFormatPattern, Locale.US)
                    val isExp = row.debitAmount > 0.0 || row.creditAmount == 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenRowClassifier(row) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = row.description,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "$dateText · ${row.accountName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (row.duplicateStatus != StagedDuplicateStatus.NONE) {
                                    val dupBg =
                                        if (row.duplicateStatus == StagedDuplicateStatus.EXACT_DUPLICATE) {
                                            finColors.rose.copy(alpha = 0.16f)
                                        } else {
                                            finColors.gold.copy(alpha = 0.2f)
                                        }
                                    val dupFg =
                                        if (row.duplicateStatus == StagedDuplicateStatus.EXACT_DUPLICATE) {
                                            finColors.rose
                                        } else {
                                            finColors.gold
                                        }
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = dupBg
                                    ) {
                                        Text(
                                            text = if (row.duplicateStatus == StagedDuplicateStatus.EXACT_DUPLICATE) "EXACT DUP" else "SAME DATE+AMT",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = dupFg,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(
                                                horizontal = 4.dp,
                                                vertical = 1.dp
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = if (isExp) "-${privacyFormatter.formatExact(row.debitAmount)}" else "+${
                                privacyFormatter.formatExact(
                                    row.creditAmount
                                )
                            }",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isExp) finColors.rose else finColors.income,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                val dateFormatPattern = LocalDateFormat.current
                group.rows.take(2).forEach { sample ->
                    val dateText =
                        DateUtils.formatDate(sample.timestamp, dateFormatPattern, Locale.US)
                    Text(
                        text = "$dateText · ${sample.description}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (group.rowCount > 2) {
                    Text(
                        text = "Tap header to view all ${group.rowCount} rows",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClassifyGroup() }
            ) {
                Text(
                    text = "Classify All (${group.rowCount}) ->",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }
    }
}
