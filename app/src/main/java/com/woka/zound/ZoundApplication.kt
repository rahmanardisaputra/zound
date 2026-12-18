package com.woka.zound

import android.app.Application
import com.woka.zound.data.local.LibraryStore
import com.woka.zound.data.python.ZoundPythonClient
import com.woka.zound.player.ZoundPlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ZoundAppContainer(app: Application) {
    val libraryStore = LibraryStore(app)
    val pythonClient = ZoundPythonClient(app)
    val playerController = ZoundPlayerController(app, pythonClient, libraryStore)
}

class ZoundApplication : Application() {

    lateinit var container: ZoundAppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = ZoundAppContainer(this)
        // Warm up embedded music engine in background
        appScope.launch {
            val prefs = container.libraryStore.state.value
            runCatching {
                container.pythonClient.initAndGetStatus(prefs.countryCode)
            }
        }
    }
}
