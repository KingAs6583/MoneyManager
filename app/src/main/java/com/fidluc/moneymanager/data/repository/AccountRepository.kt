package com.fidluc.moneymanager.data.repository

import androidx.compose.runtime.Immutable
import com.fidluc.moneymanager.core.utils.toStandardizedName
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Data tree node representing a parent account or category and its nested child sub-categories.
 */
@Immutable
data class AccountTreeNode(
    val accountId: Long,
    val name: String,
    val type: AccountType,
    val subType: AccountSubType,
    val parentId: Long?,
    val directBalance: Double,
    val groupTotalBalance: Double,
    val includeInNetWorth: Boolean = true,
    val displayPercentage: Double = 100.0,
    val children: List<AccountTreeNode> = emptyList()
)

/**
 * Clean, high-performance repository for accounts, hierarchical categories, and balance streams.
 * Reuses native SQLite tuples to avoid unnecessary heap allocations and minimize GC pressure.
 */
class AccountRepository(
    private val accountDao: AccountDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    fun observeAllActiveAccounts(): Flow<List<AccountEntity>> =
        try {
            accountDao.observeAllActiveAccounts()
                .distinctUntilChanged()
                .catch { emit(emptyList()) }
        } catch (_: Exception) {
            flowOf(emptyList())
        }

    fun observeArchivedAccounts(): Flow<List<AccountEntity>> =
        try {
            accountDao.observeArchivedAccounts()
                .distinctUntilChanged()
                .catch { emit(emptyList()) }
        } catch (_: Exception) {
            flowOf(emptyList())
        }

    fun observeAllAccountsIncludingArchived(): Flow<List<AccountEntity>> =
        try {
            accountDao.observeAllAccountsIncludingArchived()
                .distinctUntilChanged()
                .catch { emit(emptyList()) }
        } catch (_: Exception) {
            flowOf(emptyList())
        }

    fun observeAccount(id: Long): Flow<AccountEntity?> =
        try {
            accountDao.observeAccountById(id)
                .distinctUntilChanged()
                .catch { emit(null) }
        } catch (_: Exception) {
            flowOf(null)
        }

    fun observeAccountsByType(type: AccountType): Flow<List<AccountEntity>> =
        try {
            accountDao.observeAccountsByType(type)
                .distinctUntilChanged()
                .catch { emit(emptyList()) }
        } catch (_: Exception) {
            flowOf(emptyList())
        }

    fun observeSubAccounts(parentId: Long): Flow<List<AccountEntity>> =
        try {
            accountDao.observeSubAccounts(parentId)
                .distinctUntilChanged()
                .catch { emit(emptyList()) }
        } catch (_: Exception) {
            flowOf(emptyList())
        }

    fun observeAccountAndChildrenIncludingArchived(accountId: Long): Flow<List<AccountEntity>> =
        try {
            accountDao.observeAccountAndChildrenIncludingArchived(accountId)
                .distinctUntilChanged()
                .catch { emit(emptyList()) }
        } catch (_: Exception) {
            flowOf(emptyList())
        }

    fun observeAccountBalances(): Flow<List<AccountBalanceTuple>> =
        try {
            accountDao.observeAllAccountBalances()
                .distinctUntilChanged()
                .catch { emit(emptyList()) }
        } catch (_: Exception) {
            flowOf(emptyList())
        }

    fun observeAccountBalance(accountId: Long): Flow<AccountBalanceTuple?> =
        try {
            accountDao.observeAccountBalanceById(accountId)
                .distinctUntilChanged()
                .catch { emit(null) }
        } catch (_: Exception) {
            flowOf(null)
        }

    /**
     * Reactive stream providing a nested parent-child account/category tree.
     * Calculates the group total balance (parent balance + sum of all child sub-category balances).
     */
    fun observeHierarchicalTree(targetType: AccountType? = null): Flow<List<AccountTreeNode>> =
        combine(
            accountDao.observeAllActiveAccounts(),
            accountDao.observeAllAccountBalances()
        ) { entities, balances ->
            val balanceMap = balances.associateBy { it.accountId }

            val filteredEntities = if (targetType != null) {
                entities.filter { it.type == targetType }
            } else {
                entities
            }

            val idSet = filteredEntities.mapTo(HashSet()) { it.id }
            val childrenByParent =
                filteredEntities.filter { it.parentId != null }.groupBy { it.parentId }

            fun buildNode(entity: AccountEntity, ancestors: Set<Long>): AccountTreeNode {
                val directBal = balanceMap[entity.id]?.currentBalance ?: 0.0
                val nextAncestors = ancestors + entity.id
                val childNodes = (childrenByParent[entity.id] ?: emptyList())
                    .filter { it.id !in nextAncestors }
                    .map { child -> buildNode(child, nextAncestors) }
                val totalGroupBal = directBal + childNodes.sumOf { it.groupTotalBalance }

                return AccountTreeNode(
                    accountId = entity.id,
                    name = entity.name,
                    type = entity.type,
                    subType = entity.subType,
                    parentId = entity.parentId,
                    directBalance = directBal,
                    groupTotalBalance = totalGroupBal,
                    includeInNetWorth = entity.includeInNetWorth,
                    displayPercentage = entity.displayPercentage,
                    children = childNodes
                )
            }

            val roots = filteredEntities.filter { it.parentId == null || it.parentId !in idSet }
            roots.map { root -> buildNode(root, emptySet()) }
        }.distinctUntilChanged().flowOn(ioDispatcher)

    fun observeNetWorth(): Flow<Double> =
        accountDao.observeNetWorth().distinctUntilChanged()

    fun observeTotalLiquidCash(): Flow<Double> =
        accountDao.observeTotalLiquidCash().distinctUntilChanged().flowOn(ioDispatcher)

    suspend fun getAccountById(id: Long): AccountEntity? = withContext(ioDispatcher) {
        accountDao.getAccountById(id)
    }

    suspend fun getAccountByName(name: String): AccountEntity? = withContext(ioDispatcher) {
        accountDao.getAccountByName(name)
    }

    suspend fun createAccount(
        name: String,
        type: AccountType,
        subType: AccountSubType,
        parentId: Long? = null,
        currency: String = "INR",
        includeInNetWorth: Boolean = true,
        displayPercentage: Double = 100.0,
        defaultEnvelopeId: Long? = null,
        defaultAssetId: Long? = null
    ): Long = withContext(ioDispatcher) {
        try {
            accountDao.insertAccount(
                AccountEntity(
                    name = name.toStandardizedName(),
                    type = type,
                    subType = subType,
                    parentId = parentId,
                    currency = currency,
                    includeInNetWorth = includeInNetWorth,
                    displayPercentage = displayPercentage,
                    defaultEnvelopeId = defaultEnvelopeId,
                    defaultAssetId = defaultAssetId
                )
            )
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            throw IllegalArgumentException("An account/category with this name already exists.")
        }
    }

    suspend fun updateAccount(account: AccountEntity) = withContext(ioDispatcher) {
        try {
            accountDao.updateAccount(
                account.copy(
                    name = account.name.toStandardizedName(),
                    notes = account.notes.trim(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            throw IllegalArgumentException("An account/category with this name already exists.")
        }
    }

    suspend fun archiveAccount(account: AccountEntity) = withContext(ioDispatcher) {
        val now = System.currentTimeMillis()
        accountDao.archiveAccountWithChildren(account.id, now)
    }

    suspend fun restoreAccount(account: AccountEntity) = withContext(ioDispatcher) {
        val now = System.currentTimeMillis()
        accountDao.restoreAccountHierarchy(
            accountId = account.id,
            parentId = account.parentId,
            now = now
        )
    }

    fun observeCreditCardUtilization(): Flow<List<CreditCardUtilizationTuple>> =
        accountDao.observeCreditCardUtilization().distinctUntilChanged()

    fun observeNetWorthCreditCardUtilization(): Flow<List<CreditCardUtilizationTuple>> =
        accountDao.observeNetWorthCreditCardUtilization().distinctUntilChanged()

    fun observeCategorySpendingForPeriod(
        categoryId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<Double> =
        accountDao.observeCategorySpendingForPeriod(categoryId, startTime, endTime)
            .distinctUntilChanged()
            .flowOn(ioDispatcher)

    fun observeTotalExpenseForPeriod(startTime: Long, endTime: Long): Flow<Double> =
        accountDao.observeTotalExpenseForPeriod(startTime, endTime)
            .distinctUntilChanged()
            .flowOn(ioDispatcher)

    fun observeSubcategorySpendingForPeriod(
        parentId: Long,
        startTime: Long,
        endTime: Long
    ): Flow<List<com.fidluc.moneymanager.data.database.model.SubcategorySpendingTuple>> =
        accountDao.observeSubcategorySpendingForPeriod(parentId, startTime, endTime)
            .distinctUntilChanged()
            .flowOn(ioDispatcher)

    suspend fun getAccountByNameAndTypeIncludingArchived(
        name: String,
        type: AccountType
    ): AccountEntity? = withContext(ioDispatcher) {
        accountDao.getAccountByNameAndTypeIncludingArchived(name, type)
    }

    suspend fun getOrCreateAdvanceTaxAccount(currency: String = "INR"): AccountEntity =
        withContext(ioDispatcher) {
            val isTaxReceivable: (AccountEntity) -> Boolean = {
                it.type == AccountType.ASSET && it.subType == AccountSubType.RECEIVABLE
            }
            val existing =
                accountDao.getAccountByNameAndTypeIncludingArchived(
                    "Advance Tax",
                    AccountType.ASSET
                )
                    ?.takeIf(isTaxReceivable)
                    ?: accountDao.getAccountByNameAndTypeIncludingArchived(
                        "Advance / Estimated Tax",
                        AccountType.ASSET
                    )?.takeIf(isTaxReceivable)
                    ?: accountDao.getAccountByNameAndTypeIncludingArchived(
                        "Advance Tax Paid",
                        AccountType.ASSET
                    )?.takeIf(isTaxReceivable)
                    ?: accountDao.getAccountById(8L)?.takeIf(isTaxReceivable)
            if (existing != null) {
                if (!existing.isActive) {
                    val reactivated = existing.copy(
                        isActive = true,
                        updatedAt = System.currentTimeMillis()
                    )
                    accountDao.updateAccount(reactivated)
                    return@withContext reactivated
                }
                return@withContext existing
            }
            val newId = createAccount(
                name = "Advance / Estimated Tax",
                type = AccountType.ASSET,
                subType = AccountSubType.RECEIVABLE,
                currency = currency,
                includeInNetWorth = true
            )
            accountDao.getAccountById(newId)
                ?: error("Failed to retrieve created Advance / Estimated Tax account")
        }

}

