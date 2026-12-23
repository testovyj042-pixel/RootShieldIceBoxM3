package com.rootshield.icebox.firewall

import com.rootshield.icebox.data.AppCatalog
import com.rootshield.icebox.data.FirewallRule
import com.rootshield.icebox.data.PolicyStore
import com.rootshield.icebox.shell.ActionResult
import com.rootshield.icebox.shell.ShellBridge
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Файрвол без VPN: цепочка ROOTSHIELD_OUTPUT в iptables и ip6tables,
 * правила привязаны к UID через `-m owner --uid-owner`.
 * Правила хранятся в DataStore и переприменяются при восстановлении root-сессии.
 */
class IptablesFirewallManager(
    private val shell: ShellBridge,
    private val store: PolicyStore,
    private val catalog: AppCatalog,
) {
    companion object {
        const val CHAIN = "ROOTSHIELD_OUTPUT"
        val WIFI_IFACES = listOf("wlan+")
        // Названия мобильного интерфейса зависят от ядра/вендора, поэтому перебираем варианты.
        // У iptables на одно правило один -o, поэтому каждый интерфейс получает своё правило.
        val MOBILE_IFACES = listOf("rmnet+", "rmnet_data+", "ccmni+")
    }

    val rules: Flow<List<FirewallRule>> = store.firewallRules

    suspend fun setRule(pkg: String, blockWifi: Boolean, blockMobile: Boolean): ActionResult {
        val next = store.firewallRules.first().filter { it.pkg != pkg }.toMutableList()
        if (blockWifi || blockMobile) next += FirewallRule(pkg, blockWifi, blockMobile)
        store.saveFirewall(next)
        return apply(next)
    }

    suspend fun resetAll(): ActionResult {
        store.saveFirewall(emptyList())
        return apply(emptyList(), teardown = true)
    }

    /** Переприменяет сохранённые правила. Возвращает null, если правил нет. */
    suspend fun restore(): ActionResult? {
        val rules = store.firewallRules.first()
        if (rules.isEmpty()) return null
        return apply(rules)
    }

    suspend fun apply(rules: List<FirewallRule>, teardown: Boolean = false): ActionResult {
        if (!shell.status.value.root) return ActionResult(false, "Файрвол работает только с Root")
        val res = shell.execRoot(buildScript(rules, teardown), timeoutMs = 30_000)
        return when {
            res.stdout.contains("RS_NO_IPTABLES") -> ActionResult(false, "iptables не найден в системе")
            res.stdout.contains("RS_DONE") && teardown -> ActionResult(true, "Правила файрвола сброшены")
            res.stdout.contains("RS_DONE") -> ActionResult(true, "Правила применены: ${rules.size} приложений")
            else -> ActionResult(false, "Ошибка iptables: ${res.stdout.take(200)}")
        }
    }

    /**
     * Скрипт не использует `exit`: он выполняется в живой su-сессии, и `exit` её бы убил.
     * Цепочка пересоздаётся целиком, поэтому повторное применение идемпотентно.
     */
    fun buildScript(rules: List<FirewallRule>, teardown: Boolean): String {
        val resolved = rules.mapNotNull { r ->
            catalog.uidOf(r.pkg)?.let { uid -> Triple(uid, r.blockWifi, r.blockMobile) }
        }
        val sb = StringBuilder()
        sb.append("command -v iptables >/dev/null 2>&1 || echo RS_NO_IPTABLES\n")
        for (bin in listOf("iptables", "ip6tables")) {
            sb.append("if command -v $bin >/dev/null 2>&1; then\n")
            sb.append("  $bin -N $CHAIN 2>/dev/null\n")
            sb.append("  while $bin -D OUTPUT -j $CHAIN 2>/dev/null; do :; done\n")
            sb.append("  $bin -F $CHAIN\n")
            if (!teardown) {
                sb.append("  $bin -I OUTPUT 1 -j $CHAIN\n")
                for ((uid, wifi, mobile) in resolved) {
                    if (wifi) WIFI_IFACES.forEach { iface ->
                        sb.append("  $bin -A $CHAIN -m owner --uid-owner $uid -o $iface -j REJECT\n")
                    }
                    if (mobile) MOBILE_IFACES.forEach { iface ->
                        sb.append("  $bin -A $CHAIN -m owner --uid-owner $uid -o $iface -j REJECT\n")
                    }
                }
            } else {
                sb.append("  $bin -X $CHAIN 2>/dev/null\n")
            }
            sb.append("fi\n")
        }
        sb.append("echo RS_DONE\n")
        return sb.toString()
    }
}
