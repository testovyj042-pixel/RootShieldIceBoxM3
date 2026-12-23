package com.rootshield.icebox.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.rootshield.icebox.freezer.FreezeMode
import com.rootshield.icebox.ui.AppViewModel
import com.rootshield.icebox.ui.components.AppIconFor
import com.rootshield.icebox.ui.components.StatusHeader

/** Быстрые фильтры по ключевым словам в имени пакета. */
private enum class QuickFilter(val title: String, val keys: List<String>) {
    ALL("Все", emptyList()),
    MARKET("Маркетплейсы", listOf("ozon", "wildberries", "aliexpress", "vending", "amazon", "market")),
    SOCIAL("Соцсети", listOf("instagram", "facebook", "telegram", "whatsapp", "tiktok", "vkontakte", "twitter", "snapchat")),
    BANK("Банки", listOf("sber", "tinkoff", "alfa", "vtb", "raiffeisen", "bank", "gazprom")),
    ;

    fun matches(pkg: String): Boolean = keys.isEmpty() || keys.any { pkg.contains(it, ignoreCase = true) }
}

@Composable
fun FreezerScreen(vm: AppViewModel) {
    val status by vm.shellStatus.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val frozen by vm.frozen.collectAsStateWithLifecycle()
    val autoPkgs by vm.autoFreeze.collectAsStateWithLifecycle()
    val autoOn by vm.autoFreezeEnabled.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }       // 0 активные, 1 замороженные, 2 системные
    var quick by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableIntStateOf(0) }      // 0 disable-user, 1 suspend
    var query by rememberSaveable { mutableStateOf("") }

    val visible = remember(apps, frozen, tab, quick, query) {
        apps.filter { app ->
            val isFrozen = app.pkg in frozen
            val inTab = when (tab) {
                0 -> !app.isSystem && !isFrozen
                1 -> isFrozen
                else -> app.isSystem
            }
            val matchesQuery = query.isBlank() ||
                app.label.contains(query, ignoreCase = true) ||
                app.pkg.contains(query, ignoreCase = true)
            inTab && matchesQuery && QuickFilter.entries[quick].matches(app.pkg)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { StatusHeader(status, vm::requestShizuku) }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Автозаморозка после выключения экрана",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(checked = autoOn, onCheckedChange = vm::setAutoFreezeEnabled)
                    }
                    Text(
                        "Приложения с переключателем «Авто» ниже замораживаются при гашении экрана (${autoPkgs.size}).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        item {
            TabRow(selectedTabIndex = tab) {
                listOf("Активные", "Замороженные ❄️", "Системные").forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                }
            }
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickFilter.entries.forEachIndexed { i, f ->
                    FilterChip(selected = quick == i, onClick = { quick = i }, label = { Text(f.title) })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("disable-user") })
                FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("suspend") })
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Поиск") },
            )
        }
        items(visible, key = { it.pkg }) { app ->
            FreezerRow(
                app = app,
                isFrozen = app.pkg in frozen,
                isAuto = app.pkg in autoPkgs,
                onFreeze = {
                    vm.freeze(app.pkg, if (mode == 0) FreezeMode.DISABLE_USER else FreezeMode.SUSPEND)
                },
                onUnfreeze = { vm.unfreezeAndLaunch(app.pkg) },
                onAuto = { vm.toggleAutoFreezePkg(app.pkg, it) },
                onShortcut = { vm.pinShortcut(app.pkg, app.label) },
            )
        }
    }
}

@Composable
private fun FreezerRow(
    app: InstalledApp,
    isFrozen: Boolean,
    isAuto: Boolean,
    onFreeze: () -> Unit,
    onUnfreeze: () -> Unit,
    onAuto: (Boolean) -> Unit,
    onShortcut: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconFor(app.pkg, Modifier.size(40.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        app.label + if (isFrozen) " ❄️" else "",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        app.pkg,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Авто", style = MaterialTheme.typography.labelSmall)
                    Switch(checked = isAuto, onCheckedChange = onAuto)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isFrozen) {
                    OutlinedButton(onClick = onUnfreeze) { Text("Разморозить и открыть") }
                } else {
                    OutlinedButton(onClick = onFreeze) { Text("Заморозить") }
                }
                OutlinedButton(onClick = onShortcut) { Text("Ярлык") }
            }
        }
    }
}
