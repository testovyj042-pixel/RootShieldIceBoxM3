package com.rootshield.icebox.sniffer

import java.net.InetAddress

data class SocketEntry(
    val proto: String,
    val localIp: String,
    val localPort: Int,
    val remoteIp: String,
    val remotePort: Int,
    val state: String,
    val uid: Int,
)

data class TrafficBytes(val rx: Long, val tx: Long)

/** Разбор /proc/net/tcp, tcp6, udp, udp6 и счётчиков xt_qtaguid. */
object ProcNetParser {

    private val ws = Regex("\\s+")

    private val states = mapOf(
        "01" to "ESTABLISHED", "02" to "SYN_SENT", "03" to "SYN_RECV", "04" to "FIN_WAIT1",
        "05" to "FIN_WAIT2", "06" to "TIME_WAIT", "07" to "CLOSE", "08" to "CLOSE_WAIT",
        "09" to "LAST_ACK", "0A" to "LISTEN", "0B" to "CLOSING",
    )

    fun parse(text: String, proto: String): List<SocketEntry> {
        val out = ArrayList<SocketEntry>()
        for (line in text.lineSequence()) {
            val t = line.trim()
            if (t.isEmpty() || t.startsWith("sl")) continue
            val f = t.split(ws)
            if (f.size < 8) continue
            val (lip, lport) = splitAddr(f[1]) ?: continue
            val (rip, rport) = splitAddr(f[2]) ?: continue
            val uid = f[7].toIntOrNull() ?: continue
            out += SocketEntry(
                proto = proto,
                localIp = lip,
                localPort = lport,
                remoteIp = rip,
                remotePort = rport,
                state = states[f[3].uppercase()] ?: f[3],
                uid = uid,
            )
        }
        return out
    }

    /** Формат xt_qtaguid/stats: idx iface acct_tag_hex uid_tag_int cnt_set rx_bytes rx_packets tx_bytes ... */
    fun parseQtaguid(text: String): Map<Int, TrafficBytes> {
        val acc = HashMap<Int, TrafficBytes>()
        for (line in text.lineSequence()) {
            val f = line.trim().split(ws)
            if (f.size < 8 || f[0] == "idx") continue
            if (f[2] != "0x0" || f[4] != "0") continue
            val uid = f[3].toIntOrNull() ?: continue
            val rx = f[5].toLongOrNull() ?: 0L
            val tx = f[7].toLongOrNull() ?: 0L
            val prev = acc[uid] ?: TrafficBytes(0L, 0L)
            acc[uid] = TrafficBytes(prev.rx + rx, prev.tx + tx)
        }
        return acc
    }

    private fun splitAddr(s: String): Pair<String, Int>? {
        val i = s.indexOf(':')
        if (i < 0) return null
        val ip = hexToIp(s.substring(0, i)) ?: return null
        val port = s.substring(i + 1).toIntOrNull(16) ?: return null
        return ip to port
    }

    /**
     * IPv4 — 8 hex-символов, IPv6 — 32. Ядро хранит каждое 32-битное слово в little-endian,
     * поэтому байты внутри каждого слова переворачиваются.
     */
    private fun hexToIp(hex: String): String? {
        if (hex.length != 8 && hex.length != 32) return null
        val raw = ByteArray(hex.length / 2)
        for (i in raw.indices) {
            raw[i] = (hex.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: return null).toByte()
        }
        val out = ByteArray(raw.size)
        var w = 0
        while (w < raw.size) {
            for (k in 0..3) out[w + k] = raw[w + 3 - k]
            w += 4
        }
        return InetAddress.getByAddress(out).hostAddress
    }
}
