package com.couplefit.ui.dashboard.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import com.couplefit.ui.theme.iosGlass
import com.couplefit.ui.theme.iosClickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class SyncBlockerType {
    NONE,
    SDK_UPDATE_REQUIRED,
    PERMISSION_REVOKED,
    SHARING_DISABLED,
    EMPTY_HUB_FEEDER_UNLINKED,
    BATTERY_OPTIMIZED
}

data class SyncDiagnosticUiModel(
    val blockerType: SyncBlockerType = SyncBlockerType.NONE,
    val title: String = "",
    val description: String = "",
    val actionLabel: String = "",
    val usingHardwareSensorFallback: Boolean = false,
    val partnerDiagnosticNote: String? = null
)

@Composable
fun SyncDiagnosticBanner(
    diagnostic: SyncDiagnosticUiModel,
    onPrimaryActionClick: (SyncBlockerType) -> Unit,
    modifier: Modifier = Modifier
) {
    val isVisible = diagnostic.blockerType != SyncBlockerType.NONE ||
        diagnostic.partnerDiagnosticNote != null

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val cardShape = RoundedCornerShape(26.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .iosGlass(shape = cardShape)
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (diagnostic.blockerType != SyncBlockerType.NONE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = diagnostic.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = diagnostic.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (diagnostic.actionLabel.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(com.couplefit.ui.theme.VeriPalette.Paper)
                                    .iosClickable { onPrimaryActionClick(diagnostic.blockerType) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = diagnostic.actionLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = com.couplefit.ui.theme.VeriPalette.Ink
                                )
                            }
                        }
                    }
                }

                diagnostic.partnerDiagnosticNote?.let { note ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier
                                .padding(top = 6.dp, end = 10.dp)
                                .size(7.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(com.couplefit.ui.theme.VeriPalette.Lime)
                        )
                        Text(
                            text = note.removePrefix("●").trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
