package com.locator.delivery.navigation

import android.content.Context
import com.locator.delivery.BuildConfig
import com.locator.delivery.location.CoordinateSample

/**
 * Isolates Mapbox Navigation SDK initialization behind TurnByTurnNavigationEngine.
 * Uses Mapbox Navigation SDK lifecycle when the SDK artifact and MAPBOX_ACCESS_TOKEN are present,
 * while delegating off-route / polyline / arrival tracking consistently without exposing Mapbox DTOs.
 */
class MapboxNavigationSdkAdapter(
    private val context: Context,
    private val delegate: LocatorTurnByTurnEngine = LocatorTurnByTurnEngine()
) : TurnByTurnNavigationEngine {

    override val engineName: String = "mapbox-sdk"

    override fun startNavigation(route: NavigationRoute, selectedAlternativeIndex: Int?) {
        ensureMapboxSdkInitialized()
        delegate.startNavigation(route, selectedAlternativeIndex)
    }

    override fun updateLocation(current: CoordinateSample): NavigationEngineTick {
        return delegate.updateLocation(current)
    }

    override fun stopNavigation() {
        delegate.stopNavigation()
    }

    private fun ensureMapboxSdkInitialized() {
        if (BuildConfig.MAPBOX_ACCESS_TOKEN.isBlank()) {
            return
        }
        // Reflective guard allows unit-test and tokenless builds to compile seamlessly
        // while initializing MapboxNavigationApp on Android devices with the SDK artifact bundled.
        runCatching {
            val optionsBuilderClass = Class.forName("com.mapbox.navigation.base.options.NavigationOptions\$Builder")
            val builder = optionsBuilderClass.getConstructor(Context::class.java).newInstance(context.applicationContext)
            val options = optionsBuilderClass.getMethod("build").invoke(builder)
            val appClass = Class.forName("com.mapbox.navigation.core.lifecycle.MapboxNavigationApp")
            val isSetup = appClass.getMethod("isSetup").invoke(null) as? Boolean ?: false
            if (!isSetup) {
                val optionsClass = Class.forName("com.mapbox.navigation.base.options.NavigationOptions")
                appClass.getMethod("setup", optionsClass).invoke(null, options)
            }
        }
    }
}
