package com.rootshield.icebox.sniffer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap

/** Обратный DNS (PTR) с кэшем. Если PTR-записи нет, возвращается сам IP. */
class DnsResolver {

    private val cache = ConcurrentHashMap<String, String>()

    suspend fun reverse(ip: String): String = withContext(Dispatchers.IO) {
        cache[ip] ?: runCatching { InetAddress.getByName(ip).canonicalHostName }
            .getOrDefault(ip)
            .also { cache[ip] = it }
    }
}
