package io.github.shibmagit.originmediaisland

import android.app.Application
import io.github.shibmagit.originmediaisland.data.AppCatalogRepository
import io.github.shibmagit.originmediaisland.data.BridgePreferences
import io.github.shibmagit.originmediaisland.service.BridgeEngine

class OriginMediaIslandApp : Application() {

    lateinit var preferences: BridgePreferences
        private set

    lateinit var appCatalog: AppCatalogRepository
        private set

    lateinit var bridgeEngine: BridgeEngine
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = BridgePreferences(this)
        appCatalog = AppCatalogRepository(this)
        bridgeEngine = BridgeEngine(this, preferences)
        bridgeEngine.refreshPermissionsAndSettings()
    }
}
