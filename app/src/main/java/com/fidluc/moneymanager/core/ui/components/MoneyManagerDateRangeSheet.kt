package com.fidluc.moneymanager.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fidluc.moneymanager.core.ui.privacy.LocalDateFormat
import com.fidluc.moneymanager.core.utils.DateUtils
import java.util.Calendar

private val WEEKDAY_LABELS = listOf("S", "M", "T", "W", "T", "F", "S")
private val FULL_WEEKDAY_NAMES = listOf(
    "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
)
private val SHORT_MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)
private val FULL_MONTHS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

/**
 * Lightweight, zero-lag inbuilt calendar range picker inside a [ModalBottomSheet].
 * Renders one month grid at a time (max 42 cells) with quick presets, From/To pills,
 * and an inline month/year jumper.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoneyManagerDateRangeSheet(
    title: String,
    confirmLabel: String = "Apply",
    initialStartMillis: Long? = null,
    initialEndMillis: Long? = null,
    onDismiss: () -> Unit,
    onConfirm: (startMillis: Long, endMillis: Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val todayMillis = remember { normalizeLocalDayStart(System.currentTimeMillis()) }

    var startDayMillis by remember(initialStartMillis) {
        mutableStateOf(initialStartMillis?.let { normalizeLocalDayStart(it) })
    }
    var endDayMillis by remember(initialEndMillis) {
        mutableStateOf(initialEndMillis?.let { normalizeLocalDayStart(it) })
    }

    val initialFocusCal = remember(initialEndMillis, initialStartMillis) {
        Calendar.getInstance().apply {
            timeInMillis = initialEndMillis ?: initialStartMillis ?: todayMillis
        }
    }
    var displayYear by remember { mutableIntStateOf(initialFocusCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(initialFocusCal.get(Calendar.MONTH)) }
    var showMonthYearPicker by remember { mutableStateOf(false) }

    val dateFormatPattern = LocalDateFormat.current
    val canConfirm = startDayMillis != null && endDayMillis != null

    MoneyManagerModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Button(
                        enabled = canConfirm,
                        onClick = {
                            val s = startDayMillis ?: return@Button
                            val e = endDayMillis ?: return@Button
                            onConfirm(minOf(s, e), maxOf(s, e))
                        }
                    ) {
                        Text(confirmLabel)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Quick presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickRangePresetChip("7D") {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = todayMillis
                        add(Calendar.DAY_OF_YEAR, -6)
                    }
                    startDayMillis = cal.timeInMillis
                    endDayMillis = todayMillis
                    jumpToMillis(todayMillis) { y, m -> displayYear = y; displayMonth = m }
                    showMonthYearPicker = false
                }
                QuickRangePresetChip("30D") {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = todayMillis
                        add(Calendar.DAY_OF_YEAR, -29)
                    }
                    startDayMillis = cal.timeInMillis
                    endDayMillis = todayMillis
                    jumpToMillis(todayMillis) { y, m -> displayYear = y; displayMonth = m }
                    showMonthYearPicker = false
                }
                QuickRangePresetChip("90D") {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = todayMillis
                        add(Calendar.DAY_OF_YEAR, -89)
                    }
                    startDayMillis = cal.timeInMillis
                    endDayMillis = todayMillis
                    jumpToMillis(todayMillis) { y, m -> displayYear = y; displayMonth = m }
                    showMonthYearPicker = false
                }
                QuickRangePresetChip("6M") {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = todayMillis
                        add(Calendar.MONTH, -6)
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                    startDayMillis = cal.timeInMillis
                    endDayMillis = todayMillis
                    jumpToMillis(todayMillis) { y, m -> displayYear = y; displayMonth = m }
                    showMonthYearPicker = false
                }
                QuickRangePresetChip("YTD") {
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = todayMillis
                        set(Calendar.MONTH, Calendar.JANUARY)
                        set(Calendar.DAY_OF_MONTH, 1)
                    }
                    startDayMillis = cal.timeInMillis
                    endDayMillis = todayMillis
                    jumpToMillis(todayMillis) { y, m -> displayYear = y; displayMonth = m }
                    showMonthYearPicker = false
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // From / To summary pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RangeEndpointPill(
                    label = "From",
                    value = startDayMillis?.let { DateUtils.formatDate(it, dateFormatPattern) }
                        ?: "Select start",
                    isActive = startDayMillis == null || endDayMillis != null,
                    hasValue = startDayMillis != null,
                    modifier = Modifier.weight(1f)
                )
                RangeEndpointPill(
                    label = "To",
                    value = endDayMillis?.let { DateUtils.formatDate(it, dateFormatPattern) }
                        ?: "Select end",
                    isActive = startDayMillis != null && endDayMillis == null,
                    hasValue = endDayMillis != null,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Month & Year navigation bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (displayMonth == Calendar.JANUARY) {
                            displayMonth = Calendar.DECEMBER
                            displayYear -= 1
                        } else {
                            displayMonth -= 1
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous month"
                    )
                }

                Surface(
                    onClick = { showMonthYearPicker = !showMonthYearPicker },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${FULL_MONTHS[displayMonth]} $displayYear",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            imageVector = if (showMonthYearPicker) {
                                Icons.Default.KeyboardArrowUp
                            } else {
                                Icons.Default.KeyboardArrowDown
                            },
                            contentDescription = "Select month or year",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        if (displayMonth == Calendar.DECEMBER) {
                            displayMonth = Calendar.JANUARY
                            displayYear += 1
                        } else {
                            displayMonth += 1
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next month"
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (showMonthYearPicker) {
                InlineMonthYearSelector(
                    selectedYear = displayYear,
                    selectedMonth = displayMonth,
                    onYearChange = { displayYear = it },
                    onSelectMonth = { month ->
                        displayMonth = month
                        showMonthYearPicker = false
                    }
                )
            } else {
                // Weekday header
                Row(modifier = Modifier.fillMaxWidth()) {
                    WEEKDAY_LABELS.forEachIndexed { idx, dayLabel ->
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = FULL_WEEKDAY_NAMES[idx] }
                                .padding(vertical = 4.dp)
                        )
                    }
                }

                val monthCells = remember(displayYear, displayMonth) {
                    buildMonthDayCells(displayYear, displayMonth)
                }

                val primaryColor = MaterialTheme.colorScheme.primary
                val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
                val rangeBandColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)

                monthCells.chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp)
                    ) {
                        week.forEach { dayMillis ->
                            if (dayMillis == null) {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                )
                            } else {
                                val isStart = dayMillis == startDayMillis
                                val isEnd = dayMillis == endDayMillis
                                val isSelected = isStart || isEnd
                                val inRange = startDayMillis != null &&
                                        endDayMillis != null &&
                                        dayMillis > startDayMillis!! &&
                                        dayMillis < endDayMillis!!
                                val isToday = dayMillis == todayMillis
                                val dayNum = remember(dayMillis) {
                                    Calendar.getInstance().apply { timeInMillis = dayMillis }
                                        .get(Calendar.DAY_OF_MONTH)
                                        .toString()
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .background(
                                            color = if (inRange) rangeBandColor else Color.Transparent,
                                            shape = RoundedCornerShape(0.dp)
                                        )
                                        .clickable {
                                            val curStart = startDayMillis
                                            val curEnd = endDayMillis
                                            if (curStart == null || curEnd != null) {
                                                startDayMillis = dayMillis
                                                endDayMillis = null
                                            } else {
                                                if (dayMillis < curStart) {
                                                    startDayMillis = dayMillis
                                                    endDayMillis = curStart
                                                } else {
                                                    endDayMillis = dayMillis
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(
                                                color = if (isSelected) primaryColor else Color.Transparent,
                                                shape = CircleShape
                                            )
                                            .then(
                                                if (isToday && !isSelected) {
                                                    Modifier.border(1.dp, primaryColor, CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNum,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isSelected -> onPrimaryColor
                                                isToday -> primaryColor
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickRangePresetChip(
    label: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.heightIn(min = 36.dp)
    )
}

@Composable
private fun RangeEndpointPill(
    label: String,
    value: String,
    isActive: Boolean,
    hasValue: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (hasValue) FontWeight.SemiBold else FontWeight.Normal,
                color = if (hasValue) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InlineMonthYearSelector(
    selectedYear: Int,
    selectedMonth: Int,
    onYearChange: (Int) -> Unit,
    onSelectMonth: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onYearChange(selectedYear - 1) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous year"
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = selectedYear.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(12.dp))
            IconButton(
                onClick = { onYearChange(selectedYear + 1) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year")
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        SHORT_MONTHS.chunked(4).forEachIndexed { rowIdx, rowMonths ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowMonths.forEachIndexed { colIdx, monthLabel ->
                    val monthIdx = rowIdx * 4 + colIdx
                    val isSelected = monthIdx == selectedMonth
                    Surface(
                        onClick = { onSelectMonth(monthIdx) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = monthLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun normalizeLocalDayStart(millis: Long): Long =
    Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

private inline fun jumpToMillis(millis: Long, onResult: (year: Int, month: Int) -> Unit) {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    onResult(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
}

private fun buildMonthDayCells(year: Int, month: Int): List<Long?> {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val leadingBlanks = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val cells = ArrayList<Long?>(42)
    repeat(leadingBlanks) { cells.add(null) }
    for (day in 1..daysInMonth) {
        cal.set(Calendar.DAY_OF_MONTH, day)
        cells.add(cal.timeInMillis)
    }
    while (cells.size % 7 != 0) {
        cells.add(null)
    }
    return cells
}
