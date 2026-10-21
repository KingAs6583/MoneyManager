package com.fidluc.moneymanager.feature.investments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fidluc.moneymanager.data.repository.AccountRepository
import com.fidluc.moneymanager.data.repository.AssetRepository
import com.fidluc.moneymanager.data.repository.InvestmentRepository
import com.fidluc.moneymanager.data.repository.TransactionRepository
import com.fidluc.moneymanager.database.entity.DepreciationScheduleEntity
import com.fidluc.moneymanager.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.database.entity.JournalEntryEntity
import com.fidluc.moneymanager.database.entity.LedgerEntryEntity
import com.fidluc.moneymanager.database.model.AccountSubType
import com.fidluc.moneymanager.database.model.AccountType
import com.fidluc.moneymanager.database.model.AssetBookValueTuple
import com.fidluc.moneymanager.database.model.AssetCategory
import com.fidluc.moneymanager.database.model.DepreciationMethod
import com.fidluc.moneymanager.database.model.EntryType
import com.fidluc.moneymanager.database.model.IntentTag
import com.fidluc.moneymanager.database.model.JournalWithLegs
import com.fidluc.moneymanager.database.model.SourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel managing dual-intent investment portfolio holdings (LONG_TERM vs TRADING),
 * valuations, corporate actions, and capitalized asset depreciation amortization runs.
 */
class InvestmentsViewModel(
    private val investmentRepository: InvestmentRepository,
    private val assetRepository: AssetRepository,
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository
) : ViewModel() {

    private val _userMessage = MutableStateFlow<String?>(null)

    private data class InvestmentFlowData(
        val longTerm: List<InvestmentPositionEntity>,
        val trading: List<InvestmentPositionEntity>,
        val totalVal: Double,
        val pnl: Double
    )

    private data class AssetFlowData(
        val assets: List<AssetBookValueTuple>,
        val pending: List<DepreciationScheduleEntity>,
        val msg: String?
    )

    private val investmentFlow = combine(
        investmentRepository.observePositionsByIntent(IntentTag.LONG_TERM),
        investmentRepository.observePositionsByIntent(IntentTag.TRADING),
        investmentRepository.observeTotalPortfolioValue(),
        investmentRepository.observeTotalUnrealizedPnl()
    ) { lt, tr, totalVal, pnl ->
        InvestmentFlowData(lt, tr, totalVal, pnl)
    }

    private val assetFlow = combine(
        assetRepository.observeAssetBookValues(),
        assetRepository.observePendingDepreciation(),
        _userMessage
    ) { assets, pending, msg ->
        AssetFlowData(assets, pending, msg)
    }

    private data class NetWorthFlowData(
        val netWorth: Double,
        val totalAssets: Double,
        val totalLiabilities: Double,
        val creditCards: List<com.fidluc.moneymanager.database.model.CreditCardUtilizationTuple>,
        val liabilityNodes: List<com.fidluc.moneymanager.data.repository.AccountTreeNode>,
        val assetNodes: List<com.fidluc.moneymanager.data.repository.AccountTreeNode>
    )

    private val netWorthFlow = combine(
        accountRepository.observeNetWorth(),
        accountRepository.observeHierarchicalTree(AccountType.ASSET),
        accountRepository.observeHierarchicalTree(AccountType.LIABILITY),
        accountRepository.observeCreditCardUtilization()
    ) { nw, assets, liabilities, cards ->
        val assetSum = assets.sumOf { it.directBalance }
        val liabilitySum = liabilities.sumOf { it.directBalance }
        NetWorthFlowData(
            netWorth = nw,
            totalAssets = assetSum,
            totalLiabilities = liabilitySum,
            creditCards = cards,
            liabilityNodes = liabilities,
            assetNodes = assets
        )
    }

    val uiState: StateFlow<InvestmentsUiState> = combine(
        investmentFlow,
        assetFlow,
        netWorthFlow
    ) { inv, ast, nwData ->
        InvestmentsUiState(
            netWorth = nwData.netWorth,
            totalAssets = nwData.totalAssets + ast.assets.sumOf { it.netBookValue } + inv.totalVal,
            totalLiabilities = nwData.totalLiabilities,
            creditCards = nwData.creditCards,
            liabilityAccounts = nwData.liabilityNodes,
            assetAccounts = nwData.assetNodes,
            longTermPositions = inv.longTerm,
            tradingPositions = inv.trading,
            totalPortfolioValue = inv.totalVal,
            totalUnrealizedPnl = inv.pnl,
            capitalizedAssets = ast.assets,
            pendingDepreciationReviews = ast.pending,
            isLoading = false,
            userMessage = ast.msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = InvestmentsUiState()
    )

    fun addSecurityPosition(
        symbol: String,
        name: String,
        assetType: String,
        intentTag: IntentTag,
        quantity: Double,
        buyPrice: Double,
        currentPrice: Double
    ) {
        viewModelScope.launch {
            try {
                // Ensure brokerage asset account exists
                var accounts = accountRepository.observeAccountsByType(AccountType.ASSET)
                val brokerageAccount = accountRepository.createAccount(
                    name = "Brokerage ($symbol)",
                    type = AccountType.ASSET,
                    subType = AccountSubType.BROKERAGE
                )

                investmentRepository.addPosition(
                    accountId = brokerageAccount,
                    symbol = symbol,
                    name = name,
                    assetType = assetType,
                    intentTag = intentTag,
                    quantity = quantity,
                    averageBuyPrice = buyPrice,
                    currentPrice = currentPrice
                )
                _userMessage.value = "Security $symbol added to portfolio."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to add security"
            }
        }
    }

    fun updateSecurityPrice(positionId: Long, newPrice: Double) {
        viewModelScope.launch {
            try {
                investmentRepository.updatePrice(positionId, newPrice)
                _userMessage.value = "Market price updated."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to update price"
            }
        }
    }

    /**
     * Capitalize a physical asset with The Gold Rule separation of base cost vs frictional costs.
     */
    fun registerCapitalizedAsset(
        name: String,
        category: AssetCategory,
        baseCost: Double,
        frictionalCost: Double,
        usefulLifeMonths: Int,
        salvageValue: Double,
        quantity: Double = 1.0,
        unit: String = "UNITS",
        purity: String = ""
    ) {
        viewModelScope.launch {
            try {
                val assetAccount = accountRepository.createAccount(
                    name = name.trim(),
                    type = AccountType.ASSET,
                    subType = AccountSubType.PHYSICAL_ASSET
                )

                val method = if (category == AssetCategory.GOLD) DepreciationMethod.NONE else DepreciationMethod.STRAIGHT_LINE
                val effectiveLife = if (category == AssetCategory.GOLD) 0 else usefulLifeMonths

                assetRepository.registerAssetWithSchedules(
                    accountId = assetAccount,
                    assetName = name.trim(),
                    category = category,
                    purchaseDate = System.currentTimeMillis(),
                    purchaseCost = baseCost,
                    frictionalCost = frictionalCost,
                    salvageValue = salvageValue,
                    usefulLifeMonths = effectiveLife,
                    depreciationMethod = method,
                    quantity = quantity,
                    unit = unit,
                    purity = purity
                )
                _userMessage.value = if (category == AssetCategory.GOLD) "Bullion asset \"$name\" registered." else "Asset \"$name\" capitalized with depreciation schedule."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to register asset"
            }
        }
    }

    /**
     * User reviews and approves monthly scheduled depreciation per the grill-me decision:
     * Posts the double-entry journal entry (Depreciation Expense Dr, Asset Cr) and marks schedule executed.
     */
    fun approveDepreciation(schedule: DepreciationScheduleEntity) {
        viewModelScope.launch {
            try {
                val expenseAccount = accountRepository.createAccount(
                    name = "Depreciation Expense",
                    type = AccountType.EXPENSE,
                    subType = AccountSubType.EXPENSE_CATEGORY
                )

                val asset = assetRepository.getAssetById(schedule.assetId)
                    ?: throw IllegalArgumentException("Asset not found")

                val journal = JournalEntryEntity(
                    timestamp = schedule.periodTimestamp,
                    description = "Monthly Depreciation: ${asset.assetName} (Month ${schedule.periodIndex})",
                    sourceType = SourceType.DEPRECIATION
                )

                val legs = listOf(
                    LedgerEntryEntity(journalId = 0, accountId = expenseAccount, amount = schedule.depreciationAmount, entryType = EntryType.DEBIT),
                    LedgerEntryEntity(journalId = 0, accountId = asset.accountId, amount = schedule.depreciationAmount, entryType = EntryType.CREDIT)
                )

                val journalId = transactionRepository.recordExpense(
                    amount = schedule.depreciationAmount,
                    fromAccountId = asset.accountId,
                    categoryAccountId = expenseAccount,
                    description = journal.description,
                    timestamp = schedule.periodTimestamp
                )

                assetRepository.markScheduleExecuted(schedule.id, journalId)
                _userMessage.value = "Depreciation posted for ${asset.assetName}."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "Failed to post depreciation"
            }
        }
    }

    fun observeAssetMaintenanceHistory(assetId: Long): Flow<List<JournalWithLegs>> =
        transactionRepository.observeTransactionsForAsset(assetId)

    fun clearMessage() {
        _userMessage.value = null
    }

    class Factory(
        private val investmentRepository: InvestmentRepository,
        private val assetRepository: AssetRepository,
        private val accountRepository: AccountRepository,
        private val transactionRepository: TransactionRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InvestmentsViewModel(
                investmentRepository,
                assetRepository,
                accountRepository,
                transactionRepository
            ) as T
        }
    }
}
