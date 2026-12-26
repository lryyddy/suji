package com.suji.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.suji.app.MainActivity
import com.suji.app.QuickRecordActivity
import com.suji.app.R
import com.suji.app.SuJiApp
import com.suji.app.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 1×1 极简精致记账微卡（适配小米 HyperOS 等独立规格桌面）
 */
class SuJiWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateCompactWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_DATE_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            requestUpdate(context)
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)

            val compactIds = manager.getAppWidgetIds(
                ComponentName(appContext, SuJiWidgetProvider::class.java)
            )
            if (compactIds.isNotEmpty()) {
                updateCompactWidgets(appContext, manager, compactIds)
            }

            val squareIds = manager.getAppWidgetIds(
                ComponentName(appContext, SuJiSquareWidgetProvider::class.java)
            )
            if (squareIds.isNotEmpty()) {
                CoroutineScope(Dispatchers.IO).launch {
                    updateSquareWidgetsNow(appContext, manager, squareIds)
                }
            }
        }

        internal fun buildQuickRecordPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, QuickRecordActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                1001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal fun buildMainPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                1002,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal fun updateCompactWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val quickPending = buildQuickRecordPendingIntent(context)
            val views = RemoteViews(context.packageName, R.layout.widget_suji_compact).apply {
                setOnClickPendingIntent(R.id.widget_compact_root, quickPending)
            }
            for (id in appWidgetIds) {
                manager.updateAppWidget(id, views)
            }
        }

        internal suspend fun updateSquareWidgetsNow(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val app = context.applicationContext as? SuJiApp
            // 读取隐藏偏好失败时按隐私优先（默认遮挡），避免意外暴露金额
            val hideAmounts = runCatching {
                app?.preferences?.getHideAmounts() ?: true
            }.getOrDefault(true)

            val monthText: String
            val todayText: String
            if (hideAmounts) {
                monthText = "****"
                todayText = "今日 ****"
            } else {
                val monthResult = runCatching { app?.repository?.getCurrentMonthExpenseCents() }
                val todayResult = runCatching { app?.repository?.getTodayExpenseCents() }
                val monthCents = monthResult.getOrNull()
                val todayCents = todayResult.getOrNull()
                monthText = if (monthCents != null) {
                    FormatUtils.formatCurrency(monthCents)
                } else {
                    "暂不可用"
                }
                todayText = if (todayCents != null) {
                    "今日 ${FormatUtils.formatCurrency(todayCents)}"
                } else {
                    "今日 暂不可用"
                }
            }

            val monthTag = "${LocalDate.now().monthValue}月"
            val quickPending = buildQuickRecordPendingIntent(context)
            val mainPending = buildMainPendingIntent(context)

            val views = RemoteViews(context.packageName, R.layout.widget_suji_square).apply {
                setTextViewText(R.id.widget_square_month_chip, monthTag)
                setTextViewText(R.id.widget_square_month_amount, monthText)
                setTextViewText(R.id.widget_square_today_amount, todayText)
                setOnClickPendingIntent(R.id.widget_square_header, mainPending)
                setOnClickPendingIntent(R.id.widget_square_summary, mainPending)
                setOnClickPendingIntent(R.id.widget_square_add_btn, quickPending)
            }

            for (id in appWidgetIds) {
                manager.updateAppWidget(id, views)
            }
        }
    }
}
