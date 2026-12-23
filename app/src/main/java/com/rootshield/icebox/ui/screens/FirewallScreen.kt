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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rootshield.icebox.data.InstalledApp
import com.rootshield.icebox.ui.AppViewModel
import com.rootshield.icebox.ui.components.AppIconFor
import com.rootshield.icebox.ui.components.StatusHeader

@Composable
fun FirewallScreen(vm: AppViewModel) {
    val status by vm.shellStatus.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val rules by vm.firewallRules.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var scopeFilter by rememberSaveable { mutableIntStateOf(0) }  // 0 все, 1 пользовательские, 2 системные
    var stateFilter by rememberSaveable { mutableIntStateOf(0) }  // 0 все, 1 заблокированные, 2 активные

    val byPkg = remember(rules) { rules.associateBy { it.pkg } }
    val visible = remember(apps, rules, query, scopeFilter, stateFilter) {
        apps.filter { app ->
            val matchesQuery = query.isBlank() ||
                app.label.contains(query, ignoreCase = true) ||
                app.pkg.contains(query, ignoreCase = true)
            val matchesScope = when (scopeFilter) {
                1 -> !app.isSystem
                2 -> app.isSystem
                else -> true
            }
            val matchesState = when (stateFilter) {
                1 -> byPkg.containsKey(app.pkg)
                2 -> !byPkg.containsKey(app.pkg)
                else -> true
            }
            matchesQuery && matchesScope && matchesState
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { StatusHeader(status, vm::requestShizuku) }
        item {
            Text(
                "Файрвол работает через iptables по UID, без VPN. Нужен Root (su). Shizuku здесь не даёт прав.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Поиск приложения") },
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Все", "Пользовательские", "Системные").forEachIndexed { i, title ->
                    FilterChip(selected = scopeFilter == i, onClick = { scopeFilter = i }, label = { Text(title) })
                }
            }
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Все", "Заблокированные", "Активные").forEachIndexed { i, title ->
                    FilterChip(selected = stateFilter == i, onClick = { stateFilter = i }, label = { Text(title) })
                }
            }
        }
        item {
            Button(onClick = vm::resetFirewall, modifier = Modifier.fillMaxWidth()) {
                Text("Сбросить все правила файрвола")
            }
        }
        items(visible, key = { it.pkg }) { app ->
            val rule = byPkg[app.pkg]
            FirewallRow(
                app = app,
                blockWifi = rule?.blockWifi == true,
                blockMobile = rule?.blockMobile == true,
                onChange = { wifi, mobile -> vm.setFirewall(app.pkg, wifi, mobile) },
            )
        }
    }
}

@Composable
private fun FirewallRow(
    app: InstalledApp,
    blockWifi: Boolean,
    blockMobile: Boolean,
    onChange: (Boolean, Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconFor(app.pkg, Modifier.size(40.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${app.pkg} · UID ${app.uid}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Блок Wi-Fi", style = MaterialTheme.typography.labelMedium)
                    Switch(checked = blockWifi, onCheckedChange = { onChange(it, blockMobile) })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Блок сети", style = MaterialTheme.typography.labelMedium)
                    Switch(checked = blockMobile, onCheckedChange = { onChange(blockWifi, it) })
                }
            }
        }
    }
}
