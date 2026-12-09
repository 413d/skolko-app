package app.skolko.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.skolko.R
import app.skolko.domain.ThemeMode
import app.skolko.ui.theme.SkolkoBrandTitleStyle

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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_skolko_logo),
                    contentDescription = stringResource(R.string.cd_logo),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = SkolkoBrandTitleStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        val (themeIconRes, themeDescRes) = when (themeMode) {
            ThemeMode.SYSTEM -> R.drawable.ic_theme_system to R.string.cd_theme_system
            ThemeMode.LIGHT -> R.drawable.ic_theme_light to R.string.cd_theme_light
            ThemeMode.DARK -> R.drawable.ic_theme_dark to R.string.cd_theme_dark
        }
        Surface(
            onClick = onCycleTheme,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(40.dp)
                .semantics { role = Role.Button },
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = themeIconRes to themeDescRes,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "themeIcon",
                ) { (iconRes, descRes) ->
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = stringResource(descRes),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
