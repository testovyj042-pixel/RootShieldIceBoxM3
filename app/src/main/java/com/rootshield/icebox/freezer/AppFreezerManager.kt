package com.rootshield.icebox.freezer

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.rootshield.icebox.MainActivity
import com.rootshield.icebox.data.AppCatalog
import com.rootshield.icebox.data.PolicyStore
import com.rootshield.icebox.shell.ActionResult
import com.rootshield.icebox.shell.ShellBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

enum class FreezeMode { DISABLE_USER, SUSPEND }

/**
 * Заморозка через pm: disable-user (работает и с Root, и с Shizuku) или suspend.
 * Разморозка: pm enable + pm unsuspend, затем запуск через launch-intent.
 */
class AppFreezerManager(
    private val context: Context,
    private val shell: ShellBridge,
    private val store: PolicyStore,
    private val catalog: AppCatalog,
) {

    suspend fun frozenPackages(): Set<String> {
        val disabled = shell.exec("pm list packages -d --user 0").stdout.toPackageSet()
        return disabled + store.suspendedPkgs.first()
    }

    suspend fun freeze(pkg: String, mode: FreezeMode): ActionResult {
        val cmd = when (mode) {
            FreezeMode.DISABLE_USER -> "pm disable-user --user 0 $pkg"
            FreezeMode.SUSPEND -> "pm suspend --user 0 $pkg"
        }
        val res = shell.exec(cmd)
        if (!res.ok) return ActionResult(false, "Не удалось заморозить $pkg: ${res.stdout.take(160)}")
        shell.exec("am force-stop $pkg")
        store.setSuspended(pkg, mode == FreezeMode.SUSPEND)
        return ActionResult(true, "Заморожено: $pkg")
    }

    suspend fun unfreeze(pkg: String): ActionResult {
        val enable = shell.exec("pm enable --user 0 $pkg")
        shell.exec("pm unsuspend --user 0 $pkg")
        if (!enable.ok) return ActionResult(false, "Не удалось разморозить $pkg: ${enable.stdout.take(160)}")
        store.setSuspended(pkg, false)
        return ActionResult(true, "Разморожено: $pkg")
    }

    suspend fun unfreezeAndLaunch(pkg: String): ActionResult {
        val u = unfreeze(pkg)
        if (!u.ok) return u
        delay(400) // даём PackageManager обновить состояние
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return ActionResult(false, "У $pkg нет launcher-активности")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return ActionResult(true, "Запущено: $pkg")
    }

    /** Вызывается при выключении экрана. Возвращает число замороженных приложений. */
    suspend fun autoFreezeAll(): Int {
        if (!store.autoFreezeEnabled.first()) return 0
        var frozen = 0
        for (pkg in store.autoFreezePkgs.first()) {
            if (freeze(pkg, FreezeMode.DISABLE_USER).ok) frozen++
        }
        return frozen
    }

    /** Закрепляет на домашнем экране ярлык, который размораживает и открывает приложение. */
    fun pinShortcut(pkg: String, label: String): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(MainActivity.EXTRA_UNFREEZE_LAUNCH, pkg)
        val icon = catalog.iconBitmap(pkg)?.let { IconCompat.createWithBitmap(it) }
            ?: IconCompat.createWithResource(context, android.R.drawable.sym_def_app_icon)
        val info = ShortcutInfoCompat.Builder(context, "icebox_$pkg")
            .setShortLabel(label)
            .setLongLabel("Разморозить и открыть: $label")
            .setIcon(icon)
            .setIntent(intent)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }

    private fun String.toPackageSet(): Set<String> = lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("package:") }
        .map { it.removePrefix("package:") }
        .toSet()
}
