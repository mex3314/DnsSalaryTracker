package com.dns.salarytracker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dns.salarytracker.data.local.AppDatabase
import com.dns.salarytracker.ui.components.formatMoney
import com.dns.salarytracker.ui.components.softShadow
import com.dns.salarytracker.ui.components.formatSignedMoney
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun PayoutsScreen(selectedEmployeeId: Long?) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val snapshots by remember(selectedEmployeeId) {
        if (selectedEmployeeId != null) db.snapshotDao().observeSnapshots(selectedEmployeeId) else emptyFlow()
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            selectedEmployeeId == null -> Card(
                modifier = Modifier.softShadow(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Text(
                    "Сначала выберите сотрудника на главном экране.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            snapshots.isEmpty() -> Card(
                modifier = Modifier.softShadow(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Text(
                    "Пока нет ежедневных снимков. Синхронизация создаст первый снимок.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            else -> {
                Text("Снимков: ${snapshots.size}", style = MaterialTheme.typography.titleMedium)
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 112.dp),
                ) {
                    // Показываем от последнего снимка к первому.
                    itemsIndexed(snapshots.reversed()) { index, snapshot ->
                        val previous = snapshots.getOrNull(snapshots.size - 2 - index)
                        val delta = if (previous != null) snapshot.currentSalary - previous.currentSalary else 0L
                        Card(modifier = Modifier.softShadow(radius = 20.dp, elevation = 4.dp), shape = RoundedCornerShape(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(snapshot.date, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Прогноз: ${formatMoney(snapshot.forecastSalary)} · Бонусы: ${formatMoney(snapshot.totalBonus)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column {
                                    Text(formatMoney(snapshot.currentSalary), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    if (previous != null) {
                                        Text(formatSignedMoney(delta), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
