package id.thekebabfactory.kasir.ui

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import id.thekebabfactory.kasir.print.ReceiptPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@Composable
fun rememberLogoBitmap(logo: String): ImageBitmap? {
    return produceState<ImageBitmap?>(initialValue = null, key1 = logo) {
        value = if (logo.isBlank()) null else withContext(Dispatchers.IO) {
            when {
                logo.startsWith("data:image", ignoreCase = true) ->
                    ReceiptPdf.decodeDataUrl(logo)?.asImageBitmap()

                logo.startsWith("http://", ignoreCase = true) ||
                    logo.startsWith("https://", ignoreCase = true) -> runCatching {
                    val client = OkHttpClient.Builder()
                        .connectTimeout(6, TimeUnit.SECONDS)
                        .readTimeout(8, TimeUnit.SECONDS)
                        .build()
                    client.newCall(Request.Builder().url(logo).build()).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val bytes = resp.body?.bytes() ?: return@use null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }
                }.getOrNull()

                else -> null
            }
        }
    }.value
}
