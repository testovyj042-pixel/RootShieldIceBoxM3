package com.rootshield.icebox.sniffer

import com.rootshield.icebox.data.AppCatalog
import com.rootshield.icebox.data.InstalledApp
import com.rootshield.icebox.shell.ShellBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class SnifferRow(
    val pkg: String,
    val label: String,
    val proto: String,
    val localPort: Int,
    val remoteHost: String,
    val remoteIp: String,
    val remotePort: Int,
    val state: String,
    /** Трафик считается по UID приложения, а не по отдельному сокету. -1 значит нет данных. */
    val rxBytes: Long,
    val txBytes: Long,
)

/** Опрашивает ядро раз в 1.5 с, сопоставляет сокеты с UID и резолвит домены. */
class NetSniffer(
    private val shell: ShellBridge,
    private val catalog: AppCatalog,
    private val dns: DnsResolver,
    private val scope: CoroutineScope,
) {
    private val files = listOf("tcp", "tcp6", "udp", "udp6")

    private val _rows = MutableStateFlow<List<SnifferRow>>(emptyList())
    val rows: StateFlow<List<SnifferRow>> = _rows.asStateFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val hosts = ConcurrentHashMap<String, String>()
    private val pending: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val uidCache = HashMap<Int, InstalledApp?>()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        _running.value = true
        job = scope.launch {
            while (true) {
                poll()
                delay(1_500)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _running.value = false
    }

    private suspend fun poll() {
        val cmd = buildString {
            for (f in files) append("echo '#$f'; cat /proc/net/$f 2>/dev/null; ")
            append("echo '#qt'; cat /proc/net/xt_qtaguid/stats 2>/dev/null")
        }
        val res = shell.exec(cmd, rootOnly = true, timeoutMs = 5_000)
        if (!res.ok) {
            _error.value = res.stdout.ifBlank { "Сниффер требует Root (su)" }
            _rows.value = emptyList()
            return
        }
        _error.value = null

        val sections = splitSections(res.stdout)
        val traffic = ProcNetParser.parseQtaguid(sections["qt"].orEmpty())
        val sockets = files
            .flatMap { f -> ProcNetParser.parse(sections[f].orEmpty(), f.uppercase()) }
            .filter { it.state != "LISTEN" && it.remotePort != 0 }

        for (ip in sockets.map { it.remoteIp }.distinct()) {
            if (!hosts.containsKey(ip) && pending.add(ip)) {
                scope.launch {
                    hosts[ip] = dns.reverse(ip)
                    pending.remove(ip)
                }
            }
        }

        _rows.value = sockets.mapNotNull { s ->
            val app = appFor(s.uid) ?: return@mapNotNull null
            val t = traffic[s.uid]
            SnifferRow(
                pkg = app.pkg,
                label = app.label,
                proto = s.proto,
                localPort = s.localPort,
                remoteHost = hosts[s.remoteIp] ?: s.remoteIp,
                remoteIp = s.remoteIp,
                remotePort = s.remotePort,
                state = s.state,
                rxBytes = t?.rx ?: -1L,
                txBytes = t?.tx ?: -1L,
            )
        }.sortedWith(compareBy<SnifferRow>({ it.label }, { it.remotePort }))
    }

    private fun appFor(uid: Int): InstalledApp? = uidCache.getOrPut(uid) { catalog.appForUid(uid) }

    private fun splitSections(out: String): Map<String, String> {
        val map = LinkedHashMap<String, StringBuilder>()
        var current: StringBuilder? = null
        for (line in out.lineSequence()) {
            if (line.startsWith("#") && !line.contains(' ')) {
                current = map.getOrPut(line.substring(1)) { StringBuilder() }
                continue
            }
            current?.append(line)?.append('\n')
        }
        return map.mapValues { it.value.toString() }
    }
}
