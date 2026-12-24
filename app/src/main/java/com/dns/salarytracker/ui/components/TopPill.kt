package com.dns.salarytracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun TopPill(
    hasNewChanges: Boolean,
    onNotificationsClick: () -> Unit,
    onSelectEmployeeClick: () -> Unit,
    updateAvailable: Boolean = false,
    onUpdateClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .softShadow(radius = 28.dp, elevation = 8.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "DNS | Зарплата",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        WhiteRoundButton(
            icon = Icons.Outlined.SystemUpdate,
            contentDescription = "Обновить приложение",
            hasDot = updateAvailable,
            onClick = onUpdateClick,
        )
        WhiteRoundButton(
            icon = Icons.Outlined.Notifications,
            contentDescription = "Уведомления",
            hasDot = hasNewChanges,
            onClick = onNotificationsClick,
        )
        WhiteRoundButton(
            icon = Icons.Outlined.PersonSearch,
            contentDescription = "Выбрать сотрудника",
            hasDot = false,
            onClick = onSelectEmployeeClick,
        )
    }
}
