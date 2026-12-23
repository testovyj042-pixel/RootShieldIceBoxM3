package com.rootshield.icebox

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.rootshield.icebox.battery.BatteryScanner
import com.rootshield.icebox.data.AppCatalog
import com.rootshield.icebox.data.PolicyStore
import com.rootshield.icebox.firewall.IptablesFirewallManager
import com.rootshield.icebox.freezer.AppFreezerManager
import com.rootshield.icebox.shell.ShellBridge
import com.rootshield.icebox.sniffer.DnsResolver
import com.rootshield.icebox.sniffer.NetSniffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Ручной DI: все менеджеры живут в одном контейнере на время жизни процесса. */
class AppContainer(context: Context, scope: CoroutineScope) {
    val policy = PolicyStore(context)
    val catalog = AppCatalog(context.packageManager)
    val shell = ShellBridge(scope)
    val firewall = IptablesFirewallManager(shell, policy, catalog)
    val freezer = AppFreezerManager(context, shell, policy, catalog)
    val battery = BatteryScanner(shell, catalog)
    val dns = DnsResolver()
    val sniffer = NetSniffer(shell, catalog, dns, scope)

    init {
        // Root вернулся после потери: переприменяем правила файрвола
        shell.onRootReattached = { firewall.restore() }
    }
}

class RootShieldApp : Application() {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val container: AppContainer by lazy { AppContainer(this, scope) }

    /** Автозаморозка: слушаем выключение экрана, пока процесс жив. */
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                scope.launch { container.freezer.autoFreezeAll() }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            container.shell.refresh()
            container.firewall.restore()
        }
    }
}
