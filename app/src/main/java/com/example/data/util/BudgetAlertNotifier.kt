package com.example.data.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object BudgetAlertNotifier {

    const val CHANNEL_ID = "budget_warnings_channel"
    private const val PREFS_NAME = "rupee_ledger_budget_alerts"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Budget Warning Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifies when monthly category or overall expenses exceed 80% of your budget limit."
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun clearAlertStateForBudget(context: Context, budgetId: String, monthKey: String) {
        if (budgetId.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefix = "${budgetId}_${monthKey}_"
        val matchingKeys = prefs.all.keys.filter { it.startsWith(prefix) }
        if (matchingKeys.isNotEmpty()) {
            prefs.edit().apply {
                matchingKeys.forEach { remove(it) }
            }.apply()
        }
    }

    /**
     * Posts Android system notifications for any [alerts] not previously notified for the same
     * (budgetId + monthKey + alertTierKey), or all alerts when [forceNotifyIfAlreadyAlerted] is true.
     *
     * Returns the subset of [alerts] whose threshold tier was newly reached/notified.
     */
    @SuppressLint("MissingPermission")
    fun notifyBudgetAlerts(
        context: Context,
        alerts: List<BudgetAlertSummary>,
        forceNotifyIfAlreadyAlerted: Boolean = false
    ): List<BudgetAlertSummary> {
        if (alerts.isEmpty()) return emptyList()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val newlyTriggered = alerts.filter { alert ->
            if (!alert.isWarningOrAbove) return@filter false
            val key = "${alert.budget.id}_${alert.month.keyString()}_${alert.alertTierKey}"
            forceNotifyIfAlreadyAlerted || !prefs.getBoolean(key, false)
        }
        if (newlyTriggered.isEmpty()) return emptyList()

        // Always record alert tier even if OS notification permission is currently denied,
        // while callers can still display in-app warning banners/snackbars.
        prefs.edit().apply {
            newlyTriggered.forEach { alert ->
                val key = "${alert.budget.id}_${alert.month.keyString()}_${alert.alertTierKey}"
                putBoolean(key, true)
            }
        }.apply()

        if (!hasNotificationPermission(context)) {
            return newlyTriggered
        }

        ensureChannel(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_BUDGET_ALERTS, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            9012,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationManager = NotificationManagerCompat.from(context)
        newlyTriggered.forEach { alert ->
            val title = alert.buildAlertTitle()
            val body = alert.buildAlertBody()
            val notifId = ("budget_${alert.budget.id}_${alert.month.keyString()}").hashCode()
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_budget_warning)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            runCatching {
                notificationManager.notify(notifId, notification)
            }
        }
        return newlyTriggered
    }

    const val EXTRA_OPEN_BUDGET_ALERTS = "extra_open_budget_alerts"
}
