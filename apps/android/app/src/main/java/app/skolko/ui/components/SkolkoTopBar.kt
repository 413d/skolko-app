package app.skolko.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.skolko.R
import app.skolko.domain.ThemeMode
import app.skolko.ui.theme.SkolkoBrandTitleStyle
import java.util.Locale

@Composable
fun SkolkoTopBar(
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_skolko_logo),
            contentDescription = stringResource(R.string.cd_logo),
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.app_name).uppercase(Locale.ROOT),
            style = SkolkoBrandTitleStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        val (themeIconRes, themeDescRes) = when (themeMode) {
            ThemeMode.SYSTEM -> R.drawable.ic_theme_system to R.string.cd_theme_system
            ThemeMode.LIGHT -> R.drawable.ic_theme_light to R.string.cd_theme_light
            ThemeMode.DARK -> R.drawable.ic_theme_dark to R.string.cd_theme_dark
        }
        IconButton(onClick = onCycleTheme) {
            Icon(
                painter = painterResource(themeIconRes),
                contentDescription = stringResource(themeDescRes),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
