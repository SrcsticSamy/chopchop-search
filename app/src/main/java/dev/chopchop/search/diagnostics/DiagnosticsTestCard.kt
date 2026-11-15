package dev.chopchop.search.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.chopchop.search.theme.SignalRed
import dev.chopchop.search.theme.SignalRedTextDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun TestBackgroundLaunchCard(
    onTestBackgroundLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var countdownSeconds by remember { mutableIntStateOf(0) }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    Surface(
        modifier = modifier.fillMaxWidth().testTag("test_background_launch_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Background Launch Test",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (countdownSeconds > 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SignalRed.copy(alpha = 0.15f),
                    ) {
                        Text(
                            text = "${countdownSeconds}s",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style =
                                MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) SignalRedTextDark else SignalRed,
                                ),
                        )
                    }
                }
            }

            Text(
                text = "Tap, then immediately press Home. Tests if Android or OEM ROM blocks background activity launches.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = {
                    onTestBackgroundLaunch()
                    countdownSeconds = 3
                    scope.launch {
                        while (countdownSeconds > 0) {
                            delay(1000L)
                            countdownSeconds--
                        }
                    }
                },
                enabled = countdownSeconds == 0,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("test_background_launch_button"),
                shape = RoundedCornerShape(50),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
            ) {
                Text(
                    text =
                        if (countdownSeconds > 0) {
                            "Launching in ${countdownSeconds}s... Press Home now"
                        } else {
                            "Test Background Launch (3s)"
                        },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
