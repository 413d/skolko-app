package app.skolko.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import app.skolko.App
import app.skolko.MainActivity
import app.skolko.R
import app.skolko.domain.Converter
import app.skolko.domain.RatesDateFormatter
import app.skolko.domain.RatesSnapshot
import app.skolko.domain.WidgetConfig
import app.skolko.domain.WidgetPairsFormatter
import app.skolko.domain.WidgetRenderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.Locale

object WidgetRenderStateBuilder {
    fun build(
        config: WidgetConfig?,
        rates: RatesSnapshot?,
        converter: Converter,
        nowMillis: Long,
        isRefreshing: Boolean = false,
        refreshFailed: Boolean = false,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): WidgetRenderState {
        if (config == null || config.pairs.isEmpty()) {
            return WidgetRenderState(
                rows = emptyList(),
                statusLabel = rates?.let { RatesDateFormatter.format(it.fetchedAtMillis, nowMillis, zoneId) },
                isRefreshing = isRefreshing,
                refreshFailed = refreshFailed,
                isConfigured = false,
            )
        }
        val rows = WidgetPairsFormatter.buildRows(
            pairs = config.pairs.take(WidgetConfig.MAX_PAIRS),
            rates = rates,
            converter = converter,
            locale = locale,
        )
        return WidgetRenderState(
            rows = rows,
            statusLabel = rates?.let { RatesDateFormatter.format(it.fetchedAtMillis, nowMillis, zoneId) },
            isRefreshing = isRefreshing,
            refreshFailed = refreshFailed,
            isConfigured = true,
        )
    }
}

object CurrencyPairsWidgetUpdater {
    const val REFRESH_TIMEOUT_MS = 8_500L
    private const val REQUEST_CODE_OPEN_APP = 10_000
    private const val REQUEST_CODE_REFRESH = 10_001
    private const val REQUEST_CODE_CONFIG_OFFSET = 20_000

    private val ROW_CONTAINER_IDS = intArrayOf(
        R.id.widget_row_0,
        R.id.widget_row_1,
        R.id.widget_row_2,
        R.id.widget_row_3,
        R.id.widget_row_4,
    )
    private val PAIR_TEXT_IDS = intArrayOf(
        R.id.widget_pair_0,
        R.id.widget_pair_1,
        R.id.widget_pair_2,
        R.id.widget_pair_3,
        R.id.widget_pair_4,
    )
    private val RATE_TEXT_IDS = intArrayOf(
        R.id.widget_rate_0,
        R.id.widget_rate_1,
        R.id.widget_rate_2,
        R.id.widget_rate_3,
        R.id.widget_rate_4,
    )

    internal suspend fun executeBoundedRefresh(
        timeoutMs: Long = REFRESH_TIMEOUT_MS,
        refresh: suspend () -> Result<Unit>,
    ): Boolean = withTimeoutOrNull(timeoutMs) { refresh() }?.isSuccess == true

    fun notifyRatesUpdated(context: Context) {
        val appContext = context.applicationContext
        val ids = installedWidgetIds(appContext)
        if (ids.isEmpty()) return
        val app = appContext as? App ?: return
        app.container.widgetScope.launch {
            updateWidgets(appContext, ids)
        }
    }

    suspend fun updateAll(
        context: Context,
        isRefreshing: Boolean = false,
        refreshFailed: Boolean = false,
    ) {
        val appContext = context.applicationContext
        val ids = installedWidgetIds(appContext)
        if (ids.isEmpty()) return
        updateWidgets(appContext, ids, isRefreshing = isRefreshing, refreshFailed = refreshFailed)
    }

    suspend fun updateWidgets(
        context: Context,
        appWidgetIds: IntArray,
        isRefreshing: Boolean = false,
        refreshFailed: Boolean = false,
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        val app = appContext as? App ?: return
        val container = app.container

        val snapshot = withContext(Dispatchers.IO) {
            container.appStore.loadWidgetsSnapshot(appWidgetIds)
        }
        val inMemoryRates = container.ratesRepository.rates.value
        val rates = when {
            inMemoryRates == null -> snapshot.cachedRates
            snapshot.cachedRates == null -> inMemoryRates
            inMemoryRates.fetchedAtMillis >= snapshot.cachedRates.fetchedAtMillis -> inMemoryRates
            else -> snapshot.cachedRates
        }
        val nowMillis = System.currentTimeMillis()
        val manager = AppWidgetManager.getInstance(appContext)

        for (appWidgetId in appWidgetIds) {
            val renderState = WidgetRenderStateBuilder.build(
                config = snapshot.configs[appWidgetId],
                rates = rates,
                converter = container.converter,
                nowMillis = nowMillis,
                isRefreshing = isRefreshing,
                refreshFailed = refreshFailed,
            )
            val views = buildRemoteViews(appContext, appWidgetId, renderState)
            manager.updateAppWidget(appWidgetId, views)
        }
    }

    suspend fun refreshFromWidget(context: Context) {
        val appContext = context.applicationContext
        val ids = installedWidgetIds(appContext)
        if (ids.isEmpty()) return
        val app = appContext as? App ?: return
        val container = app.container

        updateWidgets(appContext, ids, isRefreshing = true, refreshFailed = false)
        val succeeded = withContext(Dispatchers.IO) {
            executeBoundedRefresh { container.ratesRepository.refresh(force = true) }
        }
        updateWidgets(appContext, ids, isRefreshing = false, refreshFailed = !succeeded)
    }

    private fun installedWidgetIds(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context)
        return manager.getAppWidgetIds(ComponentName(context, CurrencyPairsWidgetProvider::class.java))
    }

    private fun buildRemoteViews(
        context: Context,
        appWidgetId: Int,
        state: WidgetRenderState,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_currency_pairs)

        if (!state.isConfigured || state.rows.isEmpty()) {
            views.setViewVisibility(R.id.widget_empty_hint, View.VISIBLE)
            for (i in ROW_CONTAINER_IDS.indices) {
                views.setViewVisibility(ROW_CONTAINER_IDS[i], View.GONE)
            }
        } else {
            views.setViewVisibility(R.id.widget_empty_hint, View.GONE)
            for (i in ROW_CONTAINER_IDS.indices) {
                val row = state.rows.getOrNull(i)
                if (row == null) {
                    views.setViewVisibility(ROW_CONTAINER_IDS[i], View.GONE)
                } else {
                    views.setViewVisibility(ROW_CONTAINER_IDS[i], View.VISIBLE)
                    views.setTextViewText(PAIR_TEXT_IDS[i], "${row.from} → ${row.to}")
                    views.setTextViewText(RATE_TEXT_IDS[i], row.formattedRate)
                }
            }
        }

        val statusText = when {
            state.isRefreshing -> context.getString(R.string.rates_refreshing)
            state.refreshFailed -> context.getString(R.string.rates_offline)
            state.statusLabel != null -> context.getString(R.string.rates_updated, state.statusLabel)
            else -> context.getString(R.string.widget_no_rates)
        }
        views.setTextViewText(R.id.widget_status, statusText)

        val configPendingIntent = buildConfigPendingIntent(context, appWidgetId)
        val bodyPendingIntent = if (state.isConfigured) {
            buildOpenAppPendingIntent(context)
        } else {
            configPendingIntent
        }
        views.setOnClickPendingIntent(R.id.widget_pairs_container, bodyPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_btn_settings, configPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_btn_refresh, buildRefreshPendingIntent(context))

        return views
    }

    private fun buildOpenAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildConfigPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, WidgetConfigActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            data = "skolko://widget/$appWidgetId".toUri()
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_CONFIG_OFFSET + appWidgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildRefreshPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, CurrencyPairsWidgetProvider::class.java).apply {
            action = CurrencyPairsWidgetProvider.ACTION_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REFRESH,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
