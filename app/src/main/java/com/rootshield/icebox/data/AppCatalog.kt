package com.rootshield.icebox.data

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap

data class InstalledApp(val pkg: String, val label: String, val uid: Int, val isSystem: Boolean)

class AppCatalog(private val pm: PackageManager) {

    fun loadAll(): List<InstalledApp> = pm.getInstalledApplications(0)
        .map { ai ->
            InstalledApp(
                pkg = ai.packageName,
                label = pm.getApplicationLabel(ai).toString(),
                uid = ai.uid,
                isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            )
        }
        .sortedBy { it.label.lowercase() }

    fun uidOf(pkg: String): Int? = runCatching { pm.getApplicationInfo(pkg, 0).uid }.getOrNull()

    fun labelOf(pkg: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    fun appForUid(uid: Int): InstalledApp? {
        val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: return null
        return runCatching {
            val ai = pm.getApplicationInfo(pkg, 0)
            InstalledApp(
                pkg = pkg,
                label = pm.getApplicationLabel(ai).toString(),
                uid = uid,
                isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            )
        }.getOrNull()
    }

    fun iconBitmap(pkg: String, size: Int = 192): Bitmap? =
        runCatching { pm.getApplicationIcon(pkg).toBitmap(size, size) }.getOrNull()
}
