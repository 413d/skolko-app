package app.skolko.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

internal data class WidgetSizing(
    val compactWidth: Boolean,
    val compactVertical: Boolean,
    val pairTextSizeSp: Float,
    val quoteTextSizeSp: Float,
    val rateTextSizeSp: Float,
    val statusTextSizeSp: Float,
    val horizontalPaddingDp: Int,
    val verticalPaddingDp: Int,
    val rowVerticalPaddingDp: Int,
)

object WidgetRenderStateBuilder {
    fun build(
        config: WidgetConfig?,
        rates: RatesSnapshot?,
        converter: Converter,
        nowMillis: Long,
        isRefreshing: Boolean = false,
        refreshFailed: Boolean = false,
        compact: Boolean = false,
        locale: Locale = Locale.getDefault(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): WidgetRenderState {
        val statusLabel = rates?.let {
            if (compact) {
                RatesDateFormatter.formatCompact(it.fetchedAtMillis, nowMillis, zoneId)
            } else {
                RatesDateFormatter.format(it.fetchedAtMillis, nowMillis, zoneId)
            }
        }
        if (config == null || config.pairs.isEmpty()) {
            return WidgetRenderState(
                rows = emptyList(),
                statusLabel = statusLabel,
                isRefreshing = isRefreshing,
                refreshFailed = refreshFailed,
                isConfigured = false,
                compact = compact,
            )
        }
        val rows = WidgetPairsFormatter.buildRows(
            pairs = config.pairs.take(WidgetConfig.MAX_PAIRS),
            rates = rates,
            converter = converter,
            locale = locale,
            compact = compact,
        )
        return WidgetRenderState(
            rows = rows,
            statusLabel = statusLabel,
            isRefreshing = isRefreshing,
            refreshFailed = refreshFailed,
            isConfigured = true,
            compact = compact,
        )
    }
}

object CurrencyPairsWidgetUpdater {
    const val REFRESH_TIMEOUT_MS = 6_500L
    internal const val COMPACT_WIDTH_THRESHOLD_DP = 200
    internal const val SHORT_HEIGHT_THRESHOLD_DP = 160
    private const val REQUEST_CODE_OPEN_APP = 10_000
    private const val REQUEST_CODE_REFRESH = 10_001
    private const val REQUEST_CODE_CONFIG_OFFSET = 20_000
    private const val REFRESHING_ICON_ALPHA = 115
    private const val FULL_ICON_ALPHA = 255

    private val refreshInFlight = AtomicBoolean(false)
    private val updateMutex = Mutex()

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
    private val QUOTE_TEXT_IDS = intArrayOf(
        R.id.widget_quote_0,
        R.id.widget_quote_1,
        R.id.widget_quote_2,
        R.id.widget_quote_3,
        R.id.widget_quote_4,
    )
    private val RATE_TEXT_IDS = intArrayOf(
        R.id.widget_rate_0,
        R.id.widget_rate_1,
        R.id.widget_rate_2,
        R.id.widget_rate_3,
        R.id.widget_rate_4,
    )

    internal fun isCompactWidth(minWidthDp: Int): Boolean =
        minWidthDp <= 0 || minWidthDp < COMPACT_WIDTH_THRESHOLD_DP

    internal fun formatQuoteLabel(to: String, compact: Boolean): String =
        if (compact) "/$to" else " / $to"

    internal fun formatPairLabel(from: String, to: String, compact: Boolean): String =
        "$from${formatQuoteLabel(to, compact)}"

    internal fun isMissingRate(formattedRate: String): Boolean = formattedRate == "—"

    internal fun resolveSizing(
        minWidthDp: Int,
        minHeightDp: Int,
        rowCount: Int,
    ): WidgetSizing {
        val compactWidth = isCompactWidth(minWidthDp)
        val shortHeight = minHeightDp <= 0 || minHeightDp < SHORT_HEIGHT_THRESHOLD_DP
        val denseRows = shortHeight && rowCount >= 4
        return when {
            denseRows -> WidgetSizing(
                compactWidth = compactWidth,
                compactVertical = true,
                pairTextSizeSp = 11.5f,
                quoteTextSizeSp = 11f,
                rateTextSizeSp = 12f,
                statusTextSizeSp = 11f,
                horizontalPaddingDp = if (compactWidth) 12 else 16,
                verticalPaddingDp = 8,
                rowVerticalPaddingDp = 0,
            )
            compactWidth -> WidgetSizing(
                compactWidth = true,
                compactVertical = false,
                pairTextSizeSp = if (shortHeight) 12.5f else 14f,
                quoteTextSizeSp = if (shortHeight) 11f else 12f,
                rateTextSizeSp = if (shortHeight) 13.5f else 15f,
                statusTextSizeSp = 11f,
                horizontalPaddingDp = 12,
                verticalPaddingDp = if (shortHeight) 10 else 14,
                rowVerticalPaddingDp = if (shortHeight) 2 else 4,
            )
            shortHeight -> WidgetSizing(
                compactWidth = false,
                compactVertical = false,
                pairTextSizeSp = 14f,
                quoteTextSizeSp = 12f,
                rateTextSizeSp = 15f,
                statusTextSizeSp = 11.5f,
                horizontalPaddingDp = 16,
                verticalPaddingDp = 12,
                rowVerticalPaddingDp = 2,
            )
            else -> WidgetSizing(
                compactWidth = false,
                compactVertical = false,
                pairTextSizeSp = 15.5f,
                quoteTextSizeSp = 13f,
                rateTextSizeSp = 16.5f,
                statusTextSizeSp = 12f,
                horizontalPaddingDp = 18,
                verticalPaddingDp = 16,
                rowVerticalPaddingDp = 4,
            )
        }
    }

    internal suspend fun executeBoundedRefresh(
        timeoutMs: Long = REFRESH_TIMEOUT_MS,
        refresh: suspend () -> Result<Unit>,
    ): Boolean = withTimeoutOrNull(timeoutMs) { refresh() }?.isSuccess == true

    internal suspend fun runExclusiveRefresh(
        inFlight: AtomicBoolean,
        timeoutMs: Long = REFRESH_TIMEOUT_MS,
        onStart: suspend () -> Unit,
        refresh: suspend () -> Result<Unit>,
        onFinish: suspend (Boolean) -> Unit,
    ): Boolean {
        if (!inFlight.compareAndSet(false, true)) return false
        return try {
            onStart()
            val succeeded = executeBoundedRefresh(timeoutMs = timeoutMs, refresh = refresh)
            onFinish(succeeded)
            succeeded
        } finally {
            inFlight.set(false)
        }
    }

    fun notifyRatesUpdated(context: Context) {
        if (refreshInFlight.get()) return
        val appContext = context.applicationContext
        val ids = installedWidgetIds(appContext)
        if (ids.isEmpty()) return
        val app = appContext as? App ?: return
        app.container.widgetScope.launch {
            updateWidgets(appContext, ids)
        }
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

        updateMutex.withLock {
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
                val options = manager.getAppWidgetOptions(appWidgetId)
                val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
                val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
                val config = snapshot.configs[appWidgetId]
                val sizing = resolveSizing(
                    minWidthDp = minWidthDp,
                    minHeightDp = minHeightDp,
                    rowCount = config?.pairs?.size ?: 0,
                )
                val renderState = WidgetRenderStateBuilder.build(
                    config = config,
                    rates = rates,
                    converter = container.converter,
                    nowMillis = nowMillis,
                    isRefreshing = isRefreshing,
                    refreshFailed = refreshFailed,
                    compact = sizing.compactWidth,
                )
                val views = buildRemoteViews(appContext, appWidgetId, renderState, sizing)
                manager.updateAppWidget(appWidgetId, views)
            }
        }
    }

    suspend fun refreshFromWidget(context: Context) {
        val appContext = context.applicationContext
        val ids = installedWidgetIds(appContext)
        if (ids.isEmpty()) return
        val app = appContext as? App ?: return
        val container = app.container

        runExclusiveRefresh(
            inFlight = refreshInFlight,
            timeoutMs = REFRESH_TIMEOUT_MS,
            onStart = {
                updateWidgets(appContext, ids, isRefreshing = true, refreshFailed = false)
            },
            refresh = {
                withContext(Dispatchers.IO) {
                    container.ratesRepository.refresh(force = true)
                }
            },
            onFinish = { succeeded ->
                updateWidgets(appContext, ids, isRefreshing = false, refreshFailed = !succeeded)
            },
        )
    }

    private fun installedWidgetIds(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context)
        return manager.getAppWidgetIds(ComponentName(context, CurrencyPairsWidgetProvider::class.java))
    }

    private fun buildRemoteViews(
        context: Context,
        appWidgetId: Int,
        state: WidgetRenderState,
        sizing: WidgetSizing,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_currency_pairs)
        val horizontalPx = dpToPx(context, sizing.horizontalPaddingDp)
        val verticalPx = dpToPx(context, sizing.verticalPaddingDp)
        val rowVerticalPx = dpToPx(context, sizing.rowVerticalPaddingDp)
        views.setViewPadding(android.R.id.background, horizontalPx, verticalPx, horizontalPx, verticalPx)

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
                    views.setViewPadding(ROW_CONTAINER_IDS[i], 0, rowVerticalPx, 0, rowVerticalPx)
                    views.setTextViewText(PAIR_TEXT_IDS[i], row.from)
                    views.setTextViewText(QUOTE_TEXT_IDS[i], formatQuoteLabel(row.to, state.compact))
                    views.setTextViewText(RATE_TEXT_IDS[i], row.formattedRate)
                    views.setTextViewTextSize(PAIR_TEXT_IDS[i], TypedValue.COMPLEX_UNIT_SP, sizing.pairTextSizeSp)
                    views.setTextViewTextSize(QUOTE_TEXT_IDS[i], TypedValue.COMPLEX_UNIT_SP, sizing.quoteTextSizeSp)
                    views.setTextViewTextSize(RATE_TEXT_IDS[i], TypedValue.COMPLEX_UNIT_SP, sizing.rateTextSizeSp)
                    val rateColorRes = if (isMissingRate(row.formattedRate)) {
                        R.color.widget_text_secondary
                    } else {
                        R.color.widget_text_primary
                    }
                    setTextColorResource(views, context, RATE_TEXT_IDS[i], rateColorRes)
                }
            }
        }

        val statusText = if (state.compact) {
            when {
                state.isRefreshing -> context.getString(R.string.widget_refreshing_compact)
                state.refreshFailed -> context.getString(R.string.widget_offline_compact)
                state.statusLabel != null -> state.statusLabel
                else -> context.getString(R.string.widget_no_rates_compact)
            }
        } else {
            when {
                state.isRefreshing -> context.getString(R.string.rates_refreshing)
                state.refreshFailed -> context.getString(R.string.rates_offline)
                state.statusLabel != null -> context.getString(R.string.rates_updated, state.statusLabel)
                else -> context.getString(R.string.widget_no_rates)
            }
        }
        views.setTextViewText(R.id.widget_status, statusText)
        views.setTextViewTextSize(R.id.widget_status, TypedValue.COMPLEX_UNIT_SP, sizing.statusTextSizeSp)
        views.setInt(
            R.id.widget_btn_refresh,
            "setImageAlpha",
            if (state.isRefreshing) REFRESHING_ICON_ALPHA else FULL_ICON_ALPHA,
        )

        val bodyPendingIntent = if (state.isConfigured) {
            buildOpenAppPendingIntent(context)
        } else {
            buildConfigPendingIntent(context, appWidgetId)
        }
        views.setOnClickPendingIntent(android.R.id.background, bodyPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_pairs_container, bodyPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_status, bodyPendingIntent)
        views.setOnClickPendingIntent(R.id.widget_btn_refresh, buildRefreshPendingIntent(context))

        return views
    }

    private fun dpToPx(context: Context, dp: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics,
        ).toInt()

    private fun setTextColorResource(
        views: RemoteViews,
        context: Context,
        viewId: Int,
        @ColorRes colorRes: Int,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(viewId, "setTextColor", colorRes)
        } else {
            views.setTextColor(viewId, context.getColor(colorRes))
        }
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
        val intent = Intent(context, WidgetRefreshReceiver::class.java).apply {
            action = WidgetRefreshReceiver.ACTION_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REFRESH,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
