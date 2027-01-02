package com.fidluc.moneymanager.core.automation

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fidluc.moneymanager.BuildConfig
import com.fidluc.moneymanager.MainActivity
import com.fidluc.moneymanager.MoneyManagerApplication
import com.fidluc.moneymanager.core.utils.AppLogger
import com.fidluc.moneymanager.core.utils.FinancialMathUtils
import com.fidluc.moneymanager.core.utils.NotificationUtils
import com.fidluc.moneymanager.core.utils.PermissionManager
import com.fidluc.moneymanager.domain.tax.UniversalAdvanceTaxEngine
import com.fidluc.moneymanager.domain.tax.UniversalTaxEngine
import com.fidluc.moneymanager.feature.tax.TaxFyBoundaryHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Periodic offline WorkManager worker that notifies the user ahead of an upcoming
 * unfulfilled Advance / Estimated Tax milestone based on their active Tax Profile.
 */
class TaxReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "TaxReminderWorker"
        const val WORK_NAME = "tax_deadline_reminder_daily"
        private const val NOTIFICATION_ID = 4081

        /**
         * Returns true when tax reminders should be skipped because the build is not debug
         * or either notification toggle is disabled.
         */
        internal fun shouldSkipForFeatureGate(
            isDebugBuild: Boolean,
            notificationsEnabled: Boolean,
            taxRemindersEnabled: Boolean
        ): Boolean = !isDebugBuild || shouldSkipForToggleGates(
            notificationsEnabled = notificationsEnabled,
            taxRemindersEnabled = taxRemindersEnabled
        )

        /**
         * Returns true when tax reminders should be skipped because either the master
         * notification toggle or the tax reminder toggle is disabled.
         */
        internal fun shouldSkipForToggleGates(
            notificationsEnabled: Boolean,
            taxRemindersEnabled: Boolean
        ): Boolean = !notificationsEnabled || !taxRemindersEnabled

        /**
         * Evaluates whether a milestone notification should be sent and executes [onNotify] +
         * [onMarkNotified] only when OS notification permission is granted.
         * Returns true if a notification was dispatched.
         */
        internal suspend fun dispatchMilestoneIfAllowed(
            milestoneKey: String,
            lastNotifiedKey: String?,
            hasPermission: Boolean,
            onPermissionDenied: () -> Unit,
            onNotify: suspend () -> Unit,
            onMarkNotified: suspend (String) -> Unit
        ): Boolean {
            if (milestoneKey == lastNotifiedKey) return false
            if (!hasPermission) {
                onPermissionDenied()
                return false
            }
            onNotify()
            onMarkNotified(milestoneKey)
            return true
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!BuildConfig.DEBUG) {
            return@withContext Result.success()
        }
        val app = applicationContext as? MoneyManagerApplication
            ?: return@withContext Result.failure()

        val settings = app.appSettingsDataStore
        if (shouldSkipForFeatureGate(
                isDebugBuild = BuildConfig.DEBUG,
                notificationsEnabled = settings.notificationsFlow.first(),
                taxRemindersEnabled = settings.taxRemindersEnabledFlow.first()
            )
        ) {
            return@withContext Result.success()
        }

        return@withContext try {
            val profile = app.taxTemplateRepository.activeProfileFlow.first()
            val boundary = TaxFyBoundaryHelper.compute(0, profile.fiscalYearStartMonth)
            val incomeCats = app.transactionRepository
                .observeCategoryIncomeBetween(boundary.startTime, boundary.endTime)
                .first()
            val ytdIncome = incomeCats.sumOf { it.totalAmount }
            val prepaid = app.transactionRepository
                .observePrepaidTaxTotalsBetween(boundary.startTime, boundary.endTime)
                .first()

            val assessment = UniversalTaxEngine.calculateTax(
                grossIncome = ytdIncome,
                profile = profile
            )
            val netEstimatedLiability = (assessment.totalTaxLiability - prepaid.tdsWithheld)
                .coerceAtLeast(0.0)

            val milestones = UniversalAdvanceTaxEngine.computeMilestones(
                netEstimatedTaxLiability = netEstimatedLiability,
                cumulativeAdvanceTaxPaidSoFar = prepaid.advanceTaxPaid,
                fiscalYearStartMillis = boundary.startTime,
                profile = profile
            )

            val leadDays = settings.taxReminderLeadDaysFlow.first().coerceIn(1, 30)
            val leadMillis = TimeUnit.DAYS.toMillis(leadDays.toLong())
            val now = System.currentTimeMillis()
            val lastKey = settings.lastNotifiedTaxMilestoneKeyFlow.first()

            val upcoming = milestones.firstOrNull { m ->
                !m.isFulfilled &&
                        m.shortfallAmount > 0.0 &&
                        m.dueDateTimestamp >= now &&
                        (m.dueDateTimestamp - now) <= leadMillis
            }

            if (upcoming != null) {
                val key = "${boundary.label}_${upcoming.quarterName}"
                dispatchMilestoneIfAllowed(
                    milestoneKey = key,
                    lastNotifiedKey = lastKey,
                    hasPermission = PermissionManager.hasNotificationPermission(applicationContext),
                    onPermissionDenied = {
                        AppLogger.w(
                            TAG,
                            "Skipping tax reminder for $key: POST_NOTIFICATIONS denied"
                        )
                    },
                    onNotify = {
                        val currencySymbol = settings.currencySymbolFlow.first()
                        val formattedShortfall = "$currencySymbol${
                            FinancialMathUtils.roundFiat(upcoming.shortfallAmount)
                        }"
                        val intent = Intent(applicationContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        NotificationUtils.showNotification(
                            context = applicationContext,
                            notificationId = NOTIFICATION_ID,
                            title = "Estimated Tax Due (${upcoming.dueDateLabel})",
                            message = "${upcoming.quarterName} (${upcoming.cumulativePercentage.toInt()}%) shortfall: $formattedShortfall",
                            intent = intent
                        )
                    },
                    onMarkNotified = { notifiedKey ->
                        settings.setLastNotifiedTaxMilestoneKey(notifiedKey)
                        AppLogger.i(TAG, "Sent tax reminder for $notifiedKey")
                    }
                )
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e(TAG, "Tax reminder check failed", e)
            Result.retry()
        }
    }
}
