package com.rootshield.icebox.shell

import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

data class ShellResult(val code: Int, val stdout: String) {
    val ok: Boolean get() = code == 0
}

data class ActionResult(val ok: Boolean, val message: String)

enum class PrivilegeMode { NONE, ROOT, SHIZUKU }

data class ShellStatus(
    val root: Boolean = false,
    val shizukuBinder: Boolean = false,
    val shizukuGranted: Boolean = false,
) {
    val mode: PrivilegeMode
        get() = when {
            root -> PrivilegeMode.ROOT
            shizukuGranted -> PrivilegeMode.SHIZUKU
            else -> PrivilegeMode.NONE
        }
}

/**
 * Единый движок команд.
 *  - ROOT: одна интерактивная сессия `su`, команды разделяются маркером с кодом возврата.
 *    Если сессия умерла (например, Temp Root слетел после перезагрузки), она пересоздаётся,
 *    а потом вызывается [onRootReattached], чтобы восстановить правила файрвола.
 *  - SHIZUKU: отдельный процесс `sh -c` через Shizuku (без root). Только для pm/am/dumpsys.
 */
class ShellBridge(private val scope: CoroutineScope) {

    companion object {
        const val SHIZUKU_REQUEST_CODE = 4217
    }

    private val lock = Mutex()
    private val markerSeq = AtomicLong(0)
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null
    private var lostSession = false

    private val _status = MutableStateFlow(ShellStatus())
    val status: StateFlow<ShellStatus> = _status.asStateFlow()

    /** Вызывается, когда root-сессия была потеряна и снова поднята. */
    @Volatile
    var onRootReattached: (suspend () -> Unit)? = null

    init {
        Shizuku.addBinderReceivedListenerSticky { scope.launch { refresh() } }
        Shizuku.addBinderDeadListener { scope.launch { refresh() } }
        Shizuku.addRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == SHIZUKU_REQUEST_CODE) scope.launch { refresh() }
        }
    }

    suspend fun refresh(): ShellStatus {
        val root = execRoot("id -u", 8_000).let { it.ok && it.stdout.trim() == "0" }
        val binder = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = binder && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return ShellStatus(root, binder, granted).also { _status.value = it }
    }

    fun requestShizukuPermission() {
        runCatching { Shizuku.requestPermission(SHIZUKU_REQUEST_CODE) }
    }

    suspend fun exec(command: String, rootOnly: Boolean = false, timeoutMs: Long = 20_000): ShellResult {
        val s = _status.value
        return when {
            s.root -> execRoot(command, timeoutMs)
            !rootOnly && s.shizukuGranted -> execShizuku(command, timeoutMs)
            else -> ShellResult(-2, "Нет привилегий: нужен Root или Shizuku")
        }
    }

    suspend fun execRoot(command: String, timeoutMs: Long = 20_000): ShellResult = lock.withLock {
        for (attempt in 1..2) {
            val result = runOnRootSession(command, timeoutMs)
            if (result != null) return@withLock result
            // Сессия умерла: сбрасываем и пробуем поднять заново (второй круг)
            lostSession = true
            resetRoot()
        }
        _status.update { it.copy(root = false) }
        ShellResult(-5, "Root-сессия недоступна: su слетел или доступ не выдан")
    }

    /** null означает, что сессия умерла и команду нужно повторить. */
    private suspend fun runOnRootSession(command: String, timeoutMs: Long): ShellResult? {
        if (process?.isAlive != true && !openRoot()) return null
        val w = writer ?: return null
        val r = reader ?: return null
        val marker = "__RS_${markerSeq.incrementAndGet()}__"
        val job = scope.async(Dispatchers.IO) { readUntil(w, r, command, marker) }
        return try {
            withTimeoutOrNull(timeoutMs) { job.await() } ?: run {
                job.cancel()
                resetRoot()
                ShellResult(-124, "Таймаут команды")
            }
        } catch (e: IOException) {
            null
        }
    }

    private fun openRoot(): Boolean = try {
        val p = ProcessBuilder("su").redirectErrorStream(true).start()
        process = p
        writer = p.outputStream.bufferedWriter()
        reader = p.inputStream.bufferedReader()
        if (lostSession) {
            lostSession = false
            scope.launch { onRootReattached?.invoke() }
        }
        true
    } catch (e: IOException) {
        false
    }

    private fun readUntil(w: BufferedWriter, r: BufferedReader, command: String, marker: String): ShellResult {
        w.write(command)
        w.write("\necho $marker \$?\n")
        w.flush()
        val sb = StringBuilder()
        while (true) {
            val line = r.readLine() ?: throw IOException("su закрыт")
            if (line.startsWith(marker)) {
                val code = line.removePrefix(marker).trim().toIntOrNull() ?: -1
                return ShellResult(code, sb.toString())
            }
            sb.append(line).append('\n')
        }
    }

    private fun resetRoot() {
        runCatching { writer?.close() }
        runCatching { reader?.close() }
        process?.destroy()
        process = null
        writer = null
        reader = null
    }

    private suspend fun execShizuku(command: String, timeoutMs: Long): ShellResult {
        val proc = try {
            newShizukuProcess(arrayOf("sh", "-c", "( $command ) 2>&1"))
        } catch (e: Exception) {
            return ShellResult(-3, "Shizuku: ${e.message}")
        }
        val job = scope.async(Dispatchers.IO) { proc.inputStream.bufferedReader().use { it.readText() } }
        val out = withTimeoutOrNull(timeoutMs) { job.await() }
        if (out == null) {
            job.cancel()
            proc.destroy()
            return ShellResult(-124, "Таймаут команды (Shizuku)")
        }
        return ShellResult(proc.waitFor(), out)
    }

    /** Shizuku.newProcess не входит в публичный API стабильно, поэтому вызываем через reflection. */
    private fun newShizukuProcess(cmd: Array<String>): Process {
        val m = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        m.isAccessible = true
        return m.invoke(null, cmd, null, null) as Process
    }
}
