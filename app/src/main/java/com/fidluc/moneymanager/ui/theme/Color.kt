package com.fidluc.moneymanager.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ==============================================================================
// BRAND FOUNDATION: DEEP PETROL / PEACOCK TEAL (Color Theory Harmonized)
// ==============================================================================
val Petrol400 = Color(0xFF26C6DA)
val Petrol500 = Color(0xFF00BCD4)                  // Dark Mode Primary
val Petrol600 = Color(0xFF00838F)                  // Light Mode Primary (WCAG AA 4.85:1)
val Petrol700 = Color(0xFF006064)
val PetrolDarkContainer = Color(0xFF004D54)
val PetrolLightContainer = Color(0xFFE0F7FA)
val PetrolOnContainerDark = Color(0xFFB2EBF2)
val PetrolOnContainerLight = Color(0xFF004D54)

val PetrolGradientDark = Brush.horizontalGradient(listOf(Color(0xFF00BCD4), Color(0xFF00838F)))
val PetrolGradientLight = Brush.horizontalGradient(listOf(Color(0xFF00838F), Color(0xFF006064)))

// Deep Petrol Abyssal Dark Surfaces (Dark Theme)
val PetrolDarkBackground = Color(0xFF060E11)        // Deep Petrol Void
val PetrolDarkSurface = Color(0xFF0B171B)           // Peacock Abyss Card Surface
val PetrolDarkSurfaceVariant = Color(0xFF13252B)    // Petrol Container / Selected State
val PetrolDarkSurfaceContainerLowest = Color(0xFF040A0D)
val PetrolDarkSurfaceContainer = Color(0xFF0F1E24)  // Card Elevated Container
val PetrolDarkSurfaceContainerHighest = Color(0xFF1A3138)
val PetrolDarkOutline = Color(0xFF1E3B44)           // Petrol Slate Subtle Outline
val PetrolDarkOnSurface = Color(0xFFE8F8FA)         // High-contrast Ice White
val PetrolDarkOnSurfaceVariant = Color(0xFF8EA9B1)   // Muted Aqua Fog Text

// Crisp Pure White & Glacial Mist Surfaces (Light Theme)
val PetrolLightBackground = Color(0xFFFFFFFF)       // Crisp Pure White
val PetrolLightSurface = Color(0xFFF5FBFC)          // Glacial Mist Card Surface
val PetrolLightSurfaceVariant = Color(0xFFE8F4F5)   // Light Petrol Container
val PetrolLightSurfaceContainer = Color(0xFFDCECED) // Subtle Muted Container
val PetrolLightSurfaceContainerHigh = Color(0xFFD2E6E8)
val PetrolLightSurfaceContainerHighest = Color(0xFFC7E0E3)
val PetrolLightOutline = Color(0xFFB9D7D9)          // Soft Teal Border Outline
val PetrolLightOnSurface = Color(0xFF07161A)        // Deep Midnight Abyssal Text
val PetrolLightOnSurfaceVariant = Color(0xFF41575C) // Muted Petroleum Slate Text

// Backward compatibility aliases
val ForestDarkBackground = PetrolDarkBackground
val ForestDarkSurface = PetrolDarkSurface
val ForestDarkSurfaceVariant = PetrolDarkSurfaceVariant
val ForestDarkSurfaceContainer = PetrolDarkSurfaceContainer
val ForestDarkOutline = PetrolDarkOutline
val ForestDarkOnSurface = PetrolDarkOnSurface
val ForestDarkOnSurfaceVariant = PetrolDarkOnSurfaceVariant

val ForestLightBackground = PetrolLightBackground
val ForestLightSurface = PetrolLightSurface
val ForestLightSurfaceVariant = PetrolLightSurfaceVariant
val ForestLightSurfaceContainer = PetrolLightSurfaceContainer
val ForestLightOutline = PetrolLightOutline
val ForestLightOnSurface = PetrolLightOnSurface
val ForestLightOnSurfaceVariant = PetrolLightOnSurfaceVariant
val IconForestBackground = PetrolDarkContainer

// ==============================================================================
// SEMANTIC COLOR PALETTE (Split-Complementary Color Theory)
// ==============================================================================

// ------------------------------------------------------------------------------
// 1. EMERALD / MINT (Income, Net Worth Growth, Primary Brand)
// ------------------------------------------------------------------------------
val Emerald400 = Color(0xFF34D399)
val Emerald500 = Color(0xFF10B981)
val Emerald600 = Color(0xFF059669)
val Emerald700 = Color(0xFF047857)
val EmeraldDarkContainer = Color(0xFF064E3B)
val EmeraldLightContainer = Color(0xFFD1FAE5)
val EmeraldOnContainerDark = Color(0xFFA7F3D0)
val EmeraldOnContainerLight = Color(0xFF065F46)

val EmeraldGradientDark = Brush.horizontalGradient(listOf(Color(0xFF10B981), Color(0xFF059669)))
val EmeraldGradientLight = Brush.horizontalGradient(listOf(Color(0xFF047857), Color(0xFF065F46)))

// ------------------------------------------------------------------------------
// 2. ROSE (Primary Outflows, Standard Expenses & Debits)
// ------------------------------------------------------------------------------
val Rose400 = Color(0xFFFB7185)
val Rose500 = Color(0xFFF43F5E)
val Rose600 = Color(0xFFE11D48)
val Rose700 = Color(0xFFBE123C)
val RoseDarkContainer = Color(0xFF4C0519)
val RoseLightContainer = Color(0xFFFFE4E6)
val RoseOnContainerDark = Color(0xFFFECDD3)
val RoseOnContainerLight = Color(0xFF9F1239)
val RoseOnDark = Color(0xFF1A050A)

val RoseGradientDark = Brush.horizontalGradient(listOf(Color(0xFFF43F5E), Color(0xFFE11D48)))
val RoseGradientLight = Brush.horizontalGradient(listOf(Color(0xFFBE123C), Color(0xFF9F1239)))

// ------------------------------------------------------------------------------
// 3. CORAL (Deficits, Overspent Envelopes, Critical Alerts & Frictional Taxes)
// ------------------------------------------------------------------------------
val Coral400 = Color(0xFFFF8787)
val Coral500 = Color(0xFFFF6B6B)
val Coral600 = Color(0xFFFA5252)
val Coral700 = Color(0xFFE03131)
val Coral800 = Color(0xFFC92A2A)
val CoralDarkContainer = Color(0xFF4A121A)
val CoralLightContainer = Color(0xFFFFE3E3)
val CoralOnContainerDark = Color(0xFFFFC9C9)
val CoralOnContainerLight = Color(0xFF991B1B)

val CoralGradientDark = Brush.horizontalGradient(listOf(Color(0xFFFF6B6B), Color(0xFFFA5252)))
val CoralGradientLight = Brush.horizontalGradient(listOf(Color(0xFFC92A2A), Color(0xFF991B1B)))

// ------------------------------------------------------------------------------
// 4. SAPPHIRE / WALLET BLUE (Bank Accounts, Liquidity, Wallet Containers)
// ------------------------------------------------------------------------------
val WalletBlue400 = Color(0xFF60A5FA)
val WalletBlue500 = Color(0xFF2563EB)
val WalletBlue600 = Color(0xFF1D4ED8)
val WalletBlueDarkContainer = Color(0xFF1E3A8A)
val WalletBlueLightContainer = Color(0xFFDBEAFE)
val WalletBlueOnContainerDark = Color(0xFFBFDBFE)
val WalletBlueOnContainerLight = Color(0xFF1E40AF)
val WalletBlueOnDark = Color(0xFF07162A)

val WalletBlueGradientDark = Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)))
val WalletBlueGradientLight = Brush.horizontalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF1E40AF)))

// ------------------------------------------------------------------------------
// 5. SATIN 24K GOLD & AMBER ("God Color" - Physical Assets, Gold Bullion, Capital)
// ------------------------------------------------------------------------------
val Amber400 = Color(0xFFFBBF24)
val Amber500 = Color(0xFFF59E0B)
val Amber600 = Color(0xFFD97706)
val Amber700 = Color(0xFFB45309)
val AmberDarkContainer = Color(0xFF3B2000)
val AmberLightContainer = Color(0xFFFEF3C7)
val AmberOnContainerDark = Color(0xFFFDE68A)
val AmberOnContainerLight = Color(0xFF78350F)

val GoldGradientDark = Brush.horizontalGradient(listOf(Color(0xFFFBBF24), Color(0xFFD97706)))
val GoldGradientLight = Brush.horizontalGradient(listOf(Color(0xFFB45309), Color(0xFF78350F)))

// ------------------------------------------------------------------------------
// 6. TRANSFER & REBALANCE (Cyan / Sky)
// ------------------------------------------------------------------------------
val TransferDark = Color(0xFF38BDF8)
val TransferLight = Color(0xFF0369A1)
val TransferContainerDark = Color(0xFF0C4A6E)
val TransferContainerLight = Color(0xFFE0F2FE)
val TransferOnContainerDark = Color(0xFFBAE6FD)
val TransferOnContainerLight = Color(0xFF075985)

// ------------------------------------------------------------------------------
// 7. LIABILITY & DEBT (Purple)
// ------------------------------------------------------------------------------
val LiabilityDark = Color(0xFFA855F7)
val LiabilityLight = Color(0xFF9333EA)
val LiabilityContainerDark = Color(0xFF3B0764)
val LiabilityContainerLight = Color(0xFFF3E8FF)
val LiabilityOnContainerDark = Color(0xFFE9D5FF)
val LiabilityOnContainerLight = Color(0xFF6B21A8)
val LiabilityOnDark = Color(0xFF140424)

// ------------------------------------------------------------------------------
// 8. CHART NEON MINT (Trendlines & Sparklines)
// ------------------------------------------------------------------------------
val ChartNeonMint = Color(0xFF34D399)
val ChartNeonGlow = Color(0xFF10B981)

// ==============================================================================
// FINANCIAL SEMANTIC COLOR SCHEME
// ==============================================================================
@Immutable
data class FinancialColorScheme(
    val income: Color,
    val onIncome: Color,
    val incomeContainer: Color,
    val onIncomeContainer: Color,
    val incomeGradient: Brush,

    val expense: Color,
    val onExpense: Color,
    val expenseContainer: Color,
    val onExpenseContainer: Color,
    val expenseGradient: Brush,

    val rose: Color,
    val onRose: Color,
    val roseContainer: Color,
    val onRoseContainer: Color,
    val roseGradient: Brush,

    val coral: Color,
    val onCoral: Color,
    val coralContainer: Color,
    val onCoralContainer: Color,
    val coralGradient: Brush,

    val gold: Color,
    val onGold: Color,
    val goldContainer: Color,
    val onGoldContainer: Color,
    val goldGradient: Brush,

    val walletBlue: Color,
    val onWalletBlue: Color,
    val walletBlueContainer: Color,
    val onWalletBlueContainer: Color,
    val walletBlueGradient: Brush,

    val transfer: Color,
    val onTransfer: Color,
    val transferContainer: Color,
    val onTransferContainer: Color,

    val liability: Color,
    val onLiability: Color,
    val liabilityContainer: Color,
    val onLiabilityContainer: Color,

    val chartLine: Color,
    val chartGlow: Color,

    val cardBorder: Color,
    val cardBackground: Color
)

val DarkFinancialColors = FinancialColorScheme(
    income = Emerald500,
    onIncome = Color.Black,
    incomeContainer = EmeraldDarkContainer,
    onIncomeContainer = EmeraldOnContainerDark,
    incomeGradient = EmeraldGradientDark,

    expense = Rose500,
    onExpense = RoseOnDark,
    expenseContainer = RoseDarkContainer,
    onExpenseContainer = RoseOnContainerDark,
    expenseGradient = RoseGradientDark,

    rose = Rose500,
    onRose = RoseOnDark,
    roseContainer = RoseDarkContainer,
    onRoseContainer = RoseOnContainerDark,
    roseGradient = RoseGradientDark,

    coral = Coral500,
    onCoral = Color.Black,
    coralContainer = CoralDarkContainer,
    onCoralContainer = CoralOnContainerDark,
    coralGradient = CoralGradientDark,

    gold = Amber500,
    onGold = Color.Black,
    goldContainer = AmberDarkContainer,
    onGoldContainer = AmberOnContainerDark,
    goldGradient = GoldGradientDark,

    walletBlue = WalletBlue400,
    onWalletBlue = WalletBlueOnDark,
    walletBlueContainer = WalletBlueDarkContainer,
    onWalletBlueContainer = WalletBlueOnContainerDark,
    walletBlueGradient = WalletBlueGradientDark,

    transfer = TransferDark,
    onTransfer = Color.Black,
    transferContainer = TransferContainerDark,
    onTransferContainer = TransferOnContainerDark,

    liability = LiabilityDark,
    onLiability = LiabilityOnDark,
    liabilityContainer = LiabilityContainerDark,
    onLiabilityContainer = LiabilityOnContainerDark,

    chartLine = ChartNeonMint,
    chartGlow = ChartNeonGlow,

    cardBorder = PetrolDarkOutline,
    cardBackground = PetrolDarkSurface
)

val LightFinancialColors = FinancialColorScheme(
    income = Emerald700,
    onIncome = Color.White,
    incomeContainer = EmeraldLightContainer,
    onIncomeContainer = EmeraldOnContainerLight,
    incomeGradient = EmeraldGradientLight,

    expense = Rose700,
    onExpense = Color.White,
    expenseContainer = RoseLightContainer,
    onExpenseContainer = RoseOnContainerLight,
    expenseGradient = RoseGradientLight,

    rose = Rose700,
    onRose = Color.White,
    roseContainer = RoseLightContainer,
    onRoseContainer = RoseOnContainerLight,
    roseGradient = RoseGradientLight,

    coral = Coral800,
    onCoral = Color.White,
    coralContainer = CoralLightContainer,
    onCoralContainer = CoralOnContainerLight,
    coralGradient = CoralGradientLight,

    gold = Amber700,
    onGold = Color.White,
    goldContainer = AmberLightContainer,
    onGoldContainer = AmberOnContainerLight,
    goldGradient = GoldGradientLight,

    walletBlue = WalletBlue600,
    onWalletBlue = Color.White,
    walletBlueContainer = WalletBlueLightContainer,
    onWalletBlueContainer = WalletBlueOnContainerLight,
    walletBlueGradient = WalletBlueGradientLight,

    transfer = TransferLight,
    onTransfer = Color.White,
    transferContainer = TransferContainerLight,
    onTransferContainer = TransferOnContainerLight,

    liability = LiabilityLight,
    onLiability = Color.White,
    liabilityContainer = LiabilityContainerLight,
    onLiabilityContainer = LiabilityOnContainerLight,

    chartLine = Emerald700,
    chartGlow = Emerald500,

    cardBorder = PetrolLightOutline,
    cardBackground = PetrolLightSurface
)

val LocalFinancialColors = staticCompositionLocalOf {
    DarkFinancialColors
}

/**
 * Extension property providing easy access to [FinancialColorScheme] via `MaterialTheme.financialColors`.
 */
val MaterialTheme.financialColors: FinancialColorScheme
    @Composable
    @ReadOnlyComposable
    get() = LocalFinancialColors.current
