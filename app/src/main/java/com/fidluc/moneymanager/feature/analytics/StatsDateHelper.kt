package com.fidluc.moneymanager.feature.analytics

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class SplitPeriodPreset {
    MONTH,
    QUARTER,
    FY,
    CUSTOM
}

enum class ComparisonBaseline {
    PREV_PERIOD,
    LAST_YEAR,
    CUSTOM
}

enum class TrendsTimeframe {
    THREE_M,
    SIX_M,
    TWELVE_M,
    FY,
    CUSTOM
}

internal fun currentMonthKey(timestamp: Long = System.currentTimeMillis()): Int {
    val cal = Calendar.getInstance()
    cal.timeInMillis = timestamp
    return cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
}

internal data class PeriodBoundary(
    val preset: SplitPeriodPreset,
    val offset: Int,
    val startTime: Long,
    val endTime: Long,
    val label: String,
    val dateSubtitle: String,
    val prevStartTime: Long,
    val prevEndTime: Long,
    val prevLabel: String,
    val canGoNext: Boolean,
    val daysCount: Int,
    val isOngoing: Boolean = false,
    val elapsedDays: Int = daysCount,
    val sameDayPrevEndTime: Long = prevEndTime,
    val budgetMultiplier: Double = 1.0
)

internal data class MonthBoundary(
    val offset: Int,
    val startTime: Long,
    val endTime: Long,
    val label: String,
    val dateSubtitle: String,
    val prevStartTime: Long,
    val prevEndTime: Long,
    val canGoNext: Boolean
)

internal data class MonthWindow(
    val key: String,
    val label: String,
    val startTime: Long = 0L,
    val endTime: Long = 0L
)

internal data class SixMonthSchedule(
    val startTime: Long,
    val endTime: Long,
    val windows: List<MonthWindow>,
    val isWeekly: Boolean = false,
    val label: String = "Last 6 Months"
)

/**
 * Thread-safe date boundary helpers for Stats & Analytics.
 */
internal object StatsDateHelper {

    private val monthFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMMM yyyy", Locale.US)
    }
    private val dateSubtitleFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("d MMM yyyy", Locale.US)
    }
    private val shortMonthFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("MMM", Locale.US)
    }
    private val shortDayFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("d MMM", Locale.US)
    }
    private val keyFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM", Locale.US)
    }
    private val dayKeyFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    private fun ThreadLocal<SimpleDateFormat>.synced(): SimpleDateFormat {
        val fmt = get()!!
        val tz = java.util.TimeZone.getDefault()
        if (fmt.timeZone != tz) fmt.timeZone = tz
        return fmt
    }

    private fun computeSinglePeriodRange(
        preset: SplitPeriodPreset,
        offset: Int,
        customStart: Long?,
        customEnd: Long?,
        fyStartMonth: Int,
        nowMillis: Long
    ): Triple<Long, Long, String> = when (preset) {
        SplitPeriodPreset.MONTH -> {
            val cal = startOfDayCalendar(nowMillis).apply {
                add(Calendar.MONTH, offset)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val s = cal.timeInMillis
            val lbl = monthFormat.synced().format(cal.time)
            cal.add(Calendar.MONTH, 1)
            val e = cal.timeInMillis - 1
            Triple(s, e, lbl)
        }

        SplitPeriodPreset.QUARTER -> {
            val nowCal = startOfDayCalendar(nowMillis)
            val currentQuarter = nowCal.get(Calendar.MONTH) / 3
            val totalQuarterIndex = nowCal.get(Calendar.YEAR) * 4 + currentQuarter + offset
            val targetYear = Math.floorDiv(totalQuarterIndex, 4)
            val targetQuarter = Math.floorMod(totalQuarterIndex, 4)
            val startMonth = targetQuarter * 3
            val cal = startOfDayCalendar(nowMillis).apply {
                set(Calendar.YEAR, targetYear)
                set(Calendar.MONTH, startMonth)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val s = cal.timeInMillis
            cal.add(Calendar.MONTH, 3)
            val e = cal.timeInMillis - 1
            Triple(s, e, "Q${targetQuarter + 1} $targetYear")
        }

        SplitPeriodPreset.FY -> {
            val nowCal = startOfDayCalendar(nowMillis)
            val curMonth = nowCal.get(Calendar.MONTH)
            val baseFyYear =
                if (curMonth >= fyStartMonth) nowCal.get(Calendar.YEAR) else nowCal.get(Calendar.YEAR) - 1
            val targetFyYear = baseFyYear + offset
            val cal = startOfDayCalendar(nowMillis).apply {
                set(Calendar.YEAR, targetFyYear)
                set(Calendar.MONTH, fyStartMonth)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val s = cal.timeInMillis
            cal.add(Calendar.YEAR, 1)
            val e = cal.timeInMillis - 1
            val lbl = if (fyStartMonth == Calendar.JANUARY) {
                "FY $targetFyYear"
            } else {
                "FY $targetFyYear-${(targetFyYear + 1) % 100}"
            }
            Triple(s, e, lbl)
        }

        SplitPeriodPreset.CUSTOM -> {
            val rawStart = customStart ?: (nowMillis - TimeUnit.DAYS.toMillis(29))
            val rawEnd = customEnd ?: nowMillis
            val orderedStart = minOf(rawStart, rawEnd)
            val orderedEnd = maxOf(rawStart, rawEnd)
            val s = startOfDayCalendar(orderedStart).timeInMillis
            val e = endOfDayCalendar(orderedEnd).timeInMillis
            Triple(s, e, "Custom Range")
        }
    }

    fun computePeriodBoundary(
        preset: SplitPeriodPreset,
        offset: Int = 0,
        customStart: Long? = null,
        customEnd: Long? = null,
        comparisonBaseline: ComparisonBaseline = ComparisonBaseline.PREV_PERIOD,
        customCompStart: Long? = null,
        customCompEnd: Long? = null,
        fyStartMonth: Int = Calendar.APRIL,
        nowMillis: Long = System.currentTimeMillis()
    ): PeriodBoundary {
        val subFmt = dateSubtitleFormat.synced()
        val (start, end, label) = computeSinglePeriodRange(
            preset = preset,
            offset = offset,
            customStart = customStart,
            customEnd = customEnd,
            fyStartMonth = fyStartMonth,
            nowMillis = nowMillis
        )

        val daysCount = localDaysBetweenInclusive(start, end)
        val dateSub = "${subFmt.format(start)} - ${subFmt.format(end)}"

        val (prevStart, prevEnd, prevLabel) = when (comparisonBaseline) {
            ComparisonBaseline.LAST_YEAR -> {
                val pStart = Calendar.getInstance().apply {
                    timeInMillis = start
                    add(Calendar.YEAR, -1)
                }.timeInMillis
                val pEnd = Calendar.getInstance().apply {
                    timeInMillis = end
                    add(Calendar.YEAR, -1)
                }.timeInMillis
                Triple(pStart, pEnd, "vs last year")
            }

            ComparisonBaseline.CUSTOM -> {
                val rawCS = customCompStart ?: Calendar.getInstance().apply {
                    timeInMillis = start
                    add(Calendar.DAY_OF_MONTH, -daysCount)
                }.timeInMillis
                val rawCE = customCompEnd ?: (start - 1L)
                val pStart = startOfDayCalendar(minOf(rawCS, rawCE)).timeInMillis
                val pEnd = endOfDayCalendar(maxOf(rawCS, rawCE)).timeInMillis
                Triple(
                    pStart,
                    pEnd,
                    "vs ${shortDayFormat.synced().format(pStart)}-${
                        shortDayFormat.synced().format(pEnd)
                    }"
                )
            }

            ComparisonBaseline.PREV_PERIOD -> {
                when (preset) {
                    SplitPeriodPreset.MONTH, SplitPeriodPreset.QUARTER, SplitPeriodPreset.FY -> {
                        val (pStart, pEnd, _) = computeSinglePeriodRange(
                            preset = preset,
                            offset = offset - 1,
                            customStart = null,
                            customEnd = null,
                            fyStartMonth = fyStartMonth,
                            nowMillis = nowMillis
                        )
                        val lbl = when (preset) {
                            SplitPeriodPreset.MONTH -> "vs prev month"
                            SplitPeriodPreset.QUARTER -> "vs prev quarter"
                            SplitPeriodPreset.FY -> "vs prev FY"
                            SplitPeriodPreset.CUSTOM -> "vs prev period"
                        }
                        Triple(pStart, pEnd, lbl)
                    }

                    SplitPeriodPreset.CUSTOM -> {
                        val pEnd = start - 1L
                        val pStart = startOfDayCalendar(pEnd).apply {
                            add(Calendar.DAY_OF_MONTH, -(daysCount - 1))
                        }.timeInMillis
                        Triple(pStart, pEnd, "vs prev ${daysCount}d")
                    }
                }
            }
        }

        val isOngoing = nowMillis in start..end
        val elapsedDays = if (isOngoing) {
            localDaysBetweenInclusive(start, nowMillis).coerceIn(1, daysCount)
        } else {
            daysCount
        }
        val sameDayPrevEndTime = if (isOngoing) {
            endOfDayCalendar(
                startOfDayCalendar(prevStart).apply {
                    add(Calendar.DAY_OF_MONTH, elapsedDays - 1)
                }.timeInMillis
            ).timeInMillis.coerceAtMost(prevEnd)
        } else {
            prevEnd
        }
        val budgetMultiplier = when (preset) {
            SplitPeriodPreset.MONTH -> 1.0
            SplitPeriodPreset.QUARTER -> 3.0
            SplitPeriodPreset.FY -> 12.0
            SplitPeriodPreset.CUSTOM -> (daysCount / 30.0).coerceAtLeast(1.0 / 30.0)
        }

        return PeriodBoundary(
            preset = preset,
            offset = offset,
            startTime = start,
            endTime = end,
            label = label,
            dateSubtitle = dateSub,
            prevStartTime = prevStart,
            prevEndTime = prevEnd,
            prevLabel = prevLabel,
            canGoNext = preset != SplitPeriodPreset.CUSTOM && offset < 0,
            daysCount = daysCount,
            isOngoing = isOngoing,
            elapsedDays = elapsedDays,
            sameDayPrevEndTime = sameDayPrevEndTime,
            budgetMultiplier = budgetMultiplier
        )
    }

    fun computeTrendsSchedule(
        timeframe: TrendsTimeframe,
        customStart: Long? = null,
        customEnd: Long? = null,
        fyStartMonth: Int = Calendar.APRIL,
        nowMillis: Long = System.currentTimeMillis()
    ): SixMonthSchedule {
        val keyFmt = keyFormat.synced()
        val shortFmt = shortMonthFormat.synced()
        val dKeyFmt = dayKeyFormat.synced()
        val sDayFmt = shortDayFormat.synced()

        if (timeframe == TrendsTimeframe.CUSTOM && customStart != null && customEnd != null) {
            val s = startOfDayCalendar(minOf(customStart, customEnd)).timeInMillis
            val e = endOfDayCalendar(maxOf(customStart, customEnd)).timeInMillis
            val days = localDaysBetweenInclusive(s, e)
            val subFmt = dateSubtitleFormat.synced()
            val rangeLabel = "${subFmt.format(s)} - ${subFmt.format(e)}"

            if (days <= 45) {
                val windows = ArrayList<MonthWindow>(7)
                var cursor = s
                var weekIdx = 1
                while (cursor <= e) {
                    val weekEndCal = startOfDayCalendar(cursor).apply {
                        add(Calendar.DAY_OF_MONTH, 6)
                    }
                    val wEnd = minOf(
                        endOfDayCalendar(weekEndCal.timeInMillis).timeInMillis,
                        e
                    )
                    windows.add(
                        MonthWindow(
                            key = dKeyFmt.format(cursor),
                            label = sDayFmt.format(cursor),
                            startTime = cursor,
                            endTime = wEnd
                        )
                    )
                    cursor = wEnd + 1L
                    weekIdx++
                }
                return SixMonthSchedule(
                    startTime = s,
                    endTime = e,
                    windows = windows,
                    isWeekly = true,
                    label = rangeLabel
                )
            } else {
                val iterCal = startOfDayCalendar(s).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val endCal = endOfDayCalendar(e)
                val windows = ArrayList<MonthWindow>(12)
                while (iterCal.timeInMillis <= endCal.timeInMillis) {
                    val wStart = maxOf(iterCal.timeInMillis, s)
                    val nextCal = (iterCal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                    val wEnd = minOf(nextCal.timeInMillis - 1L, e)
                    windows.add(
                        MonthWindow(
                            key = keyFmt.format(iterCal.time),
                            label = shortFmt.format(iterCal.time),
                            startTime = wStart,
                            endTime = wEnd
                        )
                    )
                    iterCal.add(Calendar.MONTH, 1)
                }
                return SixMonthSchedule(
                    startTime = s,
                    endTime = e,
                    windows = windows,
                    isWeekly = false,
                    label = rangeLabel
                )
            }
        }

        val (startCal, monthCount, scheduleLabel) = when (timeframe) {
            TrendsTimeframe.THREE_M -> {
                val cal = startOfDayCalendar(nowMillis).apply {
                    add(Calendar.MONTH, -2)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                Triple(cal, 3, "Last 3 Months")
            }

            TrendsTimeframe.SIX_M -> {
                val cal = startOfDayCalendar(nowMillis).apply {
                    add(Calendar.MONTH, -5)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                Triple(cal, 6, "Last 6 Months")
            }

            TrendsTimeframe.TWELVE_M -> {
                val cal = startOfDayCalendar(nowMillis).apply {
                    add(Calendar.MONTH, -11)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                Triple(cal, 12, "Last 12 Months")
            }

            TrendsTimeframe.FY -> {
                val nowCal = startOfDayCalendar(nowMillis)
                val curMonth = nowCal.get(Calendar.MONTH)
                val fyYear =
                    if (curMonth >= fyStartMonth) nowCal.get(Calendar.YEAR) else nowCal.get(Calendar.YEAR) - 1
                val cal = startOfDayCalendar(nowMillis).apply {
                    set(Calendar.YEAR, fyYear)
                    set(Calendar.MONTH, fyStartMonth)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                val monthsElapsed = ((nowCal.get(Calendar.YEAR) - fyYear) * 12) +
                        (curMonth - fyStartMonth) + 1
                val lbl =
                    if (fyStartMonth == Calendar.JANUARY) "FY $fyYear" else "FY $fyYear-${(fyYear + 1) % 100}"
                Triple(cal, monthsElapsed.coerceIn(1, 12), lbl)
            }

            TrendsTimeframe.CUSTOM -> {
                val cal = startOfDayCalendar(nowMillis).apply {
                    add(Calendar.MONTH, -5)
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                Triple(cal, 6, "Last 6 Months")
            }
        }

        val start = startCal.timeInMillis
        val windows = ArrayList<MonthWindow>(monthCount)
        val iterCal = startCal.clone() as Calendar
        repeat(monthCount) {
            val wStart = iterCal.timeInMillis
            val nextMonthCal = (iterCal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            val wEnd = nextMonthCal.timeInMillis - 1L
            windows.add(
                MonthWindow(
                    key = keyFmt.format(iterCal.time),
                    label = shortFmt.format(iterCal.time),
                    startTime = wStart,
                    endTime = wEnd
                )
            )
            iterCal.add(Calendar.MONTH, 1)
        }

        val endCal = endOfDayCalendar(nowMillis).apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }

        return SixMonthSchedule(
            startTime = start,
            endTime = endCal.timeInMillis,
            windows = windows,
            isWeekly = false,
            label = scheduleLabel
        )
    }

    private fun startOfDayCalendar(millis: Long): Calendar = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun endOfDayCalendar(millis: Long): Calendar = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }

    fun computeMonthBoundary(
        offset: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): MonthBoundary {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.MONTH, offset)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val start = calendar.timeInMillis
        val label = monthFormat.synced().format(calendar.time)

        calendar.add(Calendar.MONTH, 1)
        val end = calendar.timeInMillis - 1
        val subFmt = dateSubtitleFormat.synced()
        val dateSub = "${subFmt.format(start)} - ${subFmt.format(end)}"

        val prevCal = (calendar.clone() as Calendar).apply {
            add(Calendar.MONTH, -2)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val prevStart = prevCal.timeInMillis
        prevCal.add(Calendar.MONTH, 1)
        val prevEnd = prevCal.timeInMillis - 1

        return MonthBoundary(
            offset = offset,
            startTime = start,
            endTime = end,
            label = label,
            dateSubtitle = dateSub,
            prevStartTime = prevStart,
            prevEndTime = prevEnd,
            canGoNext = offset < 0
        )
    }

    fun computeSixMonthSchedule(nowMillis: Long = System.currentTimeMillis()): SixMonthSchedule {
        val startCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.MONTH, -5)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = startCal.timeInMillis

        val keyFmt = keyFormat.synced()
        val shortFmt = shortMonthFormat.synced()
        val windows = ArrayList<MonthWindow>(6)
        val iterCal = startCal.clone() as Calendar
        repeat(6) {
            windows.add(
                MonthWindow(
                    key = keyFmt.format(iterCal.time),
                    label = shortFmt.format(iterCal.time)
                )
            )
            iterCal.add(Calendar.MONTH, 1)
        }

        val endCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }

        return SixMonthSchedule(
            startTime = start,
            endTime = endCal.timeInMillis,
            windows = windows
        )
    }

    private fun localDaysBetweenInclusive(startMillis: Long, endMillis: Long): Int {
        val sCal = Calendar.getInstance().apply { timeInMillis = startMillis }
        val eCal = Calendar.getInstance().apply { timeInMillis = endMillis }
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val sUtc = Calendar.getInstance(utc).apply {
            clear()
            set(sCal.get(Calendar.YEAR), sCal.get(Calendar.MONTH), sCal.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
        val eUtc = Calendar.getInstance(utc).apply {
            clear()
            set(eCal.get(Calendar.YEAR), eCal.get(Calendar.MONTH), eCal.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
        return (((eUtc - sUtc) / TimeUnit.DAYS.toMillis(1)) + 1L).toInt().coerceAtLeast(1)
    }
}
