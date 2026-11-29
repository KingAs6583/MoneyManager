package com.fidluc.moneymanager.feature.analytics

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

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
    val label: String
)

internal data class SixMonthSchedule(
    val startTime: Long,
    val endTime: Long,
    val windows: List<MonthWindow>
)

internal data class AdvanceTaxDueInfo(
    val dueDateLabel: String,
    val daysUntilDue: Int
)

/**
 * Thread-safe date boundary and statutory deadline helpers for Stats & Analytics.
 */
internal object StatsDateHelper {

    private val monthFormat = ThreadLocal.withInitial { SimpleDateFormat("MMMM yyyy", Locale.US) }
    private val dateSubtitleFormat =
        ThreadLocal.withInitial { SimpleDateFormat("d MMM yyyy", Locale.US) }
    private val shortMonthFormat = ThreadLocal.withInitial { SimpleDateFormat("MMM", Locale.US) }
    private val keyFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM", Locale.US) }
    private val dueFormat = ThreadLocal.withInitial { SimpleDateFormat("d MMM yyyy", Locale.US) }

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
        val label = monthFormat.get()!!.format(calendar.time)

        calendar.add(Calendar.MONTH, 1)
        val end = calendar.timeInMillis - 1
        val subFmt = dateSubtitleFormat.get()!!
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

        val keyFmt = keyFormat.get()!!
        val shortFmt = shortMonthFormat.get()!!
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

    /**
     * Resolves the next quarterly statutory Advance Tax due date (Jun 15, Sep 15, Dec 15, Mar 15).
     */
    fun computeNextAdvanceTaxDue(nowMillis: Long = System.currentTimeMillis()): AdvanceTaxDueInfo {
        val today = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val year = today.get(Calendar.YEAR)

        val candidates = listOf(
            Calendar.JUNE to 15,
            Calendar.SEPTEMBER to 15,
            Calendar.DECEMBER to 15
        ).map { (month, day) ->
            Calendar.getInstance().apply {
                clear()
                set(year, month, day, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            }
        } + listOf(
            Calendar.getInstance().apply {
                clear()
                set(year, Calendar.MARCH, 15, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            },
            Calendar.getInstance().apply {
                clear()
                set(year + 1, Calendar.MARCH, 15, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            }
        )

        val nextDue = candidates
            .filter { it.timeInMillis >= today.timeInMillis }
            .minByOrNull { it.timeInMillis }
            ?: candidates.last()

        val daysLeft = TimeUnit.MILLISECONDS
            .toDays(nextDue.timeInMillis - today.timeInMillis)
            .toInt()
            .coerceAtLeast(0)

        return AdvanceTaxDueInfo(
            dueDateLabel = dueFormat.get()!!.format(nextDue.time),
            daysUntilDue = daysLeft
        )
    }
}
