package com.rootshield.icebox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rootshield.icebox.battery.WakeOffender
import com.rootshield.icebox.freezer.FreezeMode
import com.rootshield.icebox.ui.AppViewModel
import com.rootshield.icebox.ui.components.AppIconFor
import com.rootshield.icebox.ui.components.StatusHeader
import com.rootshield.icebox.ui.components.formatDuration

@Composable
fun WakelockScreen(vm: AppViewModel) {
    val status by vm.shellStatus.collectAsStateWithLifecycle()
    val state by vm.battery.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { StatusHeader(status, vm::requestShizuku) }
        item {
            Button(
                onClick = vm::scanBattery,
                enabled = !state.loading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.loading) "Сканирую…" else "Сканировать активность в фоне")
            }
        }
        state.error?.let { message ->
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }
        if (state.scanned && state.error == null && state.items.isEmpty()) {
            item { Text("Пожирателей батареи не найдено") }
        }
        items(state.items, key = { it.pkg }) { offender ->
            WakeOffenderCard(
                offender = offender,
                onStop = { vm.forceStop(offender.pkg) },
                onFreeze = { vm.freeze(offender.pkg, FreezeMode.DISABLE_USER) },
            )
        }
    }
}

@Composable
private fun WakeOffenderCard(
    offender: WakeOffender,
    onStop: () -> Unit,
    onFreeze: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconFor(offender.pkg, Modifier.size(36.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        offender.label,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        offender.pkg,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                "Пробуждений (alarms): ${offender.wakeups} · Partial wakelock: ${formatDuration(offender.wakelockMs)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            val status = when {
                offender.frozen -> "❄️ заморожено"
                offender.running -> "работает в фоне сейчас"
                else -> "не запущено"
            }
            Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            if (offender.wakelockNames.isNotEmpty()) {
                Text(
                    "Вейклоки: ${offender.wakelockNames.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onStop) { Text("Остановить") }
                OutlinedButton(onClick = onFreeze, enabled = !offender.frozen) { Text("Заморозить") }
            }
        }
    }
}
