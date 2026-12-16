package com.locator.delivery.navigation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.locator.delivery.BuildConfig

class DeliveryNavigationActivity : ComponentActivity() {

    private var activeViewModel: DeliveryNavigationViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra(EXTRA_ACCESS_TOKEN)
        val repository = DeliveryNavigationApiClient(
            baseApiUrl = BuildConfig.LOCATOR_API_BASE_URL,
            accessTokenProvider = { token }
        )
        val engine = if (BuildConfig.MAPBOX_ACCESS_TOKEN.isNotBlank()) {
            MapboxNavigationSdkAdapter(applicationContext)
        } else {
            LocatorTurnByTurnEngine()
        }
        val vm = DeliveryNavigationViewModel(
            repository = repository,
            navigationEngine = engine
        )
        activeViewModel = vm
        vm.loadAssignments()

        setContent {
            MaterialTheme {
                val state by vm.uiState.collectAsState()
                DeliveryPartnerNavigationRoot(
                    state = state,
                    onRefreshAssignments = vm::loadAssignments,
                    onSelectAssignment = vm::selectAssignment,
                    onSelectEntrance = vm::selectEntrance,
                    onSelectHandover = vm::selectHandoverPoint,
                    onSelectProfile = vm::selectProfile,
                    onPreviewRoute = vm::loadRoutePreview,
                    onSelectAlternative = vm::selectAlternative,
                    onStartNavigation = vm::startTurnByTurnNavigation,
                    onRecalculate = {
                        state.activeRoute?.let { route ->
                            vm.triggerRouteRecalculation(route, state.currentLocation, "Manual recalculation")
                        }
                    },
                    onMarkArrived = vm::markArrivedAtGate,
                    onCompleteDelivery = { vm.completeActiveDelivery(null) },
                    onBackTo = vm::navigateBackTo
                )
            }
        }
    }

    companion object {
        const val EXTRA_ACCESS_TOKEN = "extra_access_token"
    }
}
