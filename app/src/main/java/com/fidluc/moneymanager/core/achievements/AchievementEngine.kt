package com.fidluc.moneymanager.core.achievements

import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.core.datastore.AppConfigDataStore
import com.fidluc.moneymanager.core.datastore.AppSettingsDataStore
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.dao.AccountDao
import com.fidluc.moneymanager.data.database.dao.AssetDao
import com.fidluc.moneymanager.data.database.dao.DebtLoanDao
import com.fidluc.moneymanager.data.database.dao.EnvelopeDao
import com.fidluc.moneymanager.data.database.dao.InvestmentDao
import com.fidluc.moneymanager.data.database.dao.InvestmentTradeDao
import com.fidluc.moneymanager.data.database.dao.LedgerDao
import com.fidluc.moneymanager.data.database.entity.AssetHoldingEntity
import com.fidluc.moneymanager.data.database.entity.DebtLoanEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentPositionEntity
import com.fidluc.moneymanager.data.database.entity.InvestmentTradeEntity
import com.fidluc.moneymanager.data.database.model.AccountBalanceTuple
import com.fidluc.moneymanager.data.database.model.AccountSubType
import com.fidluc.moneymanager.data.database.model.AccountType
import com.fidluc.moneymanager.data.database.model.DebtStatus
import com.fidluc.moneymanager.data.database.model.EnvelopeBalanceTuple
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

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
    private val envelopeDao: EnvelopeDao? = null,
    private val investmentDao: InvestmentDao? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private fun getTodayDateString(): String =
        DateUtils.formatDate(System.currentTimeMillis(), "yyyy-MM-dd", Locale.US)

    private fun parseDateSafe(dateStr: String): Date? {
        if (dateStr.length < 10 || dateStr[4] != '-' || dateStr[7] != '-') return null
        val year = dateStr.substring(0, 4).toIntOrNull() ?: return null
        val month = dateStr.substring(5, 7).toIntOrNull() ?: return null
        val day = dateStr.substring(8, 10).toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        return Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, 0, 0, 0)
        }.time
    }

    private val evaluationMutex = Mutex()
    private val engineScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val eventBus = MutableSharedFlow<AchievementEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val celebrationMutex = Mutex()
    private val celebrationQueue = ArrayDeque<AchievementBadge>()
    private val _pendingCelebrationState = MutableStateFlow<AchievementBadge?>(null)
    val pendingCelebrationState: StateFlow<AchievementBadge?> =
        _pendingCelebrationState.asStateFlow()

    init {
        engineScope.launch {
            eventBus.collect { event ->
                runCatching { onEvent(event) }
            }
        }
    }

    /**
     * Non-blocking event emission for ViewModels and app lifecycle hooks.
     */
    fun emitEvent(event: AchievementEvent) {
        eventBus.tryEmit(event)
    }

    /**
     * Serial, domain-scoped event handler that evaluates only the badges relevant to [event].
     */
    suspend fun onEvent(event: AchievementEvent): AchievementBadge? = withContext(dispatcher) {
        evaluationMutex.withLock {
            val isOnboardingCompleted = appConfigDataStore.isOnboardingCompletedFlow.first()
            if (!isOnboardingCompleted) {
                return@withContext null
            }

            val unlockedBadges = appConfigDataStore.unlockedBadgesFlow.first()
            var firstUnlocked: AchievementBadge? = null
            fun capture(badge: AchievementBadge?) {
                if (badge != null && firstUnlocked == null) {
                    firstUnlocked = badge
                }
            }

            when (event) {
                is AchievementEvent.TransactionSaved -> {
                    capture(evaluateDailyStreakInternal())
                    val refreshedUnlocked = appConfigDataStore.unlockedBadgesFlow.first()
                    capture(evaluateLiquidReserves(refreshedUnlocked))
                    if (event.hasEnvelope) {
                        capture(evaluateEnvelopeMaster(refreshedUnlocked))
                    }
                }

                is AchievementEvent.BiometricChanged -> {
                    if (event.enabled && !unlockedBadges.contains(AchievementBadge.VAULT_GUARDIAN.name)) {
                        capture(unlockAndQueueCelebration(AchievementBadge.VAULT_GUARDIAN))
                    }
                }

                is AchievementEvent.DebtUpdated -> {
                    capture(evaluateDebtMilestones(unlockedBadges))
                }

                is AchievementEvent.TradeRecorded -> {
                    capture(evaluateInvestmentMilestones(unlockedBadges, checkLongTerm = false))
                }

                is AchievementEvent.EnvelopeUpdated -> {
                    capture(evaluateEnvelopeMaster(unlockedBadges))
                }

                is AchievementEvent.DailyAppCheck -> {
                    capture(evaluateDailyStreakInternal())
                    val refreshedUnlocked = appConfigDataStore.unlockedBadgesFlow.first()
                    capture(evaluateInvestmentMilestones(refreshedUnlocked, checkLongTerm = true))
                }
            }

            firstUnlocked
        }
    }

    val isTodayLoggedFlow: Flow<Boolean> = appConfigDataStore.lastStreakDateFlow.map { lastDate ->
        lastDate != null && lastDate == getTodayDateString()
    }

    /**
     * Evaluates daily active tracking streak with a 36-hour grace period.
     * Automatically unlocks FIRST_STEP on Day 1 for instant verification once onboarding is completed.
     */
    suspend fun evaluateDailyStreak(): AchievementBadge? = withContext(dispatcher) {
        evaluationMutex.withLock {
            evaluateDailyStreakInternal()
        }
    }

    private suspend fun evaluateDailyStreakInternal(): AchievementBadge? {
        val isOnboardingCompleted = appConfigDataStore.isOnboardingCompletedFlow.first()
        if (!isOnboardingCompleted) {
            return null
        }

        // Streak requires active financial tracking: at least 1 non-voided transaction in the ledger
        val txCount = runCatching { ledgerDao.getTransactionCount() }.getOrDefault(0)
        if (txCount == 0) {
            return null
        }

        val todayStr = getTodayDateString()
        val nowMs = System.currentTimeMillis()

        val lastDateStr = appConfigDataStore.lastStreakDateFlow.first()
        val currentStreak = appConfigDataStore.currentStreakDaysFlow.first()
        val longestStreak = appConfigDataStore.longestStreakDaysFlow.first()

        var newStreak: Int
        var newLongest = longestStreak

        if (lastDateStr == null) {
            // Day 1 First Run with actual transactions: initialize streak and unlock FIRST_STEP
            newLongest = maxOf(1, longestStreak)
            appConfigDataStore.updateStreak(1, newLongest, todayStr, nowMs)
            return unlockAndQueueCelebration(AchievementBadge.FIRST_STEP)
        } else if (todayStr == lastDateStr) {
            // Already counted for today; update timestamp
            appConfigDataStore.updateStreak(currentStreak, longestStreak, todayStr, nowMs)
        } else {
            // New day: evaluate consecutive calendar days
            val daysBetween = runCatching {
                val tDate = parseDateSafe(todayStr)
                val lDate = parseDateSafe(lastDateStr)
                if (tDate != null && lDate != null) {
                    ((tDate.time - lDate.time).toDouble() / DAY_IN_MILLIS).roundToLong()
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
                if (unlocked != null) return unlocked
            }
        }

        // Check if FIRST_STEP needs to be unlocked based on ledger records
        val unlockedBadges = appConfigDataStore.unlockedBadgesFlow.first()
        if (!unlockedBadges.contains(AchievementBadge.FIRST_STEP.name)) {
            val unlocked = unlockAndQueueCelebration(AchievementBadge.FIRST_STEP)
            if (unlocked != null) return unlocked
        }

        return null
    }

    /**
     * Evaluates real financial milestones across all domains.
     * Kept for full-sync / developer test triggers; domain-scoped events use [onEvent].
     */
    suspend fun evaluateFinancialMilestones(): AchievementBadge? = withContext(dispatcher) {
        evaluationMutex.withLock {
            val isOnboardingCompleted = appConfigDataStore.isOnboardingCompletedFlow.first()
            if (!isOnboardingCompleted) {
                return@withContext null
            }

            val unlockedBadges = appConfigDataStore.unlockedBadgesFlow.first()
            var firstUnlocked: AchievementBadge? = null
            fun capture(badge: AchievementBadge?) {
                if (badge != null && firstUnlocked == null) {
                    firstUnlocked = badge
                }
            }

            capture(evaluateVaultGuardian(unlockedBadges))
            capture(evaluateLiquidReserves(unlockedBadges))
            capture(evaluateEnvelopeMaster(unlockedBadges))
            capture(evaluateDebtMilestones(unlockedBadges))
            capture(evaluateInvestmentMilestones(unlockedBadges, checkLongTerm = true))

            firstUnlocked
        }
    }

    private suspend fun evaluateVaultGuardian(unlockedBadges: Set<String>): AchievementBadge? {
        if (unlockedBadges.contains(AchievementBadge.VAULT_GUARDIAN.name)) return null
        val biometricLock = appSettingsDataStore.biometricLockFlow.first()
        return if (biometricLock) unlockAndQueueCelebration(AchievementBadge.VAULT_GUARDIAN) else null
    }

    private suspend fun evaluateLiquidReserves(unlockedBadges: Set<String>): AchievementBadge? {
        val needSafetyNet = !unlockedBadges.contains(AchievementBadge.SAFETY_NET.name)
        val needFortress = !unlockedBadges.contains(AchievementBadge.RAINY_DAY_FORTRESS.name)
        if (!needSafetyNet && !needFortress) return null

        val balances =
            runCatching { accountDao.observeAllAccountBalances().first() }.getOrDefault(emptyList())
        val liquidBalance = balances.filter { tuple ->
            tuple.accountType == AccountType.ASSET &&
                    (tuple.accountSubType == AccountSubType.BANK ||
                            tuple.accountSubType == AccountSubType.CASH)
        }.sumOf { it.currentBalance }

        var firstUnlocked: AchievementBadge? = null
        if (needSafetyNet && liquidBalance >= 25000.0) {
            firstUnlocked = unlockAndQueueCelebration(AchievementBadge.SAFETY_NET)
        }
        if (needFortress && liquidBalance >= 75000.0) {
            val fortress = unlockAndQueueCelebration(AchievementBadge.RAINY_DAY_FORTRESS)
            if (firstUnlocked == null) firstUnlocked = fortress
        }
        return firstUnlocked
    }

    private suspend fun evaluateEnvelopeMaster(unlockedBadges: Set<String>): AchievementBadge? {
        val dao = envelopeDao ?: return null
        if (unlockedBadges.contains(AchievementBadge.ENVELOPE_MASTER.name)) {
            return null
        }
        val envelopeBalances =
            runCatching { dao.observeAllEnvelopeBalances().first() }.getOrDefault(emptyList())
        if (envelopeBalances.isEmpty()) return null

        // Calibrated envelope: User has allocated funds (totalAllocated > 0.0) AND recorded actual spending (totalSpent > 0.0).
        // This ensures seeded envelopes with 0 activity do not trigger premature celebration on fresh install.
        val calibratedEnvelopes =
            envelopeBalances.filter { it.totalAllocated > 0.0 && it.totalSpent > 0.0 }
        val hasActiveCalibratedEnvelopes = calibratedEnvelopes.isNotEmpty()
        val noOverspending =
            hasActiveCalibratedEnvelopes && envelopeBalances.none { it.currentBalance < 0.0 }
        return if (noOverspending) unlockAndQueueCelebration(AchievementBadge.ENVELOPE_MASTER) else null
    }

    private suspend fun evaluateDebtMilestones(unlockedBadges: Set<String>): AchievementBadge? {
        val needDebtSlasher = !unlockedBadges.contains(AchievementBadge.DEBT_SLASHER.name)
        val needZeroDebt = !unlockedBadges.contains(AchievementBadge.ZERO_DEBT_NIRVANA.name)
        if (!needDebtSlasher && !needZeroDebt) return null

        val settledDebts = runCatching {
            debtLoanDao.observeDebtsByStatus(DebtStatus.SETTLED).first()
        }.getOrDefault(emptyList())
        if (settledDebts.isEmpty()) return null

        var firstUnlocked: AchievementBadge? = null
        if (needDebtSlasher) {
            firstUnlocked = unlockAndQueueCelebration(AchievementBadge.DEBT_SLASHER)
        }
        if (needZeroDebt) {
            val activeDebts = runCatching {
                debtLoanDao.observeDebtsByStatus(DebtStatus.ACTIVE).first()
            }.getOrDefault(emptyList())
            if (activeDebts.isEmpty()) {
                val zeroDebt = unlockAndQueueCelebration(AchievementBadge.ZERO_DEBT_NIRVANA)
                if (firstUnlocked == null) firstUnlocked = zeroDebt
            }
        }
        return firstUnlocked
    }

    private suspend fun evaluateInvestmentMilestones(
        unlockedBadges: Set<String>,
        checkLongTerm: Boolean
    ): AchievementBadge? {
        val needPioneer = !unlockedBadges.contains(AchievementBadge.WALL_STREET_PIONEER.name)
        val needCompounder = !unlockedBadges.contains(AchievementBadge.COMPOUNDER.name)
        val needLongTerm =
            checkLongTerm && !unlockedBadges.contains(AchievementBadge.LONG_TERM_BELIEVER.name)
        val needAllocator = !unlockedBadges.contains(AchievementBadge.MULTI_ASSET_ALLOCATOR.name)
        if (!needPioneer && !needCompounder && !needLongTerm && !needAllocator) return null

        val trades =
            runCatching { investmentTradeDao.observeAllTrades().first() }.getOrDefault(emptyList())
        val positions =
            runCatching {
                investmentDao?.observeAllPositions()?.first() ?: emptyList()
            }.getOrDefault(emptyList())

        var firstUnlocked: AchievementBadge? = null
        fun record(badge: AchievementBadge?) {
            if (badge != null && firstUnlocked == null) firstUnlocked = badge
        }

        val hasEquities =
            trades.any { it.assetType == "EQUITY" || it.assetType == "MUTUAL_FUND" || it.assetType == "ETF" } ||
                    positions.any { it.assetType == "EQUITY" || it.assetType == "MUTUAL_FUND" || it.assetType == "ETF" }
        if (needPioneer && hasEquities) {
            record(unlockAndQueueCelebration(AchievementBadge.WALL_STREET_PIONEER))
        }

        val hasFixedIncome = positions.any {
            it.assetType == "FIXED_DEPOSIT" || it.assetType == "BOND" || it.assetType == "SGB"
        } || trades.any {
            it.assetType == "FIXED_DEPOSIT" || it.assetType == "BOND"
        }
        if (needCompounder && hasFixedIncome) {
            record(unlockAndQueueCelebration(AchievementBadge.COMPOUNDER))
        }

        if (needLongTerm) {
            val nowMs = System.currentTimeMillis()
            val hasLongTerm = positions.any { position ->
                position.startDate > 0 && (nowMs - position.startDate) >= 180L * DAY_IN_MILLIS_LONG
            }
            if (hasLongTerm) {
                record(unlockAndQueueCelebration(AchievementBadge.LONG_TERM_BELIEVER))
            }
        }

        if (needAllocator && hasEquities && hasFixedIncome) {
            val assets =
                runCatching { assetDao.observeAssetsByStatus().first() }.getOrDefault(emptyList())
            if (assets.isNotEmpty()) {
                record(unlockAndQueueCelebration(AchievementBadge.MULTI_ASSET_ALLOCATOR))
            }
        }

        return firstUnlocked
    }

    /**
     * Unlocks badge in DataStore and appends it to the FIFO celebration queue.
     */
    private suspend fun unlockAndQueueCelebration(badge: AchievementBadge): AchievementBadge? {
        val unlockedBadges = appConfigDataStore.unlockedBadgesFlow.first()
        val alreadyUnlocked = unlockedBadges.contains(badge.name)
        appConfigDataStore.unlockBadge(badge.name)

        val celebrationsEnabled = appSettingsDataStore.milestoneCelebrationsEnabledFlow.first()
        val celebratedBadges = appConfigDataStore.celebratedBadgesFlow.first()

        if (!alreadyUnlocked && celebrationsEnabled && !celebratedBadges.contains(badge.name)) {
            celebrationMutex.withLock {
                if (!celebrationQueue.contains(badge)) {
                    celebrationQueue.addLast(badge)
                }
                _pendingCelebrationState.value = celebrationQueue.firstOrNull()
            }
            return badge
        }
        return null
    }

    /**
     * Dismisses the active celebration and advances to the next queued celebration if any.
     */
    suspend fun dismissCelebration(badge: AchievementBadge) = withContext(dispatcher) {
        appConfigDataStore.markBadgeCelebrated(badge.name)
        celebrationMutex.withLock {
            celebrationQueue.remove(badge)
            _pendingCelebrationState.value = celebrationQueue.firstOrNull()
        }
    }

    /**
     * Instantly pushes a celebration dialog for manual testing and verification.
     */
    fun simulateTestCelebration(badge: AchievementBadge = AchievementBadge.FIRST_STEP) {
        if (!BuildConfig.DEBUG) {
            throw SecurityException("QA milestone simulation is disabled in release builds")
        }
        if (!celebrationQueue.contains(badge)) {
            celebrationQueue.addFirst(badge)
        }
        _pendingCelebrationState.value = badge
    }

    /**
     * Observes all 17 badges with live progress for the Trophy Cabinet screen.
     */
    fun observeAllAchievements(): Flow<List<AchievementItem>> {
        val envelopeFlow = envelopeDao?.observeAllEnvelopeBalances() ?: flowOf(emptyList())
        val positionFlow = investmentDao?.observeAllPositions() ?: flowOf(emptyList())

        return combine(
            listOf(
                appConfigDataStore.unlockedBadgesFlow,
                appConfigDataStore.currentStreakDaysFlow,
                accountDao.observeAllAccountBalances(),
                debtLoanDao.observeAllDebts(),
                investmentTradeDao.observeAllTrades(),
                envelopeFlow,
                positionFlow,
                assetDao.observeAssetsByStatus()
            )
        ) { array ->
            @Suppress("UNCHECKED_CAST")
            val unlockedSet = array[0] as Set<String>
            val streakDays = array[1] as Int

            @Suppress("UNCHECKED_CAST")
            val balances = array[2] as List<AccountBalanceTuple>

            @Suppress("UNCHECKED_CAST")
            val debts = array[3] as List<DebtLoanEntity>

            @Suppress("UNCHECKED_CAST")
            val trades = array[4] as List<InvestmentTradeEntity>

            @Suppress("UNCHECKED_CAST")
            val envelopeBalances = array[5] as List<EnvelopeBalanceTuple>

            @Suppress("UNCHECKED_CAST")
            val positions = array[6] as List<InvestmentPositionEntity>

            @Suppress("UNCHECKED_CAST")
            val assets = array[7] as List<AssetHoldingEntity>

            val liquidBalance = balances.filter { tuple ->
                tuple.accountType == AccountType.ASSET &&
                        (tuple.accountSubType == AccountSubType.BANK ||
                                tuple.accountSubType == AccountSubType.CASH)
            }.sumOf { it.currentBalance }

            val settledCount = debts.count { it.status == DebtStatus.SETTLED }
            val activeDebtCount = debts.count { it.status == DebtStatus.ACTIVE }

            val hasEquities =
                trades.any { it.assetType == "EQUITY" || it.assetType == "MUTUAL_FUND" } ||
                        positions.any { it.assetType == "EQUITY" || it.assetType == "MUTUAL_FUND" || it.assetType == "ETF" }
            val hasFixedIncome = positions.any {
                it.assetType == "FIXED_DEPOSIT" || it.assetType == "BOND" || it.assetType == "SGB"
            } || trades.any {
                it.assetType == "FIXED_DEPOSIT" || it.assetType == "BOND"
            }
            val hasPhysical = assets.isNotEmpty()

            val nowMs = System.currentTimeMillis()
            val maxHoldingDays = positions.maxOfOrNull {
                if (it.startDate > 0) ((nowMs - it.startDate) / DAY_IN_MILLIS_LONG).toDouble() else 0.0
            } ?: 0.0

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
                    AchievementBadge.ENVELOPE_MASTER -> {
                        val calibrated =
                            envelopeBalances.filter { it.totalAllocated > 0.0 && it.totalSpent > 0.0 }
                        val envNonNeg =
                            calibrated.isNotEmpty() && envelopeBalances.none { it.currentBalance < 0.0 }
                        Pair(if (isUnlocked || envNonNeg) 1.0 else 0.0, 1.0)
                    }

                    AchievementBadge.DEBT_SLASHER -> Pair(settledCount.toDouble(), 1.0)
                    AchievementBadge.ZERO_DEBT_NIRVANA -> {
                        val isZeroDebt = settledCount > 0 && activeDebtCount == 0
                        Pair(if (isUnlocked || isZeroDebt) 1.0 else 0.0, 1.0)
                    }

                    AchievementBadge.WALL_STREET_PIONEER -> {
                        val count = trades.size + positions.count {
                            it.assetType == "EQUITY" || it.assetType == "MUTUAL_FUND" || it.assetType == "ETF"
                        }
                        Pair(if (isUnlocked) 1.0 else count.toDouble(), 1.0)
                    }

                    AchievementBadge.COMPOUNDER -> Pair(
                        if (isUnlocked || hasFixedIncome) 1.0 else 0.0,
                        1.0
                    )

                    AchievementBadge.LONG_TERM_BELIEVER -> Pair(
                        if (isUnlocked) 180.0 else maxHoldingDays,
                        180.0
                    )

                    AchievementBadge.MULTI_ASSET_ALLOCATOR -> {
                        var assetClasses = 0.0
                        if (hasEquities) assetClasses += 1.0
                        if (hasFixedIncome) assetClasses += 1.0
                        if (hasPhysical) assetClasses += 1.0
                        Pair(if (isUnlocked) 3.0 else assetClasses, 3.0)
                    }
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
                    progressRatio = ratio,
                    criteriaMetExplanation = badge.criteriaMetExplanation,
                    howToUnlock = badge.howToUnlock
                )
            }
        }
            .distinctUntilChanged()
            .flowOn(dispatcher)
    }

    suspend fun forceSetStreak(days: Int) = withContext(dispatcher) {
        if (!BuildConfig.DEBUG) {
            throw SecurityException("QA milestone overrides are disabled in release builds")
        }
        val today = getTodayDateString()
        val nowMs = System.currentTimeMillis()
        val longest = maxOf(days, appConfigDataStore.longestStreakDaysFlow.first())
        appConfigDataStore.updateStreak(days, longest, today, nowMs)
    }

    suspend fun unlockAllBadges() = withContext(dispatcher) {
        if (!BuildConfig.DEBUG) {
            throw SecurityException("QA milestone overrides are disabled in release builds")
        }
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
        if (!BuildConfig.DEBUG) {
            throw SecurityException("QA milestone overrides are disabled in release builds")
        }
        appConfigDataStore.resetMilestones()
        celebrationMutex.withLock {
            celebrationQueue.clear()
            _pendingCelebrationState.value = null
        }
    }

    private companion object {
        const val DAY_IN_MILLIS = 86_400_000.0
        const val DAY_IN_MILLIS_LONG = 86_400_000L
    }
}

