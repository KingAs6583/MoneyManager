---
name: jetpack-compose-ui-standards
description: Provides mandatory architectural guidelines, performance best practices, financial privacy formatting, Vico chart integration, Single Root Scaffold patterns, and clean Compose UI standards for Money Manager.
---

# Jetpack Compose UI Standards & Financial Interface Engineering

This skill defines the responsive design, performance, and UI standards for all Jetpack Compose
screens and components in Money Manager.

---

## 1. State Hoisting & Unidirectional Data Flow (UDF)

- **Stateless Composables:** Keep composables stateless where possible. Pass UI state down from
  ViewModels and emit user actions upward as lambda callbacks.

---

## 2. Modifier Ordering Rules

- **Order Matters:** Modifier chaining dictates layout measurement, touch response, and drawing:
  $$\text{Layout/Size Constraints} \rightarrow \text{Padding} \rightarrow \text{Background/Clip} \rightarrow \text{Clickable/Pointer Events}$$

---

## 3. Preventing Recomposition Storms (Immutable Collections)

- **Stable Collections:** Always use `ImmutableList<T>` or `ImmutableSet<T>` from
  `kotlinx.collections.immutable` in state classes to allow Compose's compiler to skip unnecessary
  recompositions.

---

## 4. The Single Root Scaffold Pattern

- **App-Level Coordination:** Use a **single root `Scaffold`** at the app container level (`App.kt`)
  to host the dynamic `TopAppBar` and persistent `BottomNavBar`.
- **Pure Content Views:** Feature screens (`DashboardScreen`, `LedgerScreen`, `EnvelopesScreen`,
  `SettingsScreen`) must **not** wrap themselves in local `Scaffold` or local `TopAppBar`
  components. They consume the root `innerPadding` directly.

---

## 5. Financial Privacy Masking (`LocalFinancialPrivacyFormatter`)

All monetary text components must format numbers through `LocalFinancialPrivacyFormatter`:

```kotlin
@Composable
fun FinancialAmountText(
    amount: Double,
    modifier: Modifier = Modifier,
    currencySymbol: String = "₹",
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val displayText = remember(amount, formatter.mode) {
        formatter.format(amount, currencySymbol)
    }

    Text(
        text = displayText,
        modifier = modifier,
        style = style,
        color = color
    )
}
```

---

## 6. Vico Chart Integration Standards

Money Manager uses **Vico (v3.x)** for rich financial visualizations:

- **`OceanWaveChartCard`:** For spending vs income / savings cash flow over time.
- **`SparklineComponent`:** For compact asset price and net-worth trends in list items.
- **`VisoDonutChart` / `CustomCanvasPieChart`:** For visual breakdown of virtual envelopes and asset
  allocation.
- **Performance:** Chart model producers (`rememberChartEntryModelProducer`) must run calculations
  on `Dispatchers.Default` in ViewModels and expose ready-to-consume immutable model instances.

---

## 7. Fast Single-Entry Financial Keypad UX

For logging daily transactions with zero friction:

- Use custom numeric keypad components (`NumberKeypadComponent`) that support quick denomination
  additions (+100, +500, +1000) and instant category selection.

---

## 8. Mandatory `key` Parameter in Lazy Lists

- Every `items()` call in a `LazyColumn` or `LazyRow` **must** provide a stable, unique `key`
  parameter (e.g., `key = { it.journalId }`) to prevent item flickering and preserve scroll
  position.
