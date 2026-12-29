package com.fidluc.moneymanager.core.achievements

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.icons.BarChart
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.Envelope
import com.fidluc.moneymanager.core.ui.icons.Handshake
import com.fidluc.moneymanager.core.ui.icons.Policy
import com.fidluc.moneymanager.core.ui.icons.Timeline

/**
 * Visual metallic tiers for gamification progression.
 */
enum class BadgeTier(
    val displayName: String,
    val borderGradientColors: List<Color>,
    val badgeGlowColor: Color,
    val darkContainerColor: Color,
    val lightContainerColor: Color,
    val onContainerDark: Color,
    val onContainerLight: Color
) {
    STARTER(
        displayName = "Starter",
        borderGradientColors = listOf(Color(0xFF10B981), Color(0xFF00BCD4)),
        badgeGlowColor = Color(0xFF34D399),
        darkContainerColor = Color(0xFF064E3B),
        lightContainerColor = Color(0xFFD1FAE5),
        onContainerDark = Color(0xFFA7F3D0),
        onContainerLight = Color(0xFF065F46)
    ),
    BRONZE(
        displayName = "Bronze",
        borderGradientColors = listOf(Color(0xFFCD7F32), Color(0xFF8D5524)),
        badgeGlowColor = Color(0xFFD7CCC8),
        darkContainerColor = Color(0xFF3E2723),
        lightContainerColor = Color(0xFFFFE4E6),
        onContainerDark = Color(0xFFFFCCBC),
        onContainerLight = Color(0xFF7E2A1B)
    ),
    SILVER(
        displayName = "Silver",
        borderGradientColors = listOf(Color(0xFFCBD5E1), Color(0xFF64748B)),
        badgeGlowColor = Color(0xFFCBD5E1),
        darkContainerColor = Color(0xFF334155),
        lightContainerColor = Color(0xFFE2E8F0),
        onContainerDark = Color(0xFFF8FAFC),
        onContainerLight = Color(0xFF1E293B)
    ),
    TITANIUM(
        displayName = "Titanium",
        borderGradientColors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7)),
        badgeGlowColor = Color(0xFFBAE6FD),
        darkContainerColor = Color(0xFF0C4A6E),
        lightContainerColor = Color(0xFFE0F2FE),
        onContainerDark = Color(0xFFBAE6FD),
        onContainerLight = Color(0xFF0369A1)
    ),
    GOLD(
        displayName = "Gold",
        borderGradientColors = listOf(Color(0xFFF59E0B), Color(0xFFD97706)),
        badgeGlowColor = Color(0xFFFBBF24),
        darkContainerColor = Color(0xFF3B2000),
        lightContainerColor = Color(0xFFFEF3C7),
        onContainerDark = Color(0xFFFDE68A),
        onContainerLight = Color(0xFF78350F)
    );

    val containerColor: Color get() = darkContainerColor
    val onContainerColor: Color get() = onContainerDark

    fun containerColor(isDarkTheme: Boolean): Color =
        if (isDarkTheme) darkContainerColor else lightContainerColor

    fun onContainerColor(isDarkTheme: Boolean): Color =
        if (isDarkTheme) onContainerDark else onContainerLight

    /**
     * Theme-aware accent color for tier labels, chips, and icons rendered on surfaces.
     * Avoids low-contrast light metallics (e.g., Silver `#CBD5E1`) on light backgrounds.
     */
    fun accentTextColor(isDarkTheme: Boolean): Color = when (this) {
        STARTER -> if (isDarkTheme) Color(0xFF34D399) else Color(0xFF047857)
        BRONZE -> if (isDarkTheme) Color(0xFFE6A972) else Color(0xFF9A3412)
        SILVER -> if (isDarkTheme) Color(0xFFCBD5E1) else Color(0xFF475569)
        TITANIUM -> if (isDarkTheme) Color(0xFF7DD3FC) else Color(0xFF0369A1)
        GOLD -> if (isDarkTheme) Color(0xFFFBBF24) else Color(0xFFB45309)
    }
}

/**
 * High-level categorization of financial discipline milestones.
 */
enum class AchievementCategory(val displayName: String) {
    HABITS_AND_CONSISTENCY("Habits & Consistency"),
    SAFETY_AND_RESERVES("Safety & Reserves"),
    DISCIPLINE_AND_DEBT("Discipline & Debt"),
    WEALTH_AND_INVESTING("Wealth & Investing")
}

/**
 * Catalog of meaningful financial milestones.
 * Strictly adheres to zero-emoji policy and pure Latin-1 text.
 */
enum class AchievementBadge(
    val title: String,
    val description: String,
    val category: AchievementCategory,
    val tier: BadgeTier = BadgeTier.STARTER,
    val criteriaMetExplanation: String = "",
    val howToUnlock: String = "",
    val celebrationTagline: String = ""
) {
    FIRST_STEP(
        title = "First Step",
        description = "Logged your first transaction in the journal.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.STARTER,
        criteriaMetExplanation = "Completed onboarding and recorded your first transaction.",
        howToUnlock = "Record your first transaction in Transactions.",
        celebrationTagline = "Your financial journey begins!"
    ),
    STREAK_7(
        title = "7-Day Rhythm",
        description = "Maintained 7 consecutive days of active financial awareness.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.STARTER,
        criteriaMetExplanation = "Tracked daily finances for 7 consecutive calendar days.",
        howToUnlock = "Maintain an active daily tracking streak for 7 consecutive days.",
        celebrationTagline = "7 straight days logged!"
    ),
    STREAK_30(
        title = "30-Day Monthly",
        description = "Maintained 30 consecutive days of active financial tracking.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.BRONZE,
        criteriaMetExplanation = "Sustained a full 30-day streak of active daily financial tracking.",
        howToUnlock = "Maintain an active daily tracking streak for 30 consecutive days.",
        celebrationTagline = "30 days of steady focus!"
    ),
    STREAK_90(
        title = "90-Day Quarter",
        description = "Maintained 90 consecutive days of quarterly financial tracking.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.SILVER,
        criteriaMetExplanation = "Sustained disciplined tracking across an entire 90-day fiscal quarter.",
        howToUnlock = "Maintain an active daily tracking streak for 90 consecutive days.",
        celebrationTagline = "A full quarter of discipline!"
    ),
    STREAK_100(
        title = "Century Club",
        description = "Maintained 100 consecutive days of financial discipline.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.TITANIUM,
        criteriaMetExplanation = "Reached an elite 100-day milestone of continuous daily tracking.",
        howToUnlock = "Log into the app and track daily finances for 100 days straight.",
        celebrationTagline = "100 consecutive days strong!"
    ),
    STREAK_180(
        title = "180-Day Half-Year",
        description = "Maintained 180 consecutive days of financial awareness.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.TITANIUM,
        criteriaMetExplanation = "Maintained 180 consecutive days of continuous financial discipline.",
        howToUnlock = "Maintain an active daily tracking streak for 180 consecutive days.",
        celebrationTagline = "Half a year of mastery!"
    ),
    STREAK_365(
        title = "Annual Champion",
        description = "Maintained 365 consecutive days of master financial discipline.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.GOLD,
        criteriaMetExplanation = "Completed a full 365-day year of continuous daily financial awareness.",
        howToUnlock = "Maintain an uninterrupted daily tracking streak for a full 365-day year.",
        celebrationTagline = "365 days unstoppable!"
    ),
    VAULT_GUARDIAN(
        title = "Vault Guardian",
        description = "Enabled biometric security and protected your financial data.",
        category = AchievementCategory.SAFETY_AND_RESERVES,
        tier = BadgeTier.BRONZE,
        criteriaMetExplanation = "Secured your financial vault with biometric fingerprint or face authentication.",
        howToUnlock = "Enable Biometric Security under Settings > Security.",
        celebrationTagline = "Biometric vault locked & safe!"
    ),
    SAFETY_NET(
        title = "Safety Net",
        description = "Secured 25,000+ in liquid cash and bank reserves.",
        category = AchievementCategory.SAFETY_AND_RESERVES,
        tier = BadgeTier.BRONZE,
        criteriaMetExplanation = "Built and held at least 25,000 in liquid bank and cash reserves.",
        howToUnlock = "Accumulate at least 25,000 in liquid Cash and Bank balances.",
        celebrationTagline = "Emergency cushion established!"
    ),
    RAINY_DAY_FORTRESS(
        title = "Rainy Day Fortress",
        description = "Secured 75,000+ in liquid cash and bank reserves.",
        category = AchievementCategory.SAFETY_AND_RESERVES,
        tier = BadgeTier.SILVER,
        criteriaMetExplanation = "Accumulated 75,000 or more in liquid emergency cash reserves across your accounts.",
        howToUnlock = "Build your total liquid Cash and Bank balances past 75,000.",
        celebrationTagline = "Rock-solid cash fortress built!"
    ),
    ENVELOPE_MASTER(
        title = "Envelope Master",
        description = "Managed calibrated budget envelopes with active expense tracking and zero overspending.",
        category = AchievementCategory.DISCIPLINE_AND_DEBT,
        tier = BadgeTier.SILVER,
        criteriaMetExplanation = "Allocated funds and actively tracked expenses in budget envelopes with zero overspent balances.",
        howToUnlock = "Fund budget envelopes in Accounts > Envelopes, record expenses, and keep all envelopes within budget.",
        celebrationTagline = "Every envelope balanced and green!"
    ),
    DEBT_SLASHER(
        title = "Debt Slasher",
        description = "Fully paid off and closed an outstanding loan or debt liability.",
        category = AchievementCategory.DISCIPLINE_AND_DEBT,
        tier = BadgeTier.BRONZE,
        criteriaMetExplanation = "Successfully paid off and settled an outstanding debt or loan liability.",
        howToUnlock = "Pay off any borrowed liability or formal loan in the Debts tab.",
        celebrationTagline = "One more debt wiped out!"
    ),
    ZERO_DEBT_NIRVANA(
        title = "Zero Debt Nirvana",
        description = "Settled your debts and achieved zero active borrowing balances.",
        category = AchievementCategory.DISCIPLINE_AND_DEBT,
        tier = BadgeTier.GOLD,
        criteriaMetExplanation = "Settled tracked debts and achieved total freedom from active borrowing balances.",
        howToUnlock = "Clear all borrowed debts, formal loans, and credit card balances.",
        celebrationTagline = "Completely debt-free!"
    ),
    WALL_STREET_PIONEER(
        title = "Market Pioneer",
        description = "Executed an equity, ETF, or mutual fund security investment trade.",
        category = AchievementCategory.WEALTH_AND_INVESTING,
        tier = BadgeTier.BRONZE,
        criteriaMetExplanation = "Executed your first security investment trade in the market.",
        howToUnlock = "Record a Buy or Sell trade in the Investments tab.",
        celebrationTagline = "First market move complete!"
    ),
    COMPOUNDER(
        title = "The Compounder",
        description = "Built wealth with a Fixed Deposit, Bond, or Sovereign Gold Bond.",
        category = AchievementCategory.WEALTH_AND_INVESTING,
        tier = BadgeTier.SILVER,
        criteriaMetExplanation = "Registered a Fixed Deposit, Government Bond, or SGB yielding interest.",
        howToUnlock = "Add a Fixed Deposit or Bond under Investments > + Fixed Income.",
        celebrationTagline = "Compounding engine activated!"
    ),
    LONG_TERM_BELIEVER(
        title = "Long-Term Investor",
        description = "Held a security position in the portfolio for over 180 days.",
        category = AchievementCategory.WEALTH_AND_INVESTING,
        tier = BadgeTier.TITANIUM,
        criteriaMetExplanation = "Held an investment portfolio position continuously for over 180 days.",
        howToUnlock = "Hold any stock, ETF, or mutual fund position in your portfolio for 180+ days.",
        celebrationTagline = "180+ days of conviction!"
    ),
    MULTI_ASSET_ALLOCATOR(
        title = "Multi-Asset Allocator",
        description = "Maintained assets across Equities, Fixed Income, and Physical Assets.",
        category = AchievementCategory.WEALTH_AND_INVESTING,
        tier = BadgeTier.GOLD,
        criteriaMetExplanation = "Diversified your wealth across Equities, Fixed Income, and Capitalized Assets.",
        howToUnlock = "Hold at least one Security, one Fixed Income deposit, and one Physical Asset.",
        celebrationTagline = "True multi-asset diversification!"
    );

    val icon: ImageVector
        get() = when (this) {
            FIRST_STEP -> Icons.Default.CheckCircle
            STREAK_7 -> Icons.Default.DateRange
            STREAK_30 -> Icons.Default.Star
            STREAK_90 -> Icons.Outlined.CalendarMonth
            STREAK_100 -> Icons.Default.Favorite
            STREAK_180 -> Icons.Filled.Timeline
            STREAK_365 -> Icons.Default.Star
            VAULT_GUARDIAN -> Icons.Default.Lock
            SAFETY_NET -> Icons.Outlined.Policy
            RAINY_DAY_FORTRESS -> Icons.Outlined.AccountBalance
            ENVELOPE_MASTER -> Icons.Filled.Envelope
            DEBT_SLASHER -> Icons.Outlined.Handshake
            ZERO_DEBT_NIRVANA -> Icons.Default.CheckCircle
            WALL_STREET_PIONEER -> Icons.Outlined.BarChart
            COMPOUNDER -> AccountBalanceWallet
            LONG_TERM_BELIEVER -> Icons.Filled.Timeline
            MULTI_ASSET_ALLOCATOR -> Icons.Filled.Timeline
        }
}

/**
 * Resolved immutable presentation state for a single achievement badge.
 * Fits within ART cache line specifications.
 */
@Immutable
data class AchievementItem(
    val badge: AchievementBadge,
    val title: String,
    val description: String,
    val category: AchievementCategory,
    val tier: BadgeTier,
    val isUnlocked: Boolean,
    val unlockedAt: Long?,
    val currentProgress: Double,
    val targetProgress: Double,
    val progressRatio: Float,
    val criteriaMetExplanation: String = badge.criteriaMetExplanation,
    val howToUnlock: String = badge.howToUnlock
)

/**
 * Typed domain events driving achievement evaluation without full-database sweeps.
 */
sealed interface AchievementEvent {
    data class TransactionSaved(val hasEnvelope: Boolean = false) : AchievementEvent
    data class BiometricChanged(val enabled: Boolean) : AchievementEvent
    data object DebtUpdated : AchievementEvent
    data class TradeRecorded(val assetType: String = "") : AchievementEvent
    data object EnvelopeUpdated : AchievementEvent
    data object DailyAppCheck : AchievementEvent
}
