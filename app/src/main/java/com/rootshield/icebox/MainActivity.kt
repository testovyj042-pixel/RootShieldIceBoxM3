package com.rootshield.icebox

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rootshield.icebox.ui.AppViewModel
import com.rootshield.icebox.ui.components.FloatingNavBar
import com.rootshield.icebox.ui.screens.FirewallScreen
import com.rootshield.icebox.ui.screens.FreezerScreen
import com.rootshield.icebox.ui.screens.SnifferScreen
import com.rootshield.icebox.ui.screens.WakelockScreen
import com.rootshield.icebox.ui.theme.RootShieldTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_UNFREEZE_LAUNCH = "rootshield.unfreeze_launch"
    }

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            RootShieldTheme { AppRoot(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshStatus()
    }

    private fun handleIntent(intent: Intent?) {
        val i = intent ?: return
        val pkg = i.getStringExtra(EXTRA_UNFREEZE_LAUNCH) ?: return
        // Снимаем extra, чтобы при пересоздании Activity действие не повторилось
        i.removeExtra(EXTRA_UNFREEZE_LAUNCH)
        vm.unfreezeAndLaunch(pkg)
    }
}

@Composable
fun AppRoot(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(snackbar, modifier = Modifier.padding(bottom = 96.dp))
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (tab) {
                0 -> FirewallScreen(vm)
                1 -> SnifferScreen(vm)
                2 -> FreezerScreen(vm)
                else -> WakelockScreen(vm)
            }
            FloatingNavBar(
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}
