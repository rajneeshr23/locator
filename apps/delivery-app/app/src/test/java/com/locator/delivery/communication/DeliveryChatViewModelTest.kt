package com.locator.delivery.communication

import com.locator.delivery.navigation.DeliveryNavScreen
import com.locator.delivery.navigation.DeliveryNavigationApiClient
import com.locator.delivery.navigation.DeliveryNavigationViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DeliveryChatViewModelTest {

    private lateinit var mockWebServer: MockWebServer

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
    }

    @After
    fun tearDown() {
        runCatching { mockWebServer.shutdown() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `partner opens chat loads templates sends translated message and handles microphone privacy plus text fallback`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher)

        val delId = "11111111-1111-1111-1111-111111111111"
        val destId = "22222222-2222-2222-2222-222222222222"
        val bldId = "33333333-3333-3333-3333-333333333333"
        val entId = "44444444-4444-4444-4444-444444444444"
        val convId = "99999999-9999-9999-9999-999999999999"

        mockWebServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/ws/communications") ->
                        MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                            override fun onOpen(webSocket: WebSocket, response: Response) {
                                webSocket.send("CONNECTED\nversion:1.2\n\n\u0000")
                            }

                            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                                webSocket.close(code, reason)
                            }
                        })
                    path.startsWith("/api/v1/deliveries") ->
                        MockResponse().setBody("""{"items":[{"id":"$delId","destinationId":"$destId","customerId":"cust-1","deliveryPartnerId":"partner-1","status":"ASSIGNED"}]}""")
                    path == "/api/v1/destinations/$destId" ->
                        MockResponse().setBody("""{"id":"$destId","name":"Green Residency","address":"Sector 14","buildingId":"$bldId","flatNumber":"402","coordinate":{"latitude":12.97,"longitude":77.59},"verificationStatus":"VERIFIED"}""")
                    path == "/api/v1/geospatial/buildings/$bldId/details" ->
                        MockResponse().setBody("""{"building":{"id":"$bldId"},"entrances":[{"id":"$entId","buildingId":"$bldId","name":"Gate 3","entranceType":"MAIN_GATE","coordinate":{"latitude":12.97,"longitude":77.59},"verificationStatus":"VERIFIED"}],"handoverPoints":[]}""")
                    path.startsWith("/api/v1/handover/recommendations") ->
                        MockResponse().setResponseCode(404)
                    path == "/api/v1/communications/conversations/by-delivery/$delId" ->
                        MockResponse().setBody("""{"id":"$convId","deliveryId":"$delId","customerId":"cust-1","deliveryPartnerId":"partner-1","customerLanguage":"en","partnerLanguage":"hi","status":"ACTIVE"}""")
                    path.startsWith("/api/v1/communications/conversations/$convId/messages") && request.method == "GET" ->
                        MockResponse().setBody("""{"items":[{"id":"msg-1","conversationId":"$convId","deliveryId":"$delId","senderId":"cust-1","senderRole":"CUSTOMER","originalText":"Meet at Gate 3","sourceLanguage":"en","translatedText":"Gate 3 पर मिलें","targetLanguage":"hi","translationStatus":"TRANSLATED","preservedEntities":["Gate 3"],"deliveryStatus":"DELIVERED","createdAt":"2026-12-16T00:01:00Z"}]}""")
                    path.startsWith("/api/v1/translations/templates") ->
                        MockResponse().setBody("""{"language":"hi","supportedLanguages":["en","hi"],"templates":[{"key":"arrived_at_landmark","category":"ARRIVAL","language":"hi","template":"मैं {landmark} पर पहुँच गया हूँ।","renderedText":"मैं Green Residency पर पहुँच गया हूँ।"}]}""")
                    path == "/api/v1/communications/messages/msg-1/status" ->
                        MockResponse().setBody("""{"id":"msg-1","conversationId":"$convId","deliveryId":"$delId","senderId":"cust-1","senderRole":"CUSTOMER","originalText":"Meet at Gate 3","sourceLanguage":"en","translatedText":"Gate 3 पर मिलें","targetLanguage":"hi","translationStatus":"TRANSLATED","preservedEntities":["Gate 3"],"deliveryStatus":"READ","createdAt":"2026-12-16T00:01:00Z"}""")
                    path == "/api/v1/communications/conversations/$convId/messages" && request.method == "POST" ->
                        MockResponse().setResponseCode(201).setBody("""{"id":"msg-2","conversationId":"$convId","deliveryId":"$delId","senderId":"partner-1","senderRole":"DELIVERY_PARTNER","originalText":"मैं Green Residency पर पहुँच गया हूँ।","sourceLanguage":"hi","translatedText":"I have arrived at Green Residency.","targetLanguage":"en","translationStatus":"TRANSLATED","preservedEntities":["Green Residency"],"deliveryStatus":"SENT","createdAt":"2026-12-16T00:02:00Z"}""")
                    path == "/api/v1/translations/speech-translate" ->
                        MockResponse().setBody("""{"targetLanguage":"en","provider":"openai","preservedEntities":[],"textFallbackRequired":true,"fallbackReason":"Speech translation timed out; please send text."}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val base = mockWebServer.url("/api/v1").toString()
        val navRepo = DeliveryNavigationApiClient(base, { "partner-jwt" }, ioDispatcher = dispatcher)
        val commRepo = CommunicationApiClient(base, { "partner-jwt" }, ioDispatcher = dispatcher)

        val vm = DeliveryNavigationViewModel(
            repository = navRepo,
            customScope = scope,
            communicationRepository = commRepo,
            preferredPartnerLanguage = "hi"
        )

        vm.loadAssignments()
        vm.selectAssignment(vm.uiState.value.assignments.first())

        vm.openDeliveryChat()
        assertEquals(DeliveryNavScreen.DELIVERY_CHAT, vm.uiState.value.currentScreen)
        assertNotNull(vm.uiState.value.chatConversation)
        assertEquals(1, vm.uiState.value.chatMessages.size)
        assertEquals("Gate 3 पर मिलें", vm.uiState.value.chatMessages.first().translatedText)
        assertEquals(1, vm.uiState.value.chatTemplates.size)

        vm.updateChatDraft(
            vm.uiState.value.chatTemplates.first().renderedText!!,
            vm.uiState.value.chatTemplates.first().key
        )
        vm.sendChatMessage()
        assertEquals(2, vm.uiState.value.chatMessages.size)
        assertEquals("SENT", vm.uiState.value.chatMessages.last().deliveryStatus)
        assertEquals("I have arrived at Green Residency.", vm.uiState.value.chatMessages.last().translatedText)

        vm.requestMicrophonePrivacyPrompt()
        assertTrue(vm.uiState.value.showMicPrivacyDisclosure)

        vm.onMicrophonePermissionResult(granted = true, inMemoryAudioBytes = "RIFFtest".toByteArray())
        assertFalse(vm.uiState.value.showMicPrivacyDisclosure)
        assertTrue(vm.uiState.value.recordAudioGranted)
        assertEquals("Speech translation timed out; please send text.", vm.uiState.value.chatVoiceFallbackMessage)

        vm.onMicrophonePermissionResult(granted = false)
        assertFalse(vm.uiState.value.recordAudioGranted)
        assertTrue(vm.uiState.value.chatVoiceFallbackMessage!!.contains("text-only fallback"))

        vm.closeDeliveryChat()
        assertEquals(DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT, vm.uiState.value.currentScreen)
    }
}
