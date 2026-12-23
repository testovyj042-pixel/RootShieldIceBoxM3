package com.rootshield.icebox.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rootshield.icebox.RootShieldApp
import com.rootshield.icebox.battery.WakeOffender
import com.rootshield.icebox.data.FirewallRule
import com.rootshield.icebox.data.InstalledApp
import com.rootshield.icebox.freezer.FreezeMode
import com.rootshield.icebox.shell.ShellStatus
import com.rootshield.icebox.sniffer.SnifferRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BatteryUiState(
    val loading: Boolean = false,
    val scanned: Boolean = false,
    val items: List<WakeOffender> = emptyList(),
    val error: String? = null,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val c = (application as RootShieldApp).container

    val shellStatus: StateFlow<ShellStatus> = c.shell.status
    val firewallRules: StateFlow<List<FirewallRule>> =
        c.firewall.rules.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val autoFreeze: StateFlow<Set<String>> =
        c.policy.autoFreezePkgs.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val autoFreezeEnabled: StateFlow<Boolean> =
        c.policy.autoFreezeEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val snifferRows: StateFlow<List<SnifferRow>> = c.sniffer.rows
    val snifferRunning: StateFlow<Boolean> = c.sniffer.running
    val snifferError: StateFlow<String?> = c.sniffer.error

    private val _apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val apps: StateFlow<List<InstalledApp>> = _apps.asStateFlow()

    private val _frozen = MutableStateFlow<Set<String>>(emptySet())
    val frozen: StateFlow<Set<String>> = _frozen.asStateFlow()

    private val _battery = MutableStateFlow(BatteryUiState())
    val battery: StateFlow<BatteryUiState> = _battery.asStateFlow()

    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    init {
        viewModelScope.launch {
            c.shell.refresh()
            reloadApps()
        }
    }

    fun refreshStatus() {
        viewModelScope.launch {
            c.shell.refresh()
            refreshFrozen()
        }
    }

    fun requestShizuku() {
        c.shell.requestShizukuPermission()
    }

    // ---- Файрвол ----

    fun setFirewall(pkg: String, blockWifi: Boolean, blockMobile: Boolean) {
        viewModelScope.launch { messages.emit(c.firewall.setRule(pkg, blockWifi, blockMobile).message) }
    }

    fun resetFirewall() {
        viewModelScope.launch { messages.emit(c.firewall.resetAll().message) }
    }

    // ---- Сниффер ----

    fun toggleSniffer(on: Boolean) {
        if (on) c.sniffer.start() else c.sniffer.stop()
    }

    // ---- IceBox ----

    fun freeze(pkg: String, mode: FreezeMode) {
        viewModelScope.launch {
            messages.emit(c.freezer.freeze(pkg, mode).message)
            refreshFrozen()
        }
    }

    fun unfreezeAndLaunch(pkg: String) {
        viewModelScope.launch {
            messages.emit(c.freezer.unfreezeAndLaunch(pkg).message)
            refreshFrozen()
        }
    }

    fun setAutoFreezeEnabled(enabled: Boolean) {
        viewModelScope.launch { c.policy.setAutoFreezeEnabled(enabled) }
    }

    fun toggleAutoFreezePkg(pkg: String, on: Boolean) {
        viewModelScope.launch { c.policy.setAutoFreezePkg(pkg, on) }
    }

    fun pinShortcut(pkg: String, label: String) {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            val ok = c.freezer.pinShortcut(pkg, label)
            messages.emit(if (ok) "Запрос на ярлык отправлен" else "Launcher не поддерживает ярлыки")
        }
    }

    // ---- Wakelock ----

    fun scanBattery() {
        viewModelScope.launch {
            _battery.value = BatteryUiState(loading = true)
            val result = c.battery.scan(_frozen.value)
            _battery.value = result.fold(
                onSuccess = { BatteryUiState(scanned = true, items = it) },
                onFailure = { BatteryUiState(scanned = true, error = it.message ?: "Ошибка сканирования") },
            )
        }
    }

    fun forceStop(pkg: String) {
        viewModelScope.launch {
            val r = c.shell.exec("am force-stop $pkg", timeoutMs = 8_000)
            messages.emit(if (r.ok) "Остановлено: $pkg" else "Ошибка: ${r.stdout.take(120)}")
        }
    }

    private suspend fun reloadApps() {
        _apps.value = withContext(Dispatchers.IO) { c.catalog.loadAll() }
        refreshFrozen()
    }

    private suspend fun refreshFrozen() {
        _frozen.value = c.freezer.frozenPackages()
    }
}
