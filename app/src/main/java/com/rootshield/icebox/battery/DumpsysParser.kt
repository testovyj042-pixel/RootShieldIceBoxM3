package com.rootshield.icebox.battery

/** Разбор вывода `dumpsys alarm` и `dumpsys batterystats`. Формат зависит от версии Android, поэтому разбор эвристический. */
object DumpsysParser {

    class WakeTotals {
        var ms: Long = 0L
        val names = linkedSetOf<String>()
    }

    private val alarmPkg = Regex("""(?:\*walarm\*:|\s)([a-z][a-z0-9_]*(?:\.[A-Za-z0-9_]+)+)""")
    private val uidHeader = Regex("""^Uid\s+([^:\s]+):""")
    private val wakeLine = Regex("""^Wake lock\s+(\S+?):\s*(.*)$""")
    private val duration = Regex("""(\d+)(ms|h|m|s)""")
    private val appUid = Regex("""^u(\d+)a(\d+)$""")

    /** Считает срабатывания будильников (wakeups) по пакетам. */
    fun parseAlarmWakeups(text: String): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (line in text.lineSequence()) {
            if (!line.contains("*walarm*") && !line.contains("Alarm{")) continue
            val pkg = alarmPkg.find(line)?.groupValues?.get(1) ?: continue
            counts[pkg] = (counts[pkg] ?: 0) + 1
        }
        return counts
    }

    /** Суммирует время удержания wakelock по пакетам. uidToPkg переводит UID в имя пакета. */
    fun parseWakelocks(text: String, uidToPkg: (Int) -> String?): Map<String, WakeTotals> {
        val out = HashMap<String, WakeTotals>()
        var current: String? = null
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            val header = uidHeader.find(line)
            if (header != null) {
                current = parseUid(header.groupValues[1])?.let(uidToPkg)
                continue
            }
            val wake = wakeLine.find(line) ?: continue
            val pkg = current ?: continue
            val totals = out.getOrPut(pkg) { WakeTotals() }
            totals.ms += durationMs(wake.groupValues[2])
            totals.names += wake.groupValues[1]
        }
        return out
    }

    /** `u0a123` означает userId 0 и appId 10123, то есть uid = user*100000 + 10000 + app. */
    fun parseUid(token: String): Int? {
        appUid.find(token)?.let { m ->
            return m.groupValues[1].toInt() * 100_000 + 10_000 + m.groupValues[2].toInt()
        }
        return token.toIntOrNull()
    }

    private fun durationMs(text: String): Long = duration.findAll(text).sumOf { m ->
        val v = m.groupValues[1].toLong()
        when (m.groupValues[2]) {
            "h" -> v * 3_600_000L
            "m" -> v * 60_000L
            "s" -> v * 1_000L
            else -> v
        }
    }
}
