package id.thekebabfactory.kasir.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.thekebabfactory.kasir.BuildConfig
import id.thekebabfactory.kasir.update.UpdateInfo
import id.thekebabfactory.kasir.update.UpdateManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 jam

/**
 * Pengecek update yang dipasang di root aplikasi: cek saat dibuka, lalu
 * berkala tiap 6 jam selama aplikasi hidup. Gagal cek = diam, kasir jalan
 * terus. Update wajib tidak bisa ditunda.
 */
@Composable
fun UpdateChecker() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf<UpdateInfo?>(null) }
    var dismissedCode by remember { mutableStateOf(0) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(-1) }
    var error by remember { mutableStateOf<String?>(null) }
    var needPermission by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            val latest = UpdateManager.checkLatest()
            if (latest != null && UpdateManager.isNewer(latest, BuildConfig.VERSION_CODE)) {
                available = latest
            }
            delay(CHECK_INTERVAL_MS)
        }
    }

    val info = available ?: return
    if (!info.mandatory && info.versionCode == dismissedCode && !downloading) return

    AlertDialog(
        onDismissRequest = {
            if (!info.mandatory && !downloading) dismissedCode = info.versionCode
        },
        title = { Text("Update KF Kasir ${info.versionName}") },
        text = {
            Column {
                Text(
                    if (info.mandatory) {
                        "Versi baru wajib dipasang agar kasir tetap bisa dipakai."
                    } else {
                        "Versi baru tersedia. Pasang sekarang?"
                    }
                )
                if (info.notes.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(info.notes)
                }
                if (needPermission) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Izinkan KF Kasir memasang aplikasi dari sumber ini di " +
                            "pengaturan yang baru dibuka, lalu kembali dan tekan Update Sekarang lagi."
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(12.dp))
                    if (progress in 0..100) {
                        LinearProgressIndicator(progress = progress / 100f)
                        Spacer(Modifier.height(4.dp))
                        Text("Mengunduh... $progress%")
                    } else {
                        LinearProgressIndicator()
                        Spacer(Modifier.height(4.dp))
                        Text("Mengunduh...")
                    }
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    if (!UpdateManager.canInstallPackages(context)) {
                        needPermission = true
                        UpdateManager.openInstallPermissionSettings(context)
                    } else {
                        needPermission = false
                        error = null
                        downloading = true
                        progress = -1
                        scope.launch {
                            val result = UpdateManager.downloadAndInstall(context, info) {
                                progress = it
                            }
                            downloading = false
                            result.onFailure {
                                error = "Gagal update: ${it.message ?: "tidak diketahui"}. " +
                                    "Periksa koneksi lalu coba lagi."
                            }
                        }
                    }
                }
            ) { Text("Update Sekarang") }
        },
        dismissButton = {
            if (!info.mandatory) {
                TextButton(
                    enabled = !downloading,
                    onClick = { dismissedCode = info.versionCode }
                ) { Text("Nanti") }
            }
        }
    )
}
