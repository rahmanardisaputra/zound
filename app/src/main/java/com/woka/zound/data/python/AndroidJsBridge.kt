package com.woka.zound.data.python

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.Log
import android.webkit.WebView
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.JavaScriptSandbox
import org.json.JSONTokener
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Native Android JavaScript runtime bridge called by Python's AndroidV8JCP (yt-dlp EJS).
 * Uses AndroidX JavaScriptSandbox (isolated Chromium V8 engine) with ParcelFileDescriptor
 * transfer for large scripts (>100 KB, bypassing Binder's 1 MB transaction limit),
 * falling back to headless WebView evaluation if JavaScriptSandbox is unsupported.
 */
class AndroidJsBridge(private val appContext: Context) {

    @Volatile
    private var sandbox: JavaScriptSandbox? = null
    private val sandboxLock = Any()

    fun isAvailable(): Boolean = true

    private fun getOrCreateSandbox(): JavaScriptSandbox? {
        if (!JavaScriptSandbox.isSupported()) return null
        sandbox?.let { return it }
        synchronized(sandboxLock) {
            sandbox?.let { return it }
            return try {
                val created = JavaScriptSandbox.createConnectedInstanceAsync(appContext)
                    .get(8, TimeUnit.SECONDS)
                sandbox = created
                created
            } catch (e: Exception) {
                Log.w(TAG, "JavaScriptSandbox unavailable, will use WebView fallback", e)
                null
            }
        }
    }

    fun evaluateJavaScript(script: String): String {
        val sb = getOrCreateSandbox()
        if (sb != null) {
            val isolate = try {
                val params = IsolateStartupParameters()
                if (sb.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE)) {
                    params.maxHeapSizeBytes = 128L * 1024L * 1024L
                }
                if (sb.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_EVALUATE_WITHOUT_TRANSACTION_LIMIT)) {
                    params.maxEvaluationReturnSizeBytes = 16 * 1024 * 1024
                }
                sb.createIsolate(params)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create JS isolate, reconnecting sandbox", e)
                synchronized(sandboxLock) {
                    sandbox = null
                }
                null
            }
            if (isolate != null) {
                var tempFile: File? = null
                var pfd: ParcelFileDescriptor? = null
                return try {
                    val future = if (
                        script.length > 100_000 &&
                        sb.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_EVALUATE_FROM_FD)
                    ) {
                        tempFile = File.createTempFile("zound_ejs_", ".js", appContext.cacheDir)
                        tempFile.writeText(script, Charsets.UTF_8)
                        pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        isolate.evaluateJavaScriptAsync(pfd)
                    } else {
                        isolate.evaluateJavaScriptAsync(script)
                    }
                    future.get(30, TimeUnit.SECONDS) ?: ""
                } catch (e: Exception) {
                    Log.w(TAG, "V8 isolate eval failed: ${e.message}")
                    "__ZOUND_JS_ERROR__:${e.message}"
                } finally {
                    try { pfd?.close() } catch (_: Exception) {}
                    try { tempFile?.delete() } catch (_: Exception) {}
                    try { isolate.close() } catch (_: Exception) {}
                }
            }
        }

        // Fallback to headless Android WebView on Main Looper
        return evaluateViaWebView(script)
    }

    private fun evaluateViaWebView(script: String): String {
        val latch = CountDownLatch(1)
        val outputRef = AtomicReference<String>("")
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            try {
                val wv = WebView(appContext)
                wv.settings.javaScriptEnabled = true
                wv.evaluateJavascript(script) { raw ->
                    try {
                        val decoded = if (raw == null || raw == "null") {
                            ""
                        } else {
                            JSONTokener(raw).nextValue()?.toString() ?: raw
                        }
                        outputRef.set(decoded)
                    } catch (_: Exception) {
                        outputRef.set(raw ?: "")
                    } finally {
                        wv.destroy()
                        latch.countDown()
                    }
                }
            } catch (e: Exception) {
                outputRef.set("__ZOUND_JS_ERROR__:${e.message}")
                latch.countDown()
            }
        }
        val completed = latch.await(25, TimeUnit.SECONDS)
        return if (completed) outputRef.get() else "__ZOUND_JS_ERROR__:WebView JS eval timeout"
    }

    fun close() {
        synchronized(sandboxLock) {
            try {
                sandbox?.close()
            } catch (_: Exception) {
            }
            sandbox = null
        }
    }

    companion object {
        private const val TAG = "ZoundAndroidJsBridge"
    }
}
