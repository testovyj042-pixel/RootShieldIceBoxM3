package com.rootshield.icebox.battery

import com.rootshield.icebox.data.AppCatalog
import com.rootshield.icebox.shell.ShellBridge

data class WakeOffender(
    val pkg: String,
    val label: String,
    val wakeups: Int,
    val wakelockMs: Long,
    val wakelockNames: List<String>,
    val running: Boolean,
    val frozen: Boolean,
)

class BatteryScanner(
    private val shell: ShellBridge,
    private val catalog: AppCatalog,
) {
    suspend fun scan(frozen: Set<String>): Result<List<WakeOffender>> {
        val batt = shell.exec("dumpsys batterystats", timeoutMs = 60_000)
        val alarm = shell.exec("dumpsys alarm", timeoutMs = 30_000)
        if (!batt.ok && !alarm.ok) {
            return Result.failure(IllegalStateException(batt.stdout.ifBlank { "dumpsys недоступен" }.take(200)))
        }
        val ps = shell.exec("ps -A -o NAME 2>/dev/null || ps -A", timeoutMs = 8_000).stdout
        // Имена процессов вида pkg:remote сводим к пакету
        val runningPkgs = ps.lineSequence().map { it.trim().substringBefore(':') }.toSet()

        val alarms = DumpsysParser.parseAlarmWakeups(alarm.stdout)
        val wakes = DumpsysParser.parseWakelocks(batt.stdout) { uid -> catalog.appForUid(uid)?.pkg }

        val items = (alarms.keys + wakes.keys).map { pkg ->
            val wt = wakes[pkg]
            WakeOffender(
                pkg = pkg,
                label = catalog.labelOf(pkg),
                wakeups = alarms[pkg] ?: 0,
                wakelockMs = wt?.ms ?: 0L,
                wakelockNames = wt?.names?.take(3).orEmpty(),
                running = pkg in runningPkgs,
                frozen = pkg in frozen,
            )
        }
            .sortedWith(compareByDescending<WakeOffender> { it.wakeups }.thenByDescending { it.wakelockMs })
            .take(40)

        return Result.success(items)
    }
}
