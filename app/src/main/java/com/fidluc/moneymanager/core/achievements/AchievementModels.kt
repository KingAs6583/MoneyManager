package com.fidluc.moneymanager.core.achievements

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.fidluc.moneymanager.core.ui.icons.AccountBalance
import com.fidluc.moneymanager.core.ui.icons.AccountBalanceWallet
import com.fidluc.moneymanager.core.ui.icons.Backup
import com.fidluc.moneymanager.core.ui.icons.BarChart
import com.fidluc.moneymanager.core.ui.icons.CalendarMonth
import com.fidluc.moneymanager.core.ui.icons.Envelope
import com.fidluc.moneymanager.core.ui.icons.Policy
import com.fidluc.moneymanager.core.ui.icons.Storage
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
        borderGradientColors = listOf(Color(0xFFE0E0E0), Color(0xFF9E9E9E)),
        badgeGlowColor = Color(0xFFB0BEC5),
        darkContainerColor = Color(0xFF263238),
        lightContainerColor = Color(0xFFF1F5F9),
        onContainerDark = Color(0xFFECEFF1),
        onContainerLight = Color(0xFF334155)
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
    val targetValue: Double = 1.0
) {
    FIRST_STEP(
        title = "First Step",
        description = "Logged your first ledger transaction or created an initial account.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.STARTER,
        targetValue = 1.0
    ),
    STREAK_7(
        title = "7-Day Rhythm",
        description = "Maintained 7 consecutive days of active financial awareness.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.STARTER,
        targetValue = 7.0
    ),
    STREAK_30(
        title = "30-Day Monthly",
        description = "Maintained 30 consecutive days of active financial tracking (Bronze Tier).",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.BRONZE,
        targetValue = 30.0
    ),
    STREAK_90(
        title = "90-Day Quarter",
        description = "Maintained 90 consecutive days of quarterly financial tracking (Silver Tier).",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.SILVER,
        targetValue = 90.0
    ),
    STREAK_100(
        title = "Century Club",
        description = "Maintained 100 consecutive days of financial discipline.",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.TITANIUM,
        targetValue = 100.0
    ),
    STREAK_180(
        title = "180-Day Half-Year",
        description = "Maintained 180 consecutive days of financial awareness (Titanium Tier).",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.TITANIUM,
        targetValue = 180.0
    ),
    STREAK_365(
        title = "Annual Champion",
        description = "Maintained 365 consecutive days of master financial discipline (Gold Tier).",
        category = AchievementCategory.HABITS_AND_CONSISTENCY,
        tier = BadgeTier.GOLD,
        targetValue = 365.0
    ),
    VAULT_GUARDIAN(
        title = "Vault Guardian",
        description = "Enabled biometric security and protected your financial data.",
        category = AchievementCategory.SAFETY_AND_RESERVES,
        tier = BadgeTier.BRONZE,
        targetValue = 1.0
    ),
    SAFETY_NET(
        title = "Safety Net",
        description = "Secured 1 full month of living expenses in liquid cash reserves.",
        category = AchievementCategory.SAFETY_AND_RESERVES,
        tier = BadgeTier.BRONZE,
        targetValue = 1.0
    ),
    RAINY_DAY_FORTRESS(
        title = "Rainy Day Fortress",
        description = "Secured 3 or more months of living expenses in liquid reserves.",
        category = AchievementCategory.SAFETY_AND_RESERVES,
        tier = BadgeTier.SILVER,
        targetValue = 3.0
    ),
    ENVELOPE_MASTER(
        title = "Envelope Master",
        description = "Maintained virtual envelope allocations with zero overspending for 30 days.",
        category = AchievementCategory.DISCIPLINE_AND_DEBT,
        tier = BadgeTier.SILVER,
        targetValue = 1.0
    ),
    DEBT_SLASHER(
        title = "Debt Slasher",
        description = "Fully paid off and closed an outstanding loan or debt liability.",
        category = AchievementCategory.DISCIPLINE_AND_DEBT,
        tier = BadgeTier.BRONZE,
        targetValue = 1.0
    ),
    ZERO_DEBT_NIRVANA(
        title = "Zero Debt Nirvana",
        description = "Achieved zero outstanding borrowing balance across all debt accounts.",
        category = AchievementCategory.DISCIPLINE_AND_DEBT,
        tier = BadgeTier.GOLD,
        targetValue = 1.0
    ),
    WALL_STREET_PIONEER(
        title = "Market Pioneer",
        description = "Executed an equity, ETF, or mutual fund security investment trade.",
        category = AchievementCategory.WEALTH_AND_INVESTING,
        tier = BadgeTier.BRONZE,
        targetValue = 1.0
    ),
    COMPOUNDER(
        title = "The Compounder",
        description = "Recorded interest or coupon yield on a Fixed Deposit or Bond.",
        category = AchievementCategory.WEALTH_AND_INVESTING,
        tier = BadgeTier.SILVER,
        targetValue = 1.0
    ),
    LONG_TERM_BELIEVER(
        title = "Long-Term Investor",
        description = "Held a security position in the portfolio for over 180 days.",
        category = AchievementCategory.WEALTH_AND_INVESTING,
        tier = BadgeTier.TITANIUM,
        targetValue = 180.0
    ),
    MULTI_ASSET_ALLOCATOR(
        title = "Multi-Asset Allocator",
        description = "Maintained assets across Equities, Fixed Income, and Physical Assets.",
        category = AchievementCategory.WEALTH_AND_INVESTING,
        tier = BadgeTier.GOLD,
        targetValue = 3.0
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
            RAINY_DAY_FORTRESS -> Icons.Filled.Storage
            ENVELOPE_MASTER -> Icons.Filled.Envelope
            DEBT_SLASHER -> Icons.Default.ThumbUp
            ZERO_DEBT_NIRVANA -> Icons.Outlined.AccountBalance
            WALL_STREET_PIONEER -> Icons.Outlined.BarChart
            COMPOUNDER -> AccountBalanceWallet
            LONG_TERM_BELIEVER -> Icons.Filled.Timeline
            MULTI_ASSET_ALLOCATOR -> Icons.Filled.Backup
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
    val progressRatio: Float
)
