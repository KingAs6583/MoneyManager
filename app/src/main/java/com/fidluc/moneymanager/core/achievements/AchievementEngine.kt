package com.fidluc.moneymanager.core.achievements

import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.AssetDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * High-performance, zero-bloat achievement and financial milestone evaluation engine.
 * Computes streaks with a 36-hour grace window, evaluates balance/debt/investing milestones,
 * and queues celebrations at the root level without feature gatekeeping.
 */
class AchievementEngine(
    private val appConfigDataStore: AppConfigDataStore,
    private val appSettingsDataStore: AppSettingsDataStore,
    private val accountDao: AccountDao,
    private val debtLoanDao: DebtLoanDao,
    private val investmentTradeDao: InvestmentTradeDao,
    private val assetDao: AssetDao,
    private val ledgerDao: LedgerDao,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun getTodayDateString(): String = synchronized(dateFormat) {
        dateFormat.format(Date())
    }

    private fun parseDateSafe(dateStr: String): Date? = synchronized(dateFormat) {
        runCatching { dateFormat.parse(dateStr) }.getOrNull()
    }

    private val _pendingCelebrationState = MutableStateFlow<AchievementBadge?>(null)
    val pendingCelebrationState: StateFlow<AchievementBadge?> =
        _pendingCelebrationState.asStateFlow()

    val isTodayLoggedFlow: Flow<Boolean> = appConfigDataStore.lastStreakDateFlow.map { lastDate ->
        lastDate != null && lastDate == getTodayDateString()
    }

    /**
     * Evaluates daily active tracking streak with a 36-hour grace period.
     * Automatically unlocks FIRST_STEP on Day 1 for instant verification once onboarding is completed.
     */
    suspend fun evaluateDailyStreak(): AchievementBadge? = withContext(dispatcher) {
        val isOnboardingCompleted = appConfigDataStore.isOnboardingCompletedFlow.first()
        if (!isOnboardingCompleted) {
            return@withContext null
        }

        // Streak requires active financial tracking: at least 1 non-voided transaction in the ledger
        val txCount = runCatching { ledgerDao.getTransactionCount() }.getOrDefault(0)
        if (txCount == 0) {
            return@withContext null
        }

        val todayStr = getTodayDateString()
        val nowMs = System.currentTimeMillis()

        val lastDateStr = appConfigDataStore.lastStreakDateFlow.first()
        val currentStreak = appConfigDataStore.currentStreakDaysFlow.first()
        val longestStreak = appConfigDataStore.longestStreakDaysFlow.first()

        var newStreak = currentStreak
        var newLongest = longestStreak

        if (lastDateStr == null) {
            // Day 1 First Run with actual transactions: initialize streak and unlock FIRST_STEP
            newStreak = 1
            newLongest = maxOf(1, longestStreak)
            appConfigDataStore.updateStreak(1, newLongest, todayStr, nowMs)
            return@withContext unlockAndQueueCelebration(AchievementBadge.FIRST_STEP)
        } else if (todayStr == lastDateStr) {
            // Already counted for today; update timestamp
            appConfigDataStore.updateStreak(currentStreak, longestStreak, todayStr, nowMs)
        } else {
            // New day: evaluate consecutive calendar days
            val daysBetween = runCatching {
                val tDate = parseDateSafe(todayStr)
                val lDate = lastDateStr.let { parseDateSafe(it) }
                if (tDate != null && lDate != null) {
                    Math.round((tDate.time - lDate.time).toDouble() / (1000.0 * 60 * 60 * 24))
                } else null
            }.getOrNull()

            if (daysBetween == 1L) {
                // Exactly yesterday: consecutive streak continues!
                newStreak = currentStreak + 1
                newLongest = maxOf(newStreak, longestStreak)
            } else if (daysBetween != null && daysBetween > 1L) {
                // Missed one or more calendar days: reset to 1
                newStreak = 1
            } else {
                // Fallback to grace window if date parsing fails
                val lastTimestamp = appConfigDataStore.lastStreakTimestampFlow.first()
                val diffHours = (nowMs - lastTimestamp) / (1000 * 60 * 60)
                if (diffHours <= 36) {
                    newStreak = currentStreak + 1
                    newLongest = maxOf(newStreak, longestStreak)
                } else {
                    newStreak = 1
                }
            }
            appConfigDataStore.updateStreak(newStreak, newLongest, todayStr, nowMs)

            // Evaluate streak milestone unlocks
            val milestoneBadge = when {
                newStreak >= 365 -> AchievementBadge.STREAK_365
                newStreak >= 180 -> AchievementBadge.STREAK_180
                newStreak >= 100 -> AchievementBadge.STREAK_100
                newStreak >= 90 -> AchievementBadge.STREAK_90
                newStreak >= 30 -> AchievementBadge.STREAK_30
                newStreak >= 7 -> AchievementBadge.STREAK_7
                else -> null
            }

            if (milestoneBadge != null) {
                val unlocked = unlockAndQueueCelebration(milestoneBadge)
                if (unlocked != null) return@withContext unlocked
            }
        }

        // Check if FIRST_STEP needs to be unlocked based on ledger records
        val unlockedBadges = appConfigDataStore.unlockedBadgesFlow.first()
        if (!unlockedBadges.contains(AchievementBadge.FIRST_STEP.name)) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.FIRST_STEP)
            if (unlocked != null) return@withContext unlocked
        }

        null
    }

    /**
     * Evaluates real financial milestones across accounts, debts, and investments.
     */
    suspend fun evaluateFinancialMilestones(): AchievementBadge? = withContext(dispatcher) {
        val isOnboardingCompleted = appConfigDataStore.isOnboardingCompletedFlow.first()
        if (!isOnboardingCompleted) {
            return@withContext null
        }

        val unlockedBadges = appConfigDataStore.unlockedBadgesFlow.first()

        // 1. Vault Guardian: Biometrics enabled
        val biometricLock = appSettingsDataStore.biometricLockFlow.first()
        if (biometricLock && !unlockedBadges.contains(AchievementBadge.VAULT_GUARDIAN.name)) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.VAULT_GUARDIAN)
            if (unlocked != null) return@withContext unlocked
        }

        // 2. Liquid Reserves: Safety Net & Rainy Day Fortress
        val accounts = runCatching { accountDao.getAllAccounts() }.getOrDefault(emptyList())
        val balances =
            runCatching { accountDao.observeAllAccountBalances().first() }.getOrDefault(emptyList())
        val liquidBalance = balances.filter { tuple ->
            tuple.accountType == AccountType.ASSET &&
                    (tuple.accountSubType == AccountSubType.BANK ||
                            tuple.accountSubType == AccountSubType.CASH)
        }.sumOf { it.currentBalance }

        // Standard emergency fund baseline: 25,000 currency units per month or positive liquid cash
        if (liquidBalance >= 25000.0 && !unlockedBadges.contains(AchievementBadge.SAFETY_NET.name)) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.SAFETY_NET)
            if (unlocked != null) return@withContext unlocked
        }
        if (liquidBalance >= 75000.0 && !unlockedBadges.contains(AchievementBadge.RAINY_DAY_FORTRESS.name)) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.RAINY_DAY_FORTRESS)
            if (unlocked != null) return@withContext unlocked
        }

        // 3. Debt Slasher & Zero Debt Nirvana
        val activeDebts = runCatching {
            debtLoanDao.observeDebtsByStatus(DebtStatus.ACTIVE).first()
        }.getOrDefault(emptyList())
        val settledDebts = runCatching {
            debtLoanDao.observeDebtsByStatus(DebtStatus.SETTLED).first()
        }.getOrDefault(emptyList())
        if (settledDebts.isNotEmpty() && !unlockedBadges.contains(AchievementBadge.DEBT_SLASHER.name)) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.DEBT_SLASHER)
            if (unlocked != null) return@withContext unlocked
        }
        if (settledDebts.isNotEmpty() && activeDebts.isEmpty() && !unlockedBadges.contains(
                AchievementBadge.ZERO_DEBT_NIRVANA.name
            )
        ) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.ZERO_DEBT_NIRVANA)
            if (unlocked != null) return@withContext unlocked
        }

        // 4. Investing Milestones
        val trades =
            runCatching { investmentTradeDao.observeAllTrades().first() }.getOrDefault(emptyList())
        if (trades.isNotEmpty() && !unlockedBadges.contains(AchievementBadge.WALL_STREET_PIONEER.name)) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.WALL_STREET_PIONEER)
            if (unlocked != null) return@withContext unlocked
        }

        val hasFixedIncome =
            trades.any { it.assetType == "FIXED_DEPOSIT" || it.assetType == "BOND" }
        if (hasFixedIncome && !unlockedBadges.contains(AchievementBadge.COMPOUNDER.name)) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.COMPOUNDER)
            if (unlocked != null) return@withContext unlocked
        }

        val assets =
            runCatching { assetDao.observeAssetsByStatus().first() }.getOrDefault(emptyList())
        val hasEquities = trades.any { it.assetType == "EQUITY" || it.assetType == "MUTUAL_FUND" }
        val hasPhysical = assets.isNotEmpty()
        if (hasEquities && hasFixedIncome && hasPhysical && !unlockedBadges.contains(
                AchievementBadge.MULTI_ASSET_ALLOCATOR.name
            )
        ) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.MULTI_ASSET_ALLOCATOR)
            if (unlocked != null) return@withContext unlocked
        }

        null
    }

    /**
     * Unlocks badge in DataStore and queues it for the root celebration dialog.
     */
    private suspend fun unlockAndQueueCelebration(badge: AchievementBadge): AchievementBadge? {
        val unlockedBadges = appConfigDataStore.unlockedBadgesFlow.first()
        val alreadyUnlocked = unlockedBadges.contains(badge.name)
        appConfigDataStore.unlockBadge(badge.name)

        val celebrationsEnabled = appSettingsDataStore.milestoneCelebrationsEnabledFlow.first()
        val celebratedBadges = appConfigDataStore.celebratedBadgesFlow.first()

        if (!alreadyUnlocked && celebrationsEnabled && !celebratedBadges.contains(badge.name)) {
            _pendingCelebrationState.value = badge
            return badge
        }
        return null
    }

    /**
     * Dismisses the active celebration and marks it celebrated in DataStore.
     */
    suspend fun dismissCelebration(badge: AchievementBadge) = withContext(dispatcher) {
        appConfigDataStore.markBadgeCelebrated(badge.name)
        if (_pendingCelebrationState.value == badge) {
            _pendingCelebrationState.value = null
        }
    }

    /**
     * Instantly pushes a celebration dialog for manual testing and verification.
     */
    fun simulateTestCelebration(badge: AchievementBadge = AchievementBadge.FIRST_STEP) {
        _pendingCelebrationState.value = badge
    }

    /**
     * Observes all 14 badges with live progress for the Trophy Cabinet screen.
     */
    fun observeAllAchievements(): Flow<List<AchievementItem>> {
        return combine(
            appConfigDataStore.unlockedBadgesFlow,
            appConfigDataStore.currentStreakDaysFlow,
            accountDao.observeAllAccountBalances(),
            debtLoanDao.observeAllDebts(),
            investmentTradeDao.observeAllTrades()
        ) { unlockedSet, streakDays, balances, debts, trades ->
            val liquidBalance = balances.filter { tuple ->
                tuple.accountType == AccountType.ASSET &&
                        (tuple.accountSubType == AccountSubType.BANK ||
                                tuple.accountSubType == AccountSubType.CASH)
            }.sumOf { it.currentBalance }

            val settledCount = debts.count { it.status == DebtStatus.SETTLED }
            val activeDebtCount = debts.count { it.status == DebtStatus.ACTIVE }

            AchievementBadge.entries.map { badge ->
                val isUnlocked = unlockedSet.contains(badge.name)
                val (current, target) = when (badge) {
                    AchievementBadge.FIRST_STEP -> Pair(if (isUnlocked) 1.0 else 0.0, 1.0)
                    AchievementBadge.STREAK_7 -> Pair(streakDays.toDouble(), 7.0)
                    AchievementBadge.STREAK_30 -> Pair(streakDays.toDouble(), 30.0)
                    AchievementBadge.STREAK_90 -> Pair(streakDays.toDouble(), 90.0)
                    AchievementBadge.STREAK_100 -> Pair(streakDays.toDouble(), 100.0)
                    AchievementBadge.STREAK_180 -> Pair(streakDays.toDouble(), 180.0)
                    AchievementBadge.STREAK_365 -> Pair(streakDays.toDouble(), 365.0)
                    AchievementBadge.VAULT_GUARDIAN -> Pair(if (isUnlocked) 1.0 else 0.0, 1.0)
                    AchievementBadge.SAFETY_NET -> Pair(liquidBalance, 25000.0)
                    AchievementBadge.RAINY_DAY_FORTRESS -> Pair(liquidBalance, 75000.0)
                    AchievementBadge.ENVELOPE_MASTER -> Pair(if (isUnlocked) 1.0 else 0.0, 1.0)
                    AchievementBadge.DEBT_SLASHER -> Pair(settledCount.toDouble(), 1.0)
                    AchievementBadge.ZERO_DEBT_NIRVANA -> Pair(
                        if (settledCount > 0 && activeDebtCount == 0) 1.0 else 0.0,
                        1.0
                    )

                    AchievementBadge.WALL_STREET_PIONEER -> Pair(trades.size.toDouble(), 1.0)
                    AchievementBadge.COMPOUNDER -> Pair(
                        if (trades.any { it.assetType == "FIXED_DEPOSIT" || it.assetType == "BOND" }) 1.0 else 0.0,
                        1.0
                    )

                    AchievementBadge.LONG_TERM_BELIEVER -> Pair(
                        if (isUnlocked) 180.0 else 0.0,
                        180.0
                    )

                    AchievementBadge.MULTI_ASSET_ALLOCATOR -> Pair(
                        if (isUnlocked) 3.0 else 0.0,
                        3.0
                    )
                }

                val ratio = if (target > 0.0) {
                    (current / target).toFloat().coerceIn(0.0f, 1.0f)
                } else 0.0f

                AchievementItem(
                    badge = badge,
                    title = badge.title,
                    description = badge.description,
                    category = badge.category,
                    tier = badge.tier,
                    isUnlocked = isUnlocked,
                    unlockedAt = null,
                    currentProgress = current,
                    targetProgress = target,
                    progressRatio = ratio
                )
            }
        }
    }

    suspend fun forceSetStreak(days: Int) = withContext(dispatcher) {
        val today = getTodayDateString()
        val nowMs = System.currentTimeMillis()
        val longest = maxOf(days, appConfigDataStore.longestStreakDaysFlow.first())
        appConfigDataStore.updateStreak(days, longest, today, nowMs)
    }

    suspend fun unlockAllBadges() = withContext(dispatcher) {
        val allKeys = AchievementBadge.entries.map { it.name }.toSet()
        appConfigDataStore.setUnlockedBadges(allKeys)
    }

    suspend fun lockAllBadges() = withContext(dispatcher) {
        appConfigDataStore.setUnlockedBadges(emptySet())
    }

    suspend fun resetCelebratedBadges() = withContext(dispatcher) {
        appConfigDataStore.setCelebratedBadges(emptySet())
    }

    suspend fun resetAllMilestones() = withContext(dispatcher) {
        appConfigDataStore.resetMilestones()
        _pendingCelebrationState.value = null
    }
}

