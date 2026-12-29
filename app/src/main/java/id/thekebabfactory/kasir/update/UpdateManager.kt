package id.thekebabfactory.kasir.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Info versi terbaru dari version.json di GitHub Release. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    val mandatory: Boolean,
    val sha256: String = ""
)

/**
 * Auto-update tanpa Play Store, pola seperti Binance: aplikasi mengecek
 * version.json di rilis terbaru, menawarkan update, mengunduh APK, lalu
 * membuka installer Android. Pemasangan tetap butuh konfirmasi pengguna
 * dan izin "install unknown apps" untuk aplikasi ini.
 *
 * CATATAN repo private: URL di bawah hanya bisa diakses tanpa login bila
 * repo (atau repo rilisnya) publik. Jangan pernah menaruh token GitHub di
 * aplikasi. Bila repo tetap private, arahkan URL ini ke proxy publik
 * (mis. thekebabfactory.biz.id) atau repo rilis publik terpisah.
 */
object UpdateManager {

    const val UPDATE_JSON_URL =
        "https://github.com/masadzim/KF-Kasir-Native/releases/latest/download/version.json"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** Parse version.json; null bila format tidak dikenal. Murni, bisa diuji. */
    fun parseUpdateJson(raw: String): UpdateInfo? = runCatching {
        val obj: JsonObject = Json.parseToJsonElement(raw).jsonObject
        val code = obj["versionCode"]?.jsonPrimitive?.intOrNull ?: return null
        val url = obj["apkUrl"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (code <= 0 || !url.startsWith("https://")) return null
        UpdateInfo(
            versionCode = code,
            versionName = obj["versionName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            apkUrl = url,
            notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            mandatory = obj["mandatory"]?.jsonPrimitive?.booleanOrNull ?: false,
            sha256 = obj["sha256"]?.jsonPrimitive?.contentOrNull.orEmpty()
        )
    }.getOrNull()

    fun isNewer(info: UpdateInfo, currentVersionCode: Int): Boolean =
        info.versionCode > currentVersionCode

    /** Cek rilis terbaru. Gagal/offline = null, kasir tidak terganggu. */
    suspend fun checkLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(UPDATE_JSON_URL).get().build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                parseUpdateJson(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Buka pengaturan izin install unknown apps untuk aplikasi ini. */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + context.packageName)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /**
     * Unduh APK ke cache, verifikasi sha256 bila disediakan, lalu buka
     * installer. onProgress menerima 0..100, atau -1 bila ukuran tak diketahui.
     */
    suspend fun downloadAndInstall(
        context: Context,
        info: UpdateInfo,
        onProgress: (Int) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeVersion = info.versionName.ifEmpty { info.versionCode.toString() }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
            val apk = File(dir, "KF-Kasir-$safeVersion.apk")
            val request = Request.Builder().url(info.apkUrl).get().build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Unduhan gagal (HTTP ${resp.code})")
                val body = resp.body ?: throw IOException("Unduhan kosong")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    apk.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            onProgress(if (total > 0) (done * 100 / total).toInt() else -1)
                        }
                    }
                }
            }
            if (apk.length() <= 0L) throw IOException("File APK kosong")
            if (info.sha256.isNotEmpty() && !sha256Of(apk).equals(info.sha256, ignoreCase = true)) {
                apk.delete()
                throw IOException("Checksum APK tidak cocok, unduhan dibatalkan")
            }
            withContext(Dispatchers.Main) { launchInstaller(context, apk) }
        }
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun launchInstaller(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
