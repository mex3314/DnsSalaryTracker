package com.dns.salarytracker.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val NO_SELECTION = -1L
private const val ALL_STORES = -2L

/** Двухшаговый диалог: «Выбор магазина» → «Выбор сотрудника». */
@Composable
fun SelectionDialog(
    stores: List<com.dns.salarytracker.data.local.entity.StoreEntity>,
    employees: List<com.dns.salarytracker.data.local.entity.EmployeeEntity>,
    initialStoreId: Long?,
    initialEmployeeId: Long?,
    onConfirm: (storeId: Long?, employeeId: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var selectedStoreId by remember {
        mutableLongStateOf(initialStoreId ?: ALL_STORES)
    }
    var selectedEmployeeId by remember {
        mutableLongStateOf(initialEmployeeId ?: NO_SELECTION)
    }
    val visibleStores = stores.filter { it.name.trim().toIntOrNull() == null }
    val storeEmployees = employees.filter {
        selectedStoreId == ALL_STORES || it.storeId == selectedStoreId
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (step == 0) "Выбор магазина" else "Выбор сотрудника") },
        text = {
            val data = if (step == 0) {
                listOf(ALL_STORES to "Все сотрудники") + visibleStores.map { it.id to it.name }
            } else {
                storeEmployees.map { it.id to it.name }
            }
            PickList(
                items = data,
                selectedId = if (step == 0) selectedStoreId else selectedEmployeeId,
                onSelect = { id ->
                    if (step == 0) {
                        selectedStoreId = id
                        selectedEmployeeId = NO_SELECTION
                    } else {
                        selectedEmployeeId = id
                    }
                },
            )
        },
        confirmButton = {
            TextButton(
                enabled = if (step == 0) {
                    selectedStoreId != NO_SELECTION
                } else {
                    selectedEmployeeId != NO_SELECTION
                },
                onClick = {
                    if (step == 0) {
                        step = 1
                    } else {
                        onConfirm(
                            selectedStoreId.takeIf { it != ALL_STORES && it != NO_SELECTION },
                            selectedEmployeeId.takeIf { it != NO_SELECTION },
                        )
                    }
                },
            ) { Text(if (step == 0) "Далее" else "Готово") }
        },
        dismissButton = {
            TextButton(
                onClick = { if (step == 1) step = 0 else onDismiss() },
            ) {
                Text(if (step == 1) "Назад" else "Отмена")
            }
        },
    )
}

@Composable
private fun PickList(
    items: List<Pair<Long, String>>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
) {
    if (items.isEmpty()) {
        Text("Пока пусто — синхронизируйте таблицу в «Настройках».")
        return
    }
    LazyColumn(
        modifier = Modifier.heightIn(max = 300.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(items) { (id, name) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(id) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selectedId == id, onClick = { onSelect(id) })
                Text(name, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}
