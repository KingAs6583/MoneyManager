package com.fidluc.moneymanager.data.database.converter

import androidx.room.TypeConverter
import com.fidluc.moneymanager.data.database.entity.StagedTriageBucket
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.AssetCategory
import com.fidluc.moneymanager.data.database.model.AssetStatus
import com.fidluc.moneymanager.data.database.model.CorporateActionType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.DebtType
import com.fidluc.moneymanager.data.database.model.DepreciationMethod
import com.fidluc.moneymanager.data.database.model.EntryType
import com.fidluc.moneymanager.data.database.model.EnvelopeType
import com.fidluc.moneymanager.data.database.model.ImportStatus
import com.fidluc.moneymanager.data.database.model.IntentTag
import com.fidluc.moneymanager.data.database.model.InterestCalculationType
import com.fidluc.moneymanager.data.database.model.NarrationQuality
import com.fidluc.moneymanager.data.database.model.RecurrenceFrequency
import com.fidluc.moneymanager.data.database.model.RolloverMode
import com.fidluc.moneymanager.data.database.model.RuleType
import com.fidluc.moneymanager.data.database.model.SourceType
import com.fidluc.moneymanager.data.database.model.StatementMatchSource
import com.fidluc.moneymanager.data.database.model.TradeStatus
import com.fidluc.moneymanager.data.database.model.TradeType

/**
 * Robust, zero-overhead Room type converters for all financial enums.
 * Defaults ensure backwards compatibility if database values ever encounter unknown names.
 */
class RoomTypeConverters {

    @TypeConverter
    fun fromAccountType(value: AccountType?): String? = value?.name

    @TypeConverter
    fun toAccountType(value: String?): AccountType? = value?.let {
        runCatching { AccountType.valueOf(it) }.getOrDefault(AccountType.EXPENSE)
    }

    @TypeConverter
    fun fromAccountSubType(value: AccountSubType?): String? = value?.name

    @TypeConverter
    fun toAccountSubType(value: String?): AccountSubType? = value?.let {
        runCatching { AccountSubType.valueOf(it) }.getOrDefault(AccountSubType.EXPENSE_CATEGORY)
    }

    @TypeConverter
    fun fromEntryType(value: EntryType?): String? = value?.name

    @TypeConverter
    fun toEntryType(value: String?): EntryType? = value?.let {
        runCatching { EntryType.valueOf(it) }.getOrDefault(EntryType.DEBIT)
    }

    @TypeConverter
    fun fromIntentTag(value: IntentTag?): String? = value?.name

    @TypeConverter
    fun toIntentTag(value: String?): IntentTag? = value?.let {
        runCatching { IntentTag.valueOf(it) }.getOrDefault(IntentTag.LONG_TERM)
    }

    @TypeConverter
    fun fromAssetCategory(value: AssetCategory?): String? = value?.name

    @TypeConverter
    fun toAssetCategory(value: String?): AssetCategory? = value?.let {
        runCatching { AssetCategory.valueOf(it) }.getOrDefault(AssetCategory.OTHER)
    }

    @TypeConverter
    fun fromDepreciationMethod(value: DepreciationMethod?): String? = value?.name

    @TypeConverter
    fun toDepreciationMethod(value: String?): DepreciationMethod? = value?.let {
        runCatching { DepreciationMethod.valueOf(it) }.getOrDefault(DepreciationMethod.NONE)
    }

    @TypeConverter
    fun fromAssetStatus(value: AssetStatus?): String? = value?.name

    @TypeConverter
    fun toAssetStatus(value: String?): AssetStatus? = value?.let {
        runCatching { AssetStatus.valueOf(it) }.getOrDefault(AssetStatus.ACTIVE)
    }

    @TypeConverter
    fun fromDebtType(value: DebtType?): String? = value?.name

    @TypeConverter
    fun toDebtType(value: String?): DebtType? = value?.let {
        runCatching { DebtType.valueOf(it) }.getOrDefault(DebtType.LENT_TO_OTHER)
    }

    @TypeConverter
    fun fromInterestCalculationType(value: InterestCalculationType?): String? = value?.name

    @TypeConverter
    fun toInterestCalculationType(value: String?): InterestCalculationType? = value?.let {
        runCatching { InterestCalculationType.valueOf(it) }.getOrDefault(InterestCalculationType.REDUCING)
    }

    @TypeConverter
    fun fromDebtStatus(value: DebtStatus?): String? = value?.name

    @TypeConverter
    fun toDebtStatus(value: String?): DebtStatus? = value?.let {
        runCatching { DebtStatus.valueOf(it) }.getOrDefault(DebtStatus.ACTIVE)
    }

    @TypeConverter
    fun fromRuleType(value: RuleType?): String? = value?.name

    @TypeConverter
    fun toRuleType(value: String?): RuleType? = value?.let {
        runCatching { RuleType.valueOf(it) }.getOrDefault(RuleType.PERCENTAGE)
    }

    @TypeConverter
    fun fromSourceType(value: SourceType?): String? = value?.name

    @TypeConverter
    fun toSourceType(value: String?): SourceType? = value?.let {
        when (it) {
            "CSV_IMPORT" -> SourceType.STATEMENT_IMPORT
            else -> runCatching { SourceType.valueOf(it) }.getOrDefault(SourceType.MANUAL)
        }
    }

    @TypeConverter
    fun fromCorporateActionType(value: CorporateActionType?): String? = value?.name

    @TypeConverter
    fun toCorporateActionType(value: String?): CorporateActionType? = value?.let {
        runCatching { CorporateActionType.valueOf(it) }.getOrDefault(CorporateActionType.DIVIDEND)
    }

    @TypeConverter
    fun fromImportStatus(value: ImportStatus?): String? = value?.name

    @TypeConverter
    fun toImportStatus(value: String?): ImportStatus? = value?.let {
        runCatching { ImportStatus.valueOf(it) }.getOrDefault(ImportStatus.SUCCESS)
    }

    @TypeConverter
    fun fromRecurrenceFrequency(value: RecurrenceFrequency?): String? = value?.name

    @TypeConverter
    fun toRecurrenceFrequency(value: String?): RecurrenceFrequency? = value?.let {
        runCatching { RecurrenceFrequency.valueOf(it) }.getOrDefault(RecurrenceFrequency.MONTHLY)
    }

    @TypeConverter
    fun fromRolloverMode(value: RolloverMode?): String? = value?.name

    @TypeConverter
    fun toRolloverMode(value: String?): RolloverMode? = value?.let {
        runCatching { RolloverMode.valueOf(it) }.getOrDefault(RolloverMode.ACCUMULATE)
    }

    @TypeConverter
    fun fromEnvelopeType(value: EnvelopeType?): String? = value?.name

    @TypeConverter
    fun toEnvelopeType(value: String?): EnvelopeType? = value?.let {
        runCatching { EnvelopeType.valueOf(it) }.getOrDefault(EnvelopeType.SPENDING)
    }

    @TypeConverter
    fun fromTradeType(value: TradeType?): String? = value?.name

    @TypeConverter
    fun toTradeType(value: String?): TradeType? = value?.let {
        runCatching { TradeType.valueOf(it) }.getOrDefault(TradeType.BUY)
    }

    @TypeConverter
    fun fromTradeStatus(value: TradeStatus?): String? = value?.name

    @TypeConverter
    fun toTradeStatus(value: String?): TradeStatus? = value?.let {
        runCatching { TradeStatus.valueOf(it) }.getOrDefault(TradeStatus.CLOSED)
    }

    @TypeConverter
    fun fromStagedTriageBucket(value: StagedTriageBucket?): String? = value?.name

    @TypeConverter
    fun toStagedTriageBucket(value: String?): StagedTriageBucket? = value?.let {
        runCatching { StagedTriageBucket.valueOf(it) }.getOrDefault(StagedTriageBucket.SANDBOX_GENERAL)
    }

    @TypeConverter
    fun fromStatementMatchSource(value: StatementMatchSource?): String? = value?.name

    @TypeConverter
    fun toStatementMatchSource(value: String?): StatementMatchSource? = value?.let {
        runCatching { StatementMatchSource.valueOf(it) }.getOrDefault(StatementMatchSource.NONE)
    }

    @TypeConverter
    fun fromNarrationQuality(value: NarrationQuality?): String? = value?.name

    @TypeConverter
    fun toNarrationQuality(value: String?): NarrationQuality? = value?.let {
        runCatching { NarrationQuality.valueOf(it) }.getOrDefault(NarrationQuality.CLEAR)
    }
}
