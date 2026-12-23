package com.rootshield.icebox.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.rootshield.icebox.shell.ShellStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Шапка экрана: статус Root и Shizuku, кнопка запроса прав Shizuku. */
@Composable
fun StatusHeader(status: ShellStatus, onRequestShizuku: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("RootShield & IceBox M3", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AssistChip(
                onClick = {},
                label = { Text(if (status.root) "Root: активен" else "Root: нет") },
            )
            val shizukuClick: () -> Unit =
                if (status.shizukuBinder && !status.shizukuGranted) onRequestShizuku else ({})
            AssistChip(
                onClick = shizukuClick,
                label = {
                    Text(
                        when {
                            status.shizukuGranted -> "Shizuku: доступ"
                            status.shizukuBinder -> "Shizuku: запросить"
                            else -> "Shizuku: не запущен"
                        }
                    )
                },
            )
        }
    }
}

/** Иконка приложения, которая загружается в фоне и показывает заглушку, пока грузится. */
@Composable
fun AppIconFor(pkg: String, modifier: Modifier = Modifier.size(40.dp)) {
    val pm = LocalContext.current.packageManager
    val bitmap: ImageBitmap? by produceState<ImageBitmap?>(initialValue = null, key1 = pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    val img = bitmap
    if (img != null) {
        Image(bitmap = img, contentDescription = null, modifier = modifier)
    } else {
        Box(modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

fun formatBytes(bytes: Long): String =
    if (bytes < 0) "н/д" else "%.2f МБ".format(bytes / 1_048_576.0)

fun formatDuration(ms: Long): String =
    "${ms / 60_000} мин ${(ms / 1_000) % 60} с"
