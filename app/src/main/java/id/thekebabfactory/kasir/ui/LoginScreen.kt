package id.thekebabfactory.kasir.ui

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import id.thekebabfactory.kasir.KasirViewModel
import id.thekebabfactory.kasir.util.AppJson
import id.thekebabfactory.kasir.data.Branch
import id.thekebabfactory.kasir.data.Session
import id.thekebabfactory.kasir.ui.theme.KfBg
import id.thekebabfactory.kasir.ui.theme.KfBorder
import id.thekebabfactory.kasir.ui.theme.KfMuted
import id.thekebabfactory.kasir.ui.theme.KfMutedLight
import id.thekebabfactory.kasir.ui.theme.KfOrange
import id.thekebabfactory.kasir.ui.theme.KfOrangeSoft
import id.thekebabfactory.kasir.ui.theme.KfRed
import id.thekebabfactory.kasir.ui.theme.KfText
import id.thekebabfactory.kasir.util.bool
import id.thekebabfactory.kasir.util.obj
import id.thekebabfactory.kasir.util.str
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private const val RECAPTCHA_SITE_KEY = "6LdOGhItAAAAAHqcMLE_8gP81b_SUTGwX54b3czL"

private data class RecaptchaRequest(
    val id: Long,
    val onResult: (Result<String>) -> Unit
)

private data class PendingSession(
    val token: String,
    val userId: String,
    val nama: String,
    val role: String,
    val username: String
)

private sealed interface LoginStep {
    data object Credentials : LoginStep
    data class Otp(
        val userId: String,
        val nama: String,
        val role: String,
        val hint: String,
        val mode: String
    ) : LoginStep

    data class BranchSelect(
        val pending: PendingSession,
        val branches: List<Branch>
    ) : LoginStep
}

@Composable
fun rememberAssetImage(name: String): ImageBitmap? {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(name) {
        runCatching {
            context.assets.open(name).use { BitmapFactory.decodeStream(it) }.asImageBitmap()
        }.getOrNull()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RecaptchaHost(baseUrl: String, onResult: (Result<String>) -> Unit) {
    val currentOnResult by rememberUpdatedState(onResult)
    val handler = remember { Handler(Looper.getMainLooper()) }
    val done = remember { AtomicBoolean(false) }
    val webViewRef = remember { AtomicReference<WebView?>(null) }

    fun finish(result: Result<String>) {
        if (done.compareAndSet(false, true)) {
            handler.post { currentOnResult(result) }
        }
    }

    AndroidView(
        modifier = Modifier
            .width(2.dp)
            .height(2.dp)
            .alpha(0.01f),
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                runCatching { WebStorage.getInstance().deleteAllData() }
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onToken(token: String?) {
                        if (!token.isNullOrBlank()) finish(Result.success(token))
                        else finish(Result.failure(Exception("Token reCAPTCHA kosong")))
                    }

                    @JavascriptInterface
                    fun onError(message: String?) {
                        finish(Result.failure(Exception(message ?: "reCAPTCHA gagal")))
                    }
                }, "KFAndroid")
                loadUrl("$baseUrl/login.html?_=${System.currentTimeMillis()}")
                webViewRef.set(this)
            }
        }
    )

    LaunchedEffect(Unit) {
        val deadline = System.currentTimeMillis() + 30000
        var executed = false
        while (!done.get() && System.currentTimeMillis() < deadline) {
            val wv = webViewRef.get()
            if (wv == null) {
                delay(100)
                continue
            }
            if (!executed) {
                val latch = CompletableDeferred<String>()
                wv.evaluateJavascript(
                    "(typeof grecaptcha !== 'undefined' && typeof grecaptcha.execute === 'function' && typeof grecaptcha.ready === 'function') ? 'ready' : 'wait'"
                ) { v -> latch.complete(v ?: "wait") }
                val status = withTimeoutOrNull(1500) { latch.await() } ?: "wait"
                if (status.contains("ready")) {
                    executed = true
                    wv.evaluateJavascript(
                        "(function(){try{grecaptcha.ready(function(){grecaptcha.execute('$RECAPTCHA_SITE_KEY',{action:'login'}).then(function(t){KFAndroid.onToken(t||'');}).catch(function(e){KFAndroid.onError(String(e&&e.message||e));});});}catch(e){KFAndroid.onError(String(e&&e.message||e));}})()",
                        null
                    )
                }
            }
            delay(200)
        }
        if (!done.get()) {
            finish(Result.failure(Exception("Waktu verifikasi reCAPTCHA habis. Coba lagi atau login lewat halaman web.")))
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef.get()?.stopLoading()
                webViewRef.get()?.destroy()
            }
            webViewRef.set(null)
        }
    }
}

private fun decodeJsString(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching { AppJson.parseToJsonElement(raw).let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content } }
        .getOrNull()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebLoginScreen(
    baseUrl: String,
    onSession: (Session) -> Unit,
    onClose: () -> Unit
) {
    val handled = remember { AtomicBoolean(false) }
    val latestOnSession by rememberUpdatedState(onSession)
    var pageTitle by remember { mutableStateOf("Login via Web") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", tint = KfText)
            }
            Column(Modifier.weight(1f)) {
                Text("Login via Web", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = KfText)
                Text(pageTitle, fontSize = 11.sp, color = KfMuted, maxLines = 1)
            }
        }
        DividerLine()
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    runCatching { WebStorage.getInstance().deleteAllData() }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            pageTitle = url
                            if (handled.get()) return
                            view.evaluateJavascript(
                                "(function(){try{return localStorage.getItem('kf_session')||'';}catch(e){return '';}})()"
                            ) { raw ->
                                if (handled.get()) return@evaluateJavascript
                                val text = decodeJsString(raw)
                                if (!text.isNullOrBlank() && text.contains("sessionToken")) {
                                    val s = runCatching { AppJson.decodeFromString<Session>(text) }.getOrNull()
                                    if (s != null && s.sessionToken.isNotBlank() && s.isValid) {
                                        if (handled.compareAndSet(false, true)) latestOnSession(s)
                                    }
                                }
                            }
                        }
                    }
                    loadUrl("$baseUrl/login.html")
                }
            }
        )
    }
}

@Composable
fun LoginScreen(vm: KasirViewModel) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("kasir") }
    var step by remember { mutableStateOf<LoginStep>(LoginStep.Credentials) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var otp by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var pendingRecaptcha by remember { mutableStateOf<RecaptchaRequest?>(null) }
    var recaptchaSeq by remember { mutableStateOf(0L) }
    var showWebLogin by remember { mutableStateOf(false) }
    var selectedBranch by remember { mutableStateOf<String?>(null) }
    var baseUrlText by remember { mutableStateOf(vm.baseUrl()) }
    var showServerDialog by remember { mutableStateOf(false) }
    var serverInput by remember { mutableStateOf(baseUrlText) }

    val logo = rememberAssetImage("kebab_bot.png")

    fun requestRecaptcha(callback: (Result<String>) -> Unit) {
        recaptchaSeq += 1
        pendingRecaptcha = RecaptchaRequest(recaptchaSeq, callback)
    }

    fun submitCredentials() {
        val u = username.trim()
        val p = password.trim()
        error = null
        info = null
        if (mode == "kasir" && (u.isEmpty() || p.isEmpty())) {
            error = "Username dan password wajib diisi."
            return
        }
        loading = true
        requestRecaptcha { result ->
            result.onSuccess { token ->
                scope.launch {
                    if (mode == "admin") {
                        val res = vm.apiAdminRequestOtp(token)
                        res.onSuccess { body ->
                            loading = false
                            if (body.bool("success")) {
                                step = LoginStep.Otp(
                                    userId = "admin",
                                    nama = "Admin",
                                    role = "admin",
                                    hint = body.str("hint"),
                                    mode = "admin"
                                )
                                otp = ""
                            } else {
                                error = body.str("error").ifEmpty { "Gagal mengirim OTP." }
                            }
                        }.onFailure {
                            loading = false
                            error = "Gagal terhubung ke server."
                        }
                    } else {
                        val res = vm.apiLogin(u, p, token)
                        res.onSuccess { body ->
                            loading = false
                            if (body.bool("success")) {
                                step = LoginStep.Otp(
                                    userId = body.str("userId"),
                                    nama = body.str("nama"),
                                    role = body.str("role").ifEmpty { "kasir" },
                                    hint = body.str("waHint"),
                                    mode = "kasir"
                                )
                                otp = ""
                            } else {
                                error = body.str("error").ifEmpty { "Login gagal." }
                            }
                        }.onFailure {
                            loading = false
                            error = "Gagal terhubung ke server."
                        }
                    }
                }
            }.onFailure { e ->
                loading = false
                error = "Gagal verifikasi reCAPTCHA: ${e.message ?: "coba lagi"}"
            }
        }
    }

    fun resendOtp() {
        val s = step as? LoginStep.Otp ?: return
        error = null
        info = null
        loading = true
        requestRecaptcha { result ->
            result.onSuccess { token ->
                scope.launch {
                    if (s.mode == "admin") {
                        vm.apiAdminRequestOtp(token).onSuccess { body ->
                            loading = false
                            if (body.bool("success")) {
                                info = "OTP baru dikirim ke admin."
                                step = s.copy(hint = body.str("hint").ifEmpty { s.hint })
                            } else error = body.str("error").ifEmpty { "Gagal kirim ulang." }
                        }.onFailure {
                            loading = false
                            error = "Gagal kirim ulang."
                        }
                    } else {
                        vm.apiLogin(username.trim(), password.trim(), token).onSuccess { body ->
                            loading = false
                            if (body.bool("success")) {
                                otp = ""
                                info = "OTP baru dikirim ke WhatsApp."
                            } else error = body.str("error").ifEmpty { "Gagal kirim ulang." }
                        }.onFailure {
                            loading = false
                            error = "Gagal kirim ulang."
                        }
                    }
                }
            }.onFailure { e ->
                loading = false
                error = "Gagal verifikasi reCAPTCHA: ${e.message ?: "coba lagi"}"
            }
        }
    }

    fun loadBranches(pending: PendingSession) {
        loading = true
        error = null
        scope.launch {
            vm.apiFetchBranches().onSuccess { list ->
                loading = false
                selectedBranch = if (list.size == 1) list.first().idCabang else null
                step = LoginStep.BranchSelect(pending, list)
                if (list.isEmpty()) info = "Tidak ada cabang aktif."
            }.onFailure {
                loading = false
                step = LoginStep.BranchSelect(pending, emptyList())
                error = "Gagal memuat daftar cabang."
            }
        }
    }

    fun verifyOtp() {
        val s = step as? LoginStep.Otp ?: return
        val code = otp.filter { it.isDigit() }
        error = null
        info = null
        if (code.isEmpty()) {
            error = "Masukkan 6 digit kode OTP."
            return
        }
        loading = true
        scope.launch {
            vm.apiVerifyOtp(s.userId, code).onSuccess { body ->
                if (body.bool("success")) {
                    val token = body.str("sessionToken")
                    val user = body.obj("user")
                    val role = user?.str("role")?.ifEmpty { s.role } ?: s.role
                    val nama = user?.str("nama")?.ifEmpty { s.nama } ?: s.nama
                    if (role == "admin") {
                        loading = false
                        vm.completeLogin(
                            sessionToken = token,
                            userId = s.userId,
                            nama = nama.ifEmpty { "Admin" },
                            role = role,
                            idCabang = null,
                            username = username.trim()
                        )
                    } else {
                        val pending = PendingSession(token, s.userId, nama, role, username.trim())
                        loadBranches(pending)
                    }
                } else {
                    loading = false
                    otp = ""
                    error = body.str("error").ifEmpty { "OTP tidak valid." }
                }
            }.onFailure {
                loading = false
                error = "Gagal terhubung ke server."
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(KfBg)) {
        if (showWebLogin) {
            WebLoginScreen(
                baseUrl = baseUrlText,
                onSession = { s ->
                    showWebLogin = false
                    vm.completeLoginFromWeb(s)
                },
                onClose = { showWebLogin = false }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header brand
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(KfOrangeSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        if (logo != null) {
                            Image(
                                bitmap = logo,
                                contentDescription = "Mas Aladin",
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "The Kebab Factory",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp,
                            color = KfText
                        )
                        Text("A Grilled Passion · KF Kasir", fontSize = 11.sp, color = KfMuted)
                    }
                }
                Spacer(Modifier.height(22.dp))

                Column(
                    modifier = Modifier
                        .widthIn(max = 430.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .padding(22.dp)
                ) {
                    when (val current = step) {
                        is LoginStep.Credentials -> {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFF1F5F9))
                                    .padding(3.dp)
                            ) {
                                ModeTab(
                                    text = "Kasir / KDS",
                                    selected = mode == "kasir",
                                    modifier = Modifier.weight(1f)
                                ) {
                                    mode = "kasir"; error = null; info = null
                                }
                                ModeTab(
                                    text = "Admin",
                                    selected = mode == "admin",
                                    modifier = Modifier.weight(1f)
                                ) {
                                    mode = "admin"; error = null; info = null
                                }
                            }
                            Spacer(Modifier.height(18.dp))
                            Text("LOGIN", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KfOrange, letterSpacing = 1.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (mode == "admin") "Masuk sebagai Administrator" else "Masuk ke Akun",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                color = KfText
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (mode == "admin")
                                    "OTP akan dikirim ke nomor WA atau email yang terdaftar. Tidak perlu username/password."
                                else
                                    "Gunakan kredensial yang diberikan oleh manajer operasional.",
                                fontSize = 13.sp,
                                color = KfMuted,
                                lineHeight = 19.sp
                            )
                            Spacer(Modifier.height(14.dp))
                            ErrorBox(error)
                            InfoBox(info)

                            if (mode == "kasir") {
                                KfTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = "Username",
                                    placeholder = "cth: kasir_01"
                                )
                                Spacer(Modifier.height(10.dp))
                                KfTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = "Password",
                                    placeholder = "Masukkan password",
                                    keyboardType = KeyboardType.Password,
                                    visualTransformation = if (showPassword) VisualTransformation.None
                                    else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = "Tampilkan password",
                                                tint = KfMuted
                                            )
                                        }
                                    }
                                )
                                Spacer(Modifier.height(16.dp))
                            } else {
                                Spacer(Modifier.height(8.dp))
                            }

                            ThreeDButton(
                                text = if (mode == "admin") "Kirim OTP ke Admin" else "Lanjutkan",
                                onClick = { submitCredentials() },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !loading,
                                contentPadding = PaddingValues(vertical = 14.dp),
                                icon = if (loading) {
                                    {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Sistem diamankan dengan reCAPTCHA v3",
                                fontSize = 11.sp,
                                color = KfMutedLight,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            DividerLine()
                            Spacer(Modifier.height(12.dp))
                            ThreeDButton(
                                text = "Login lewat halaman web",
                                onClick = { showWebLogin = true },
                                modifier = Modifier.fillMaxWidth(),
                                style = White3D,
                                fontSize = 13.sp,
                                contentPadding = PaddingValues(vertical = 11.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            TextButton(
                                onClick = {
                                    serverInput = baseUrlText
                                    showServerDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Server: $baseUrlText", fontSize = 11.sp, color = KfMuted)
                            }
                        }

                        is LoginStep.Otp -> {
                            Text(
                                if (current.mode == "admin") "VERIFIKASI ADMIN" else "VERIFIKASI DUA LANGKAH",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = KfOrange,
                                letterSpacing = 1.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("Kode OTP", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = KfText)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (current.mode == "admin")
                                    "Kode 6 digit telah dikirim via WhatsApp atau email admin."
                                else
                                    "Kode 6 digit dikirim ke WhatsApp terdaftar.",
                                fontSize = 13.sp,
                                color = KfMuted
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFFF1F5F9))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(0xFF25D366))
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    (if (current.hint.isNotEmpty()) current.hint else "****xxxx").let {
                                        if (it.startsWith("WA:")) it else "WA: $it"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KfText
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            ErrorBox(error)
                            InfoBox(info)
                            KfTextField(
                                value = otp,
                                onValueChange = { v -> otp = v.filter { it.isDigit() }.take(6) },
                                placeholder = "6 digit OTP",
                                keyboardType = KeyboardType.Number
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Tidak menerima kode?", fontSize = 12.sp, color = KfMuted)
                                TextButton(onClick = { resendOtp() }, enabled = !loading) {
                                    Text("Kirim Ulang", fontSize = 12.sp, color = KfOrange, fontWeight = FontWeight.Bold)
                                }
                            }
                            ThreeDButton(
                                text = if (current.mode == "admin") "Masuk Dashboard" else "Verifikasi & Lanjut",
                                onClick = { verifyOtp() },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !loading,
                                contentPadding = PaddingValues(vertical = 14.dp),
                                icon = if (loading) {
                                    {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null
                            )
                            Spacer(Modifier.height(12.dp))
                            TextButton(
                                onClick = {
                                    step = LoginStep.Credentials
                                    otp = ""
                                    error = null
                                    info = null
                                    loading = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Kembali", color = KfMuted, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        is LoginStep.BranchSelect -> {
                            Text(
                                "PILIH LOKASI",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = KfOrange,
                                letterSpacing = 1.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("Pilih Cabang", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = KfText)
                            Spacer(Modifier.height(6.dp))
                            Text("Kamu bertugas di cabang mana hari ini?", fontSize = 13.sp, color = KfMuted)
                            Spacer(Modifier.height(14.dp))
                            ErrorBox(error)
                            InfoBox(info)

                            if (current.branches.isEmpty()) {
                                Text("Tidak ada cabang aktif.", fontSize = 13.sp, color = KfMuted, modifier = Modifier.padding(vertical = 8.dp))
                                ThreeDButton(
                                    text = "Muat Ulang Cabang",
                                    onClick = {
                                        info = null
                                        loadBranches(current.pending)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    style = White3D,
                                    enabled = !loading,
                                    contentPadding = PaddingValues(vertical = 11.dp)
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (b in current.branches) {
                                        val selected = selectedBranch == b.idCabang
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (selected) KfOrangeSoft else Color.White)
                                                .border(
                                                    1.5.dp,
                                                    if (selected) KfOrange else KfBorder,
                                                    RoundedCornerShape(12.dp)
                                                )
                                                .clickable { selectedBranch = b.idCabang }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(18.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .border(2.dp, if (selected) KfOrange else KfBorder, RoundedCornerShape(50))
                                                    .padding(3.dp)
                                            ) {
                                                if (selected) {
                                                    Box(
                                                        Modifier
                                                            .fillMaxSize()
                                                            .clip(RoundedCornerShape(50))
                                                            .background(KfOrange)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column {
                                                Text(b.namaCabang, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = KfText)
                                                if (b.alamat.isNotEmpty()) {
                                                    Text(b.alamat, fontSize = 11.sp, color = KfMuted)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            ThreeDButton(
                                text = "Mulai Bekerja",
                                onClick = {
                                    val id = selectedBranch
                                    if (id == null) {
                                        error = "Pilih cabang terlebih dahulu."
                                    } else {
                                        vm.completeLogin(
                                            sessionToken = current.pending.token,
                                            userId = current.pending.userId,
                                            nama = current.pending.nama,
                                            role = current.pending.role,
                                            idCabang = id,
                                            username = current.pending.username
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !loading && selectedBranch != null,
                                contentPadding = PaddingValues(vertical = 14.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            TextButton(
                                onClick = {
                                    step = LoginStep.Otp(
                                        userId = current.pending.userId,
                                        nama = current.pending.nama,
                                        role = current.pending.role,
                                        hint = "",
                                        mode = "kasir"
                                    )
                                    otp = ""
                                    error = null
                                    info = null
                                    loading = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Kembali", color = KfMuted, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF1F5F9))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Ponorogo", fontSize = 11.sp, color = KfMuted)
                    }
                }
            }
        }

        pendingRecaptcha?.let { req ->
            androidx.compose.runtime.key(req.id) {
                RecaptchaHost(
                    baseUrl = baseUrlText,
                    onResult = { result ->
                        val current = pendingRecaptcha
                        if (current != null && current.id == req.id) {
                            pendingRecaptcha = null
                            current.onResult(result)
                        }
                    }
                )
            }
        }
    }

    if (showServerDialog) {
        Dialog(onDismissRequest = { showServerDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .padding(20.dp)
            ) {
                Text("Server API", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KfText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Alamat server PWA (default https://www.thekebabfactory.biz.id). Login reCAPTCHA juga memakai alamat ini.",
                    fontSize = 12.sp,
                    color = KfMuted
                )
                Spacer(Modifier.height(12.dp))
                KfTextField(
                    value = serverInput,
                    onValueChange = { serverInput = it },
                    placeholder = "https://www.thekebabfactory.biz.id",
                    keyboardType = KeyboardType.Uri
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThreeDButton(
                        text = "Batal",
                        onClick = { showServerDialog = false },
                        modifier = Modifier.weight(1f),
                        style = White3D,
                        contentPadding = PaddingValues(vertical = 11.dp)
                    )
                    ThreeDButton(
                        text = "Simpan",
                        onClick = {
                            if (vm.saveBaseUrl(serverInput)) {
                                baseUrlText = serverInput.trim().trimEnd('/')
                                showServerDialog = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTab(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) KfOrange else KfMuted
        )
    }
}

@Composable
private fun ErrorBox(message: String?) {
    if (!message.isNullOrBlank()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFEE2E2))
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(message, color = Color(0xFFB91C1C), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun InfoBox(message: String?) {
    if (!message.isNullOrBlank()) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFECFDF5))
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(message, color = Color(0xFF047857), fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}
