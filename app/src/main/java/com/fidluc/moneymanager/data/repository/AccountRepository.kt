package com.fidluc.moneymanager.data.repository

import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.entity.AccountEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.CreditCardUtilizationTuple
import com.fidluc.moneymanager.core.utils.toStandardizedName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Data tree node representing a parent account or category and its nested child sub-categories.
 */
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
        accountDao.observeAllActiveAccounts()

    fun observeAccount(id: Long): Flow<AccountEntity?> =
        accountDao.observeAccountById(id)

    fun observeAccountsByType(type: AccountType): Flow<List<AccountEntity>> =
        accountDao.observeAccountsByType(type)

    fun observeSubAccounts(parentId: Long): Flow<List<AccountEntity>> =
        accountDao.observeSubAccounts(parentId)

    fun observeAccountBalances(): Flow<List<AccountBalanceTuple>> =
        accountDao.observeAllAccountBalances()

    fun observeAccountBalance(accountId: Long): Flow<AccountBalanceTuple?> =
        accountDao.observeAccountBalanceById(accountId)

    /**
     * Reactive stream providing a nested parent-child account/category tree.
     * Calculates the group total balance (parent balance + sum of all child sub-category balances).
     */
    fun observeHierarchicalTree(targetType: AccountType? = null): Flow<List<AccountTreeNode>> = combine(
        accountDao.observeAllActiveAccounts(),
        accountDao.observeAllAccountBalances()
    ) { entities, balances ->
        val balanceMap = balances.associateBy { it.accountId }

        val filteredEntities = if (targetType != null) {
            entities.filter { it.type == targetType }
        } else {
            entities
        }

        val parents = filteredEntities.filter { it.parentId == null }
        val childrenByParent = filteredEntities.filter { it.parentId != null }.groupBy { it.parentId }

        parents.map { parent ->
            val directBal = balanceMap[parent.id]?.currentBalance ?: 0.0
            val childEntities = childrenByParent[parent.id] ?: emptyList()

            val childNodes = childEntities.map { child ->
                val childBal = balanceMap[child.id]?.currentBalance ?: 0.0
                AccountTreeNode(
                    accountId = child.id,
                    name = child.name,
                    type = child.type,
                    subType = child.subType,
                    parentId = child.parentId,
                    directBalance = childBal,
                    groupTotalBalance = childBal,
                    includeInNetWorth = child.includeInNetWorth,
                    displayPercentage = child.displayPercentage,
                    children = emptyList()
                )
            }

            val totalGroupBal = directBal + childNodes.sumOf { it.directBalance }

            AccountTreeNode(
                accountId = parent.id,
                name = parent.name,
                type = parent.type,
                subType = parent.subType,
                parentId = null,
                directBalance = directBal,
                groupTotalBalance = totalGroupBal,
                includeInNetWorth = parent.includeInNetWorth,
                displayPercentage = parent.displayPercentage,
                children = childNodes
            )
        }
    }.flowOn(ioDispatcher)

    fun observeNetWorth(): Flow<Double> =
        accountDao.observeNetWorth()

    fun observeTotalLiquidCash(): Flow<Double> =
        accountDao.observeTotalLiquidCash().flowOn(ioDispatcher)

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
        displayPercentage: Double = 100.0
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
                    displayPercentage = displayPercentage
                )
            )
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            throw IllegalArgumentException("An account/category with this name already exists.")
        }
    }

    suspend fun updateAccount(account: AccountEntity) = withContext(ioDispatcher) {
        accountDao.updateAccount(account)
    }

    suspend fun archiveAccount(account: AccountEntity) = withContext(ioDispatcher) {
        accountDao.updateAccount(account.copy(isActive = false))
    }

    fun observeActiveAccountCount(): Flow<Int> = accountDao.observeActiveAccountCount()

    fun observeCreditCardUtilization(): Flow<List<CreditCardUtilizationTuple>> =
        accountDao.observeCreditCardUtilization()
}
