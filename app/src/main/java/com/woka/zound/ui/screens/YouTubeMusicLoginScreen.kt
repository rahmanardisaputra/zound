package com.woka.zound.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.woka.zound.ui.theme.*
import org.json.JSONObject

private const val YTM_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F&hl=en"

fun clearYouTubeMusicWebViewCookies() {
    runCatching {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.flush()
    }
}

private fun mergeCookieStrings(primary: String?, secondary: String?): String {
    val map = LinkedHashMap<String, String>()
    listOf(secondary, primary).forEach { raw ->
        if (!raw.isNullOrBlank()) {
            raw.split(";").forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val key = part.substring(0, idx).trim()
                    val value = part.substring(idx + 1).trim()
                    if (key.isNotBlank()) map[key] = value
                }
            }
        }
    }
    return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

private fun hasAuthCookie(cookie: String): Boolean {
    return cookie.contains("__Secure-3PAPISID=") || cookie.contains("SAPISID=")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeMusicLoginScreen(
    isLoggingIn: Boolean,
    loginError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onLoginWithCookie: (cookie: String, userAgent: String, authUser: String, visitorId: String, brandUser: String) -> Unit,
    onLoginWithRawHeaders: (headersRaw: String, brandUser: String) -> Unit
) {
    var useManualTab by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(YTM_LOGIN_URL) }
    var pageLoading by remember { mutableStateOf(true) }
    var autoTriggered by remember { mutableStateOf(false) }
    var cleanedUserAgent by remember { mutableStateOf("") }

    var manualInput by remember { mutableStateOf("") }
    var brandAccountId by remember { mutableStateOf("") }

    BackHandler {
        val wv = webViewRef
        if (!useManualTab && wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    fun captureAndSubmit(wv: WebView?) {
        val cm = CookieManager.getInstance()
        cm.flush()
        val ytmCookies = cm.getCookie("https://music.youtube.com")
        val ytCookies = cm.getCookie("https://www.youtube.com")
        val merged = mergeCookieStrings(ytmCookies, ytCookies)
        if (!hasAuthCookie(merged)) {
            return
        }
        val ua = cleanedUserAgent.ifBlank {
            wv?.settings?.userAgentString.orEmpty()
        }

        if (wv != null) {
            val js = """
                (function() {
                  try {
                    var cfg = (window.ytcfg && window.ytcfg.get) ? window.ytcfg : null;
                    return JSON.stringify({
                      visitorId: cfg ? (cfg.get('VISITOR_DATA') || '') : '',
                      authUser: cfg ? String(cfg.get('SESSION_INDEX') ?? '0') : '0',
                      brandUser: cfg ? (cfg.get('DELEGATED_SESSION_ID') || '') : ''
                    });
                  } catch (e) {
                    return JSON.stringify({ visitorId: '', authUser: '0', brandUser: '' });
                  }
                })();
            """.trimIndent()
            wv.evaluateJavascript(js) { raw ->
                var visitorId = ""
                var authUser = "0"
                var brandUser = ""
                runCatching {
                    val decoded = org.json.JSONTokener(raw ?: "{}").nextValue()?.toString() ?: "{}"
                    val obj = JSONObject(decoded)
                    visitorId = obj.optString("visitorId", "")
                    authUser = obj.optString("authUser", "0")
                    brandUser = obj.optString("brandUser", "")
                }
                onLoginWithCookie(merged, ua, authUser, visitorId, brandUser)
            }
        } else {
            onLoginWithCookie(merged, ua, "0", "", "")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZoundBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZoundSurface)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, "Close", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sign in to YouTube Music",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Text(
                    text = if (useManualTab) "Paste browser Cookie or Request Headers"
                    else "Syncs Liked Songs, Playlists, History & Home",
                    style = MaterialTheme.typography.bodySmall,
                    color = ZoundTextSecondary
                )
            }
            if (!useManualTab) {
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Rounded.Refresh, "Reload", tint = ZoundTextSecondary)
                }
            }
        }

        // Mode switcher (In-App Google Login vs Manual Cookie/Headers)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZoundSurface)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LoginModeChip(
                label = "Google Login",
                selected = !useManualTab,
                modifier = Modifier.weight(1f),
                onClick = {
                    onClearError()
                    useManualTab = false
                }
            )
            LoginModeChip(
                label = "Cookie / Headers",
                selected = useManualTab,
                modifier = Modifier.weight(1f),
                onClick = {
                    onClearError()
                    useManualTab = true
                }
            )
        }

        if (pageLoading && !useManualTab) {
            LinearProgressIndicator(
                color = ZoundCrimson,
                trackColor = ZoundSurfaceVariant,
                modifier = Modifier.fillMaxWidth().height(2.5.dp)
            )
        }

        // Error banner if login failed
        if (!loginError.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZoundCrimsonDark)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = loginError,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClearError, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, "Dismiss", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (!useManualTab) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)

                            // Strip '; wv' so Google Sign-In treats this as standard mobile Chrome
                            val defaultUa = WebSettings.getDefaultUserAgent(ctx)
                            val chromeUa = defaultUa
                                .replace("; wv)", ")")
                                .replace("Version/4.0 ", "")
                            cleanedUserAgent = chromeUa

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                userAgentString = chromeUa
                                setSupportZoom(true)
                                builtInZoomControls = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    pageLoading = true
                                    if (url != null) currentUrl = url
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    pageLoading = false
                                    if (url != null) currentUrl = url
                                    val isYtmHost = url != null &&
                                        (url.startsWith("https://music.youtube.com") ||
                                            url.startsWith("https://m.youtube.com"))
                                    if (isYtmHost && !autoTriggered && !isLoggingIn) {
                                        val merged = mergeCookieStrings(
                                            CookieManager.getInstance().getCookie("https://music.youtube.com"),
                                            CookieManager.getInstance().getCookie("https://www.youtube.com")
                                        )
                                        if (hasAuthCookie(merged)) {
                                            autoTriggered = true
                                            // Wait briefly for ytcfg to initialize on the page
                                            view?.postDelayed({
                                                captureAndSubmit(view)
                                            }, 900L)
                                        }
                                    }
                                }
                            }

                            webChromeClient = WebChromeClient()
                            loadUrl(YTM_LOGIN_URL)
                            webViewRef = this
                        }
                    },
                    onRelease = { wv ->
                        wv.stopLoading()
                        wv.destroy()
                    }
                )
            } else {
                // Manual Cookie / Headers Paste UI
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Login via Browser Cookie / Headers",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = "Tempel Request Headers dari DevTools (music.youtube.com -> Network -> /browse) atau langsung string Cookie yang mengandung __Secure-3PAPISID.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZoundTextSecondary
                    )
                    OutlinedTextField(
                        value = manualInput,
                        onValueChange = { manualInput = it },
                        label = { Text("Request Headers atau Cookie") },
                        placeholder = { Text("cookie: ... __Secure-3PAPISID=...;\nx-goog-authuser: 0") },
                        minLines = 6,
                        maxLines = 12,
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = Color.White
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = ZoundChipBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = ZoundCrimson
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = brandAccountId,
                        onValueChange = { brandAccountId = it },
                        label = { Text("Brand Account ID (opsional)") },
                        placeholder = { Text("Kosongkan untuk akun utama") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = ZoundChipBorder,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = ZoundCrimson
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (manualInput.isNotBlank()) {
                                onLoginWithRawHeaders(manualInput.trim(), brandAccountId.trim())
                            }
                        },
                        enabled = !isLoggingIn && manualInput.isNotBlank(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = ZoundBlack
                        ),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Verify & Sync Account", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Loading verification overlay
            if (isLoggingIn) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.78f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(ZoundSurfaceHigh)
                            .padding(28.dp)
                    ) {
                        CircularProgressIndicator(color = ZoundCrimson)
                        Text(
                            text = "Verifying YouTube Music account...",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Bottom helper bar on WebView tab for manual capture / brand account switching
        if (!useManualTab) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZoundSurface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (currentUrl.contains("music.youtube.com"))
                        "YouTube Music loaded — ready to sync"
                    else
                        "Sign in with your Google account",
                    style = MaterialTheme.typography.bodySmall,
                    color = ZoundTextSecondary,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        autoTriggered = false
                        captureAndSubmit(webViewRef)
                    },
                    enabled = !isLoggingIn,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZoundCrimson,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync Now", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LoginModeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color.White else ZoundSurfaceElevated)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) ZoundBlack else ZoundTextPrimary
        )
    }
}
