package app.skolko.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.skolko.App
import app.skolko.ui.theme.SkolkoTheme
import app.skolko.ui.theme.resolveDarkTheme
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    private val viewModel: WidgetConfigViewModel by lazy(LazyThreadSafetyMode.NONE) {
        ViewModelProvider(
            this,
            WidgetConfigViewModel.Factory((application as App).container, appWidgetId),
        )[WidgetConfigViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = resolveDarkTheme(uiState.themeMode)

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                    ) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                    ) { darkTheme },
                )
                onDispose {}
            }

            SkolkoTheme(darkTheme = darkTheme) {
                WidgetConfigScreen(
                    state = uiState,
                    onUpdateFrom = viewModel::onUpdateFrom,
                    onUpdateTo = viewModel::onUpdateTo,
                    onSwapPair = viewModel::onSwapPair,
                    onAddPair = viewModel::onAddPair,
                    onRemovePair = viewModel::onRemovePair,
                    onRetryRates = viewModel::onRetryRates,
                    onSave = ::onSaveAndFinish,
                    onCancel = ::finish,
                )
            }
        }
    }

    private fun onSaveAndFinish() {
        viewModel.save {
            lifecycleScope.launch {
                CurrencyPairsWidgetUpdater.updateWidgets(
                    context = this@WidgetConfigActivity,
                    appWidgetIds = intArrayOf(appWidgetId),
                )
                val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                setResult(RESULT_OK, resultIntent)
                finish()
            }
        }
    }
}
