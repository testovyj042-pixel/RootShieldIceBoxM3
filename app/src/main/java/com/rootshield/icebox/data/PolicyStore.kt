package com.rootshield.icebox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rootshield_prefs")

/** Правило файрвола: блокировка Wi-Fi и/или мобильного интернета для приложения. */
data class FirewallRule(val pkg: String, val blockWifi: Boolean, val blockMobile: Boolean)

class PolicyStore(private val context: Context) {

    private val kFirewall = stringSetPreferencesKey("firewall_rules")          // "pkg|w|m"
    private val kAutoFreezeOn = booleanPreferencesKey("auto_freeze_on")
    private val kAutoFreezePkgs = stringSetPreferencesKey("auto_freeze_pkgs")
    private val kSuspended = stringSetPreferencesKey("suspended_pkgs")

    val firewallRules: Flow<List<FirewallRule>> = context.dataStore.data.map { p ->
        p[kFirewall].orEmpty().mapNotNull { entry ->
            val parts = entry.split('|')
            if (parts.size != 3) null
            else FirewallRule(parts[0], parts[1] == "1", parts[2] == "1")
        }
    }

    val autoFreezeEnabled: Flow<Boolean> = context.dataStore.data.map { it[kAutoFreezeOn] ?: false }
    val autoFreezePkgs: Flow<Set<String>> = context.dataStore.data.map { it[kAutoFreezePkgs].orEmpty() }
    val suspendedPkgs: Flow<Set<String>> = context.dataStore.data.map { it[kSuspended].orEmpty() }

    suspend fun saveFirewall(rules: List<FirewallRule>) {
        val encoded = rules.map { r ->
            "${r.pkg}|${if (r.blockWifi) 1 else 0}|${if (r.blockMobile) 1 else 0}"
        }.toSet()
        context.dataStore.edit { it[kFirewall] = encoded }
    }

    suspend fun setAutoFreezeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[kAutoFreezeOn] = enabled }
    }

    suspend fun setAutoFreezePkg(pkg: String, on: Boolean) {
        context.dataStore.edit { p ->
            val s = p[kAutoFreezePkgs].orEmpty().toMutableSet()
            if (on) s.add(pkg) else s.remove(pkg)
            p[kAutoFreezePkgs] = s
        }
    }

    suspend fun setSuspended(pkg: String, on: Boolean) {
        context.dataStore.edit { p ->
            val s = p[kSuspended].orEmpty().toMutableSet()
            if (on) s.add(pkg) else s.remove(pkg)
            p[kSuspended] = s
        }
    }
}
