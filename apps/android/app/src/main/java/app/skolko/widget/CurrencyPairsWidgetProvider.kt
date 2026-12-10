package app.skolko.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import app.skolko.App
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class CurrencyPairsWidgetProvider : AppWidgetProvider() {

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
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Prevent widget IPC or storage failures from crashing the app process.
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
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Prevent widget IPC or storage failures from crashing the app process.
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
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Prevent DataStore write failures during cleanup from crashing the process.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
