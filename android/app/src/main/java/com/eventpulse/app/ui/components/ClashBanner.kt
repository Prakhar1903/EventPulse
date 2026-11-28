package com.eventpulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.ui.theme.LocalDarkTheme
import com.eventpulse.app.ui.theme.SemanticPillColors

@Composable
fun ClashBanner(
    clashingEvents: List<EventEntity>,
    modifier: Modifier = Modifier
) {
    if (clashingEvents.isEmpty()) return
    val isDark = LocalDarkTheme.current
    val criticalContainer = SemanticPillColors.criticalContainer(isDark)
    val criticalContent = SemanticPillColors.criticalContent(isDark)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = criticalContainer,
        border = BorderStroke(0.8.dp, criticalContent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = "Schedule Conflict",
                    tint = criticalContent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Deadline overlap",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = criticalContent
                )
            }

            Text(
                text = "Within 60 min of: ${clashingEvents.joinToString { it.title }}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 24.dp),
                lineHeight = 16.sp
            )
        }
    }
}
