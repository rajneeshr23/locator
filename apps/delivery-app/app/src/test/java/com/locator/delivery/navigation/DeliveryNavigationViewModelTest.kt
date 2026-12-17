package com.locator.delivery.navigation

import com.locator.delivery.location.CoordinateSample
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DeliveryNavigationViewModelTest {

    private lateinit var mockWebServer: MockWebServer

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `full partner flow assignments to entrance selection route preview off-route recalc arrival and completion`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)

        val delId = "11111111-1111-1111-1111-111111111111"
        val destId = "22222222-2222-2222-2222-222222222222"
        val bldId = "33333333-3333-3333-3333-333333333333"
        val entId = "44444444-4444-4444-4444-444444444444"
        val hpId = "55555555-5555-5555-5555-555555555555"

        // 1. GET /deliveries
        mockWebServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {"items":[{"id":"$delId","destinationId":"$destId","customerId":"cust-1","deliveryPartnerId":"partner-1","status":"ASSIGNED","updatedAt":"2026-12-16T00:00:00Z"}]}
                """.trimIndent()
            )
        )
        // 2. GET /destinations/{destId}
        mockWebServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {"id":"$destId","name":"Home","address":"MG Road","buildingId":"$bldId","buildingName":"Emerald Court","tower":"B","floor":"3","flatNumber":"301","coordinate":{"latitude":12.9719,"longitude":77.5950,"accuracyMeters":5.0},"preferredEntranceId":"$entId","preferredHandoverPointId":"$hpId","verificationStatus":"VERIFIED"}
                """.trimIndent()
            )
        )
        // 3. GET /geospatial/buildings/{bldId}/details (3 entrances on one building -> route targets selected Gate 2)
        mockWebServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "building":{"id":"$bldId","name":"Emerald Court"},
                  "entrances":[
                    {"id":"ent-gate-1","buildingId":"$bldId","name":"Gate 1","entranceType":"MAIN_GATE","coordinate":{"latitude":12.9715,"longitude":77.5944,"accuracyMeters":5.0},"verificationStatus":"VERIFIED","accessRestrictions":{}},
                    {"id":"$entId","buildingId":"$bldId","name":"Gate 2","entranceType":"DELIVERY_ENTRANCE","coordinate":{"latitude":12.9718,"longitude":77.5949,"accuracyMeters":5.0},"verificationStatus":"VERIFIED","accessRestrictions":{}},
                    {"id":"ent-gate-3","buildingId":"$bldId","name":"Gate 3","entranceType":"SECURITY_CABIN","coordinate":{"latitude":12.9722,"longitude":77.5955,"accuracyMeters":5.0},"verificationStatus":"UNVERIFIED","accessRestrictions":{}}
                  ],
                  "handoverPoints":[{"id":"$hpId","buildingId":"$bldId","name":"Security Desk","pointType":"SECURITY_CABIN","coordinate":{"latitude":12.9700,"longitude":77.5940,"accuracyMeters":4.0},"verificationStatus":"VERIFIED","accessibilityMetadata":{"accessible":true},"navigationInstructions":"Leave parcel with desk guard"}]
                }
                """.trimIndent()
            )
        )
        // 4. GET /handover/recommendations/{delId}
        mockWebServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "recommendationId":"rec-1",
                  "deliveryId":"$delId",
                  "destinationId":"$destId",
                  "recommendedHandoverPointId":"$hpId",
                  "customerPreferenceOverridden":true,
                  "overrideReason":"Customer preferred rear gate was excluded: Gate closed",
                  "candidates":[{"handoverPointId":"$hpId","name":"Security Desk","pointType":"SECURITY_CABIN","rank":1,"score":0.92,"verificationStatus":"VERIFIED","accessible":true,"customerPreferred":false,"distanceMeters":22.0,"restrictions":[],"navigationInstructions":"Leave parcel with desk guard","explanation":"22m away; Accessible; Verified location."}],
                  "excludedCandidates":[{"handoverPointId":"hp-closed","name":"Rear Gate","pointType":"MAIN_GATE","verificationStatus":"VERIFIED","customerPreferred":true,"restrictions":["Gate closed"],"exclusionReason":"Access is restricted"}]
                }
                """.trimIndent()
            )
        )
        // 5. POST /handover/select
        mockWebServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"selectionId":"sel-1","deliveryId":"$delId","destinationId":"$destId","handoverPointId":"$hpId","overrideCustomerPreference":true,"selectedAt":"2026-12-16T00:00:30Z"}"""
            )
        )
        // 6. POST /navigation/routes
        mockWebServer.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """
                {
                  "id":"route-initial",
                  "deliveryId":"$delId",
                  "destinationId":"$destId",
                  "targetEntranceId":"$entId",
                  "targetHandoverPointId":"$hpId",
                  "provider":"mock",
                  "profile":"TWO_WHEELER",
                  "origin":{"latitude":12.9700,"longitude":77.5900,"accuracyMeters":5.0},
                  "destination":{"latitude":12.9700,"longitude":77.5940,"accuracyMeters":4.0},
                  "distanceMeters":434.0,
                  "durationSeconds":48,
                  "encodedPolyline":"",
                  "instructions":["Head east","Leave parcel with desk guard"],
                  "steps":[{"instruction":"Head east","distanceMeters":434.0,"durationSeconds":48,"maneuverType":"depart","streetName":"MG Rd","location":{"latitude":12.9700,"longitude":77.5900}}],
                  "alternatives":[{"alternativeIndex":1,"summary":"Outer Service Lane","distanceMeters":510.0,"durationSeconds":60,"encodedPolyline":"","steps":[]}],
                  "lastFiftyMetersGuidance":{"buildingName":"Emerald Court","entranceName":"Gate 2","entranceVerificationStatus":"VERIFIED","handoverPointName":"Security Desk","handoverInstructions":"Leave parcel with desk guard","accessPathInstructions":["Pass Gate 2 barrier"]}
                }
                """.trimIndent()
            )
        )
        // 5. PATCH /deliveries/{delId}/status (EN_ROUTE)
        mockWebServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":"$delId","destinationId":"$destId","customerId":"cust-1","deliveryPartnerId":"partner-1","status":"EN_ROUTE","updatedAt":"2026-12-16T00:01:00Z"}"""
            )
        )
        // 6. POST /navigation/routes/route-initial/recalculate
        mockWebServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "id":"route-recalc-2",
                  "deliveryId":"$delId",
                  "destinationId":"$destId",
                  "targetEntranceId":"$entId",
                  "targetHandoverPointId":"$hpId",
                  "provider":"mock",
                  "profile":"TWO_WHEELER",
                  "origin":{"latitude":12.9710,"longitude":77.5920,"accuracyMeters":5.0},
                  "destination":{"latitude":12.9700,"longitude":77.5940,"accuracyMeters":4.0},
                  "distanceMeters":245.0,
                  "durationSeconds":28,
                  "encodedPolyline":"",
                  "instructions":["Turn south toward Security Desk"],
                  "steps":[{"instruction":"Turn south toward Security Desk","distanceMeters":245.0,"durationSeconds":28,"maneuverType":"turn","streetName":"Gate Lane","location":{"latitude":12.9710,"longitude":77.5920}}],
                  "alternatives":[],
                  "recalculatedFromRouteId":"route-initial",
                  "recalculationReason":"Off-route deviation"
                }
                """.trimIndent()
            )
        )
        // 7. POST /deliveries/{delId}/complete
        mockWebServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"id":"$delId","destinationId":"$destId","customerId":"cust-1","deliveryPartnerId":"partner-1","status":"COMPLETED","completedAt":"2026-12-16T00:02:00Z"}"""
            )
        )

        val apiClient = DeliveryNavigationApiClient(
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "partner-jwt" },
            ioDispatcher = dispatcher
        )
        val vm = DeliveryNavigationViewModel(
            repository = apiClient,
            navigationEngine = LocatorTurnByTurnEngine(offRouteThresholdMeters = 40.0, arrivalRadiusMeters = 25.0),
            customScope = scope
        )
        vm.updateCurrentLocation(CoordinateSample(12.9700, 77.5900, 5.0))

        vm.loadAssignments()
        assertEquals(1, vm.uiState.value.assignments.size)

        vm.selectAssignment(vm.uiState.value.assignments.first())
        assertEquals(DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT, vm.uiState.value.currentScreen)
        assertEquals(3, vm.uiState.value.entrances.size)
        assertEquals(entId, vm.uiState.value.selectedEntranceId)
        assertEquals(hpId, vm.uiState.value.selectedHandoverPointId)
        assertTrue(vm.uiState.value.handoverRecommendation?.customerPreferenceOverridden == true)
        assertEquals(
            "22m away; Accessible; Verified location.",
            vm.uiState.value.handoverRecommendation?.candidates?.first()?.explanation
        )

        vm.loadRoutePreview()
        assertEquals(DeliveryNavScreen.ROUTE_PREVIEW, vm.uiState.value.currentScreen)
        assertEquals(1, vm.uiState.value.activeRoute?.alternatives?.size)
        assertEquals("Gate 2", vm.uiState.value.activeRoute?.lastFiftyMetersGuidance?.entranceName)

        vm.selectAlternative(1)
        vm.startTurnByTurnNavigation()
        assertEquals(DeliveryNavScreen.ACTIVE_NAVIGATION, vm.uiState.value.currentScreen)
        assertEquals("EN_ROUTE", vm.uiState.value.selectedAssignment?.status)

        // Off-route triggers recalculation
        vm.onNavigationLocationTick(CoordinateSample(12.9710, 77.5920, 6.0))
        assertEquals(1, vm.uiState.value.recalculationCount)
        assertEquals("route-recalc-2", vm.uiState.value.activeRoute?.id)

        // Arrival triggers arrival banner -> complete delivery
        vm.onNavigationLocationTick(CoordinateSample(12.97002, 77.59398, 5.0))
        assertTrue(vm.uiState.value.progress.arrivedAtTarget)

        vm.completeActiveDelivery("Left with desk guard")
        assertTrue(vm.uiState.value.deliveryCompleted)
        assertEquals("COMPLETED", vm.uiState.value.selectedAssignment?.status)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `handles backend API failures gracefully without crashing UI state`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)
        mockWebServer.enqueue(MockResponse().setResponseCode(502).setBody("""{"errorCode":"NAVIGATION_PROVIDER_UNAVAILABLE","message":"Routing backend unavailable"}"""))

        val apiClient = DeliveryNavigationApiClient(
            baseApiUrl = mockWebServer.url("/api/v1").toString(),
            accessTokenProvider = { "partner-jwt" },
            ioDispatcher = dispatcher
        )
        val vm = DeliveryNavigationViewModel(repository = apiClient, customScope = scope)
        vm.loadAssignments()

        assertFalse(vm.uiState.value.isLoading)
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(vm.uiState.value.errorMessage!!.contains("Routing backend unavailable"))
    }
}
