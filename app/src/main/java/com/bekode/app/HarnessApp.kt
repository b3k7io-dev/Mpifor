package com.bekode.app

import android.app.Application
import android.content.ComponentCallbacks2
import com.bekode.app.agent.VideoAgentEngine
import com.bekode.app.asr.TinyAsrEngine
import com.bekode.app.data.SettingsRepository
import com.bekode.app.data.db.AppDatabase
import com.bekode.app.data.storage.KeyStoreManager
import com.bekode.app.data.storage.StorageManager
import com.bekode.app.engine.ProjectExporter
import com.bekode.app.engine.VideoExportEngine
import com.bekode.app.plugins.PluginManager
import com.bekode.app.skills.SkillStore
import com.bekode.app.tools.VideoToolRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Application) {
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val db = AppDatabase.get(context)
    val dao = db.dao()
    val storage = StorageManager(context)
    val keyStore = KeyStoreManager(context)
    val settings = SettingsRepository(context)
    val pluginManager = PluginManager(context, httpClient)
    val skillStore = SkillStore(context, pluginManager)
    val tinyAsr = TinyAsrEngine(context)
    val exporter = VideoExportEngine(context, httpClient)
    val projectExporter = ProjectExporter(context, storage, pluginManager, skillStore, httpClient)
    val toolRegistry = VideoToolRegistry(context, storage, dao, tinyAsr, skillStore)
    val agentEngine = VideoAgentEngine(dao, keyStore, skillStore, toolRegistry)

    private val _reduceEffects = MutableStateFlow(false)
    val reduceEffects: StateFlow<Boolean> = _reduceEffects.asStateFlow()

    fun notifyTrimMemory(level: Int) {
        exporter.notifyTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            _reduceEffects.value = true
        }
    }
}

class HarnessApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized) {
            container.notifyTrimMemory(level)
        }
    }
}
