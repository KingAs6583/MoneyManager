package com.fidluc.moneymanager.feature.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.preferences.FirstDayOfWeek
import com.fidluc.moneymanager.core.ui.privacy.LocalFinancialPrivacyFormatter
import com.fidluc.moneymanager.core.utils.DateUtils
import com.fidluc.moneymanager.data.database.model.DailyCashFlowTuple
import com.fidluc.moneymanager.domain.privacy.PrivacyScalerMode
import com.fidluc.moneymanager.ui.theme.financialColors
import com.fidluc.moneymanager.ui.theme.financialTypography
import java.util.Calendar

private data class CalendarDay(
    val dayOfMonth: Int,
    val dateKey: String,
    val isCurrentMonth: Boolean,
    val year: Int,
    val monthIndex: Int
)

/**
 * 7-column calendar month grid (Mon - Sun) with month cash flow aggregates,
 * today indicator, compact daily income/expense amounts, and selected day outline.
 */
@Composable
fun CalendarMonthGrid(
    selectedMonthLabel: String,
    selectedDateKey: String,
    dailyCashFlow: Map<String, DailyCashFlowTuple>,
    monthTotalIncome: Double,
    monthTotalExpense: Double,
    monthNetFlow: Double,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onCurrentMonth: () -> Unit,
    onSelectDate: (dateKey: String) -> Unit,
    onSelectDateAndNavigate: (year: Int, monthIndex: Int, day: Int) -> Unit,
    modifier: Modifier = Modifier,
    firstDayOfWeek: FirstDayOfWeek = FirstDayOfWeek.MONDAY,
    selectedDateMillis: Long = 0L
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val currentLocale = LocalLocale.current.platformLocale
    val todayKey = remember(currentLocale) {
        DateUtils.formatDate(System.currentTimeMillis(), "yyyy-MM-dd", currentLocale)
    }

    // Reconstruct Calendar from selected timestamp (or fallback parse of label)
    val cal = remember(selectedDateMillis, selectedMonthLabel) {
        val c = Calendar.getInstance()
        if (selectedDateMillis > 0L) {
            c.timeInMillis = selectedDateMillis
        } else {
            val parsed = DateUtils.parseDate(selectedMonthLabel, "MMMM yyyy", currentLocale)
                ?: DateUtils.parseDate(selectedMonthLabel, "MMM yyyy", currentLocale)
            parsed?.let { c.time = it }
        }
        c
    }

    val daysGrid = remember(selectedDateMillis, selectedMonthLabel, firstDayOfWeek) {
        buildCalendarGrid(cal, firstDayOfWeek)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                RoundedCornerShape(16.dp)
            )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Month Navigation Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreviousMonth, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous Month",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = selectedMonthLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onCurrentMonth,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("Today", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next Month",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Monthly Aggregates Summary Bar
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Income",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "+" + formatter.format(monthTotalIncome),
                            style = MaterialTheme.financialTypography.caption,
                            fontWeight = FontWeight.Bold,
                            color = finColors.income
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Expense",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "-" + formatter.format(monthTotalExpense),
                            style = MaterialTheme.financialTypography.caption,
                            fontWeight = FontWeight.Bold,
                            color = finColors.rose
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "Net Flow",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = (if (monthNetFlow >= 0) "+" else "") + formatter.format(
                                monthNetFlow
                            ),
                            style = MaterialTheme.financialTypography.caption,
                            fontWeight = FontWeight.Bold,
                            color = if (monthNetFlow >= 0) finColors.income else finColors.rose
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Weekday Headers
            val weekdayHeaders = remember(firstDayOfWeek) {
                if (firstDayOfWeek == FirstDayOfWeek.SUNDAY) {
                    listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                } else {
                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayHeaders.forEach { dayName ->
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 7-Column Day Rows
            daysGrid.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    week.forEach { day ->
                        DayCell(
                            day = day,
                            isToday = day.dateKey == todayKey,
                            isSelected = day.dateKey == selectedDateKey,
                            cashFlow = dailyCashFlow[day.dateKey],
                            onClick = {
                                if (day.isCurrentMonth) {
                                    onSelectDate(day.dateKey)
                                } else {
                                    onSelectDateAndNavigate(
                                        day.year,
                                        day.monthIndex,
                                        day.dayOfMonth
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun DayCell(
    day: CalendarDay,
    isToday: Boolean,
    isSelected: Boolean,
    cashFlow: DailyCashFlowTuple?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = LocalFinancialPrivacyFormatter.current
    val finColors = MaterialTheme.financialColors
    val fontScale = LocalDensity.current.fontScale
    val incomeAmt = cashFlow?.incomeAmount ?: 0.0
    val expenseAmt = cashFlow?.expenseAmount ?: 0.0
    val hasIncome = incomeAmt > 0.0
    val hasExpense = expenseAmt > 0.0
    val isMasked = formatter.mode == PrivacyScalerMode.MASKED
    val cellDescription =
        remember(day, isToday, hasIncome, hasExpense, incomeAmt, expenseAmt, formatter) {
            buildString {
                append("Day ${day.dayOfMonth}")
                if (isToday) append(", today")
                if (day.isCurrentMonth && hasIncome) {
                    append(", income ${formatter.formatOverview(incomeAmt)}")
                }
                if (day.isCurrentMonth && hasExpense) {
                    append(", expense ${formatter.formatOverview(expenseAmt)}")
                }
            }
        }

    BoxWithConstraints(
        modifier = modifier
            .heightIn(min = 52.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .semantics(mergeDescendants = true) { contentDescription = cellDescription }
            .then(
                if (isSelected) {
                    Modifier.border(1.5.dp, finColors.income, RoundedCornerShape(8.dp))
                } else if (isToday) {
                    Modifier.background(
                        finColors.income.copy(alpha = 0.1f),
                        RoundedCornerShape(8.dp)
                    )
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        val incomeText = if (day.isCurrentMonth && hasIncome && !isMasked) {
            "+${formatter.formatOverview(incomeAmt)}"
        } else null
        val expenseText = if (day.isCurrentMonth && hasExpense && !isMasked) {
            "-${formatter.formatOverview(expenseAmt)}"
        } else null
        val canShowCompactNumbers = !isMasked &&
                fontScale <= 1.15f &&
                maxWidth >= 56.dp &&
                (incomeText == null || incomeText.length <= 5) &&
                (expenseText == null || expenseText.length <= 5)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 3.dp, bottom = 3.dp)
        ) {
            // Day Number
            Box(
                contentAlignment = Alignment.Center,
                modifier = if (isToday) {
                    Modifier
                        .size(20.dp)
                        .background(finColors.income, CircleShape)
                } else {
                    Modifier.size(20.dp)
                }
            ) {
                Text(
                    text = day.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                        isToday -> finColors.onIncome
                        !day.isCurrentMonth -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        isSelected -> finColors.income
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            if (day.isCurrentMonth && (hasIncome || hasExpense)) {
                if (canShowCompactNumbers) {
                    if (incomeText != null) {
                        Text(
                            text = incomeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = finColors.income,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (expenseText != null) {
                        Text(
                            text = expenseText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = finColors.rose,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasIncome) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(finColors.income)
                            )
                        }
                        if (hasExpense) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(finColors.rose)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatIsoDateKey(year: Int, monthOneBased: Int, day: Int): String = buildString(10) {
    if (year < 1000) append('0')
    if (year < 100) append('0')
    if (year < 10) append('0')
    append(year)
    append('-')
    if (monthOneBased < 10) append('0')
    append(monthOneBased)
    append('-')
    if (day < 10) append('0')
    append(day)
}

private fun buildCalendarGrid(
    cal: Calendar,
    startDay: FirstDayOfWeek = FirstDayOfWeek.MONDAY
): List<CalendarDay> {
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH)

    val firstDayCal = (cal.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val dayOfWeekVal = firstDayCal.get(Calendar.DAY_OF_WEEK)
    val leadingDaysCount = if (startDay == FirstDayOfWeek.SUNDAY) {
        (dayOfWeekVal + 6) % 7
    } else {
        (dayOfWeekVal + 5) % 7
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val prevMonthCal = (cal.clone() as Calendar).apply {
        add(Calendar.MONTH, -1)
    }
    val daysInPrevMonth = prevMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val prevMonthIndex = prevMonthCal.get(Calendar.MONTH)
    val prevYear = prevMonthCal.get(Calendar.YEAR)

    val nextMonthCal = (cal.clone() as Calendar).apply {
        add(Calendar.MONTH, 1)
    }
    val nextMonthIndex = nextMonthCal.get(Calendar.MONTH)
    val nextYear = nextMonthCal.get(Calendar.YEAR)

    val list = mutableListOf<CalendarDay>()

    // Leading padding days from previous month
    for (i in (leadingDaysCount - 1) downTo 0) {
        val d = daysInPrevMonth - i
        val key = formatIsoDateKey(prevYear, prevMonthIndex + 1, d)
        list.add(
            CalendarDay(
                dayOfMonth = d,
                dateKey = key,
                isCurrentMonth = false,
                year = prevYear,
                monthIndex = prevMonthIndex
            )
        )
    }

    // Days in current month
    for (d in 1..daysInMonth) {
        val key = formatIsoDateKey(year, month + 1, d)
        list.add(
            CalendarDay(
                dayOfMonth = d,
                dateKey = key,
                isCurrentMonth = true,
                year = year,
                monthIndex = month
            )
        )
    }

    // Trailing padding days to fill 7 columns
    val trailingCount = (7 - (list.size % 7)) % 7
    for (d in 1..trailingCount) {
        val key = formatIsoDateKey(nextYear, nextMonthIndex + 1, d)
        list.add(
            CalendarDay(
                dayOfMonth = d,
                dateKey = key,
                isCurrentMonth = false,
                year = nextYear,
                monthIndex = nextMonthIndex
            )
        )
    }

    return list
}
