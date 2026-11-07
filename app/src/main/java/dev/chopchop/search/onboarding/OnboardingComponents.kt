package dev.chopchop.search.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class DotState {
    GRANTED,
    PENDING_REQUIRED,
    MISSING_REQUIRED,
    OPTIONAL_PENDING,
}

@Composable
internal fun ProgressDot(
    status: DotState,
    modifier: Modifier = Modifier,
) {
    val dotModifier = modifier.size(8.dp)
    when (status) {
        DotState.GRANTED -> {
            Box(
                modifier =
                    dotModifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface),
            )
        }
        DotState.MISSING_REQUIRED -> {
            Box(
                modifier =
                    dotModifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
        DotState.PENDING_REQUIRED -> {
            Box(
                modifier =
                    dotModifier
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
        DotState.OPTIONAL_PENDING -> {
            Box(
                modifier =
                    dotModifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
    }
}

@Composable
internal fun NothingStatusPill(
    isGranted: Boolean,
    grantedLabel: String,
    pendingLabel: String,
    isRequired: Boolean,
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()
    val emeraldText = if (isDark) Color(0xFF6EE7A0) else Color(0xFF136C31)
    val emeraldBg = emeraldText.copy(alpha = if (isDark) 0.15f else 0.10f)

    Surface(
        shape = RoundedCornerShape(50),
        color =
            if (isGranted) {
                emeraldBg
            } else if (isRequired) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        modifier = modifier.heightIn(min = 24.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isGranted) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = emeraldText,
                    modifier = Modifier.size(11.dp),
                )
            } else if (isRequired) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                )
            }
            Text(
                text = if (isGranted) grantedLabel else pendingLabel,
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                color =
                    if (isGranted) {
                        emeraldText
                    } else if (isRequired) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

@Composable
internal fun PermissionRow(
    title: String,
    subline: String,
    description: String,
    isGranted: Boolean,
    isRequired: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style =
                        MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subline,
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            NothingStatusPill(
                isGranted = isGranted,
                grantedLabel = "Granted",
                pendingLabel = if (isRequired) "Required" else "Optional",
                isRequired = isRequired,
            )
        }

        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!isGranted) {
            Button(
                onClick = onAction,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                shape = RoundedCornerShape(50),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = if (isRequired) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        contentColor = if (isRequired) Color.White else MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Text(
                    text = actionLabel,
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        ),
                )
            }
        }
    }
}
