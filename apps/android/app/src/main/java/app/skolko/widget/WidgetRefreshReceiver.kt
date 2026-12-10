package app.skolko.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.skolko.App
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class WidgetRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REFRESH) return
        val app = context.applicationContext as? App ?: return
        val pendingResult = goAsync()
        app.container.widgetScope.launch {
            try {
                CurrencyPairsWidgetUpdater.refreshFromWidget(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Prevent widget refresh failures from crashing the app process.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "app.skolko.widget.ACTION_REFRESH"
    }
}
