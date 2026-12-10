package app.skolko.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import app.skolko.App
import kotlinx.coroutines.launch

class CurrencyPairsWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            val app = context.applicationContext as? App ?: return
            val pendingResult = goAsync()
            app.container.widgetScope.launch {
                try {
                    CurrencyPairsWidgetUpdater.refreshFromWidget(context)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val app = context.applicationContext as? App ?: return
        val pendingResult = goAsync()
        app.container.widgetScope.launch {
            try {
                CurrencyPairsWidgetUpdater.updateWidgets(context, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val app = context.applicationContext as? App ?: return
        val pendingResult = goAsync()
        app.container.widgetScope.launch {
            try {
                CurrencyPairsWidgetUpdater.updateWidgets(context, intArrayOf(appWidgetId))
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val app = context.applicationContext as? App ?: return
        val pendingResult = goAsync()
        app.container.widgetScope.launch {
            try {
                app.container.appStore.deleteWidgetConfigs(appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "app.skolko.widget.ACTION_REFRESH"
    }
}
