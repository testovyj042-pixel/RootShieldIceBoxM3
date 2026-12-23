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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rootshield.icebox.sniffer.SnifferRow
import com.rootshield.icebox.ui.AppViewModel
import com.rootshield.icebox.ui.components.AppIconFor
import com.rootshield.icebox.ui.components.StatusHeader
import com.rootshield.icebox.ui.components.formatBytes

@Composable
fun SnifferScreen(vm: AppViewModel) {
    val status by vm.shellStatus.collectAsStateWithLifecycle()
    val running by vm.snifferRunning.collectAsStateWithLifecycle()
    val rows by vm.snifferRows.collectAsStateWithLifecycle()
    val error by vm.snifferError.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { StatusHeader(status, vm::requestShizuku) }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Запустить мониторинг соединений", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Опрос /proc/net/tcp, tcp6, udp, udp6 каждые 1,5 с",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(checked = running, onCheckedChange = vm::toggleSniffer)
                }
            }
        }
        error?.let { message ->
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }
        item {
            Text("Соединений: ${rows.size}", style = MaterialTheme.typography.labelLarge)
        }
        items(rows, key = { "${it.pkg}|${it.proto}|${it.localPort}|${it.remoteIp}|${it.remotePort}" }) { row ->
            SnifferRowCard(row) { vm.setFirewall(row.pkg, true, true) }
        }
    }
}

@Composable
private fun SnifferRowCard(row: SnifferRow, onBlock: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconFor(row.pkg, Modifier.size(28.dp))
                Text(
                    row.label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                )
                AssistChip(onClick = onBlock, label = { Text("В файрвол") })
            }
            Text(
                "${row.proto} · ${row.remoteHost}:${row.remotePort}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "IP ${row.remoteIp} · локальный порт ${row.localPort} · ${row.state}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Трафик UID: ↓ ${formatBytes(row.rxBytes)}   ↑ ${formatBytes(row.txBytes)}",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
