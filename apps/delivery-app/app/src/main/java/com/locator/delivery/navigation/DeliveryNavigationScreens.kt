package com.locator.delivery.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.locator.delivery.offline.CacheFreshnessStatus
import com.locator.delivery.offline.OfflineTileDownloadStatus
import com.locator.delivery.offline.SyncConnectivityState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryPartnerNavigationRoot(
    state: DeliveryNavigationUiState,
    onRefreshAssignments: () -> Unit,
    onSelectAssignment: (DeliveryAssignment) -> Unit,
    onSelectEntrance: (String) -> Unit,
    onSelectHandover: (String) -> Unit,
    onSelectProfile: (TravelProfile) -> Unit,
    onPreviewRoute: () -> Unit,
    onSelectAlternative: (Int?) -> Unit,
    onStartNavigation: () -> Unit,
    onRecalculate: () -> Unit,
    onMarkArrived: () -> Unit,
    onCompleteDelivery: () -> Unit,
    onBackTo: (DeliveryNavScreen) -> Unit,
    onDownloadOfflineBundle: () -> Unit = {},
    onCancelOfflineDownload: () -> Unit = {},
    onRetryOfflineDownload: () -> Unit = {},
    onEvictOfflineCache: () -> Unit = {},
    onOpenCachedPhoto: (String) -> Unit = {},
    onDismissCachedPhoto: () -> Unit = {},
    onReportIncorrectEntrance: (String) -> Unit = {},
    onSyncOutboxNow: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onCloseChat: () -> Unit = {},
    onChatDraftChange: (String, String?) -> Unit = { _, _ -> },
    onSendChatMessage: () -> Unit = {},
    onRequestMicVoice: () -> Unit = {},
    onConfirmMicConsent: () -> Unit = {},
    onDismissMicConsent: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (state.currentScreen) {
                            DeliveryNavScreen.ASSIGNMENTS -> "Delivery Assignments"
                            DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT -> "Select Entrance & Handover"
                            DeliveryNavScreen.ROUTE_PREVIEW -> "Route Preview & Alternatives"
                            DeliveryNavScreen.ACTIVE_NAVIGATION -> "Turn-by-Turn Navigation"
                            DeliveryNavScreen.DELIVERY_CHAT -> "Customer Chat & Templates"
                        }
                    )
                },
                actions = {
                    SyncConnectivityBadge(
                        state = state.syncConnectivityState,
                        pendingCount = state.outboxItems.count {
                            it.status == "PENDING" || it.status == "SYNCING" || it.status == "FAILED"
                        },
                        onSyncClick = onSyncOutboxNow
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            state.errorMessage?.let { msg ->
                Surface(
                    color = Color(0xFFFDE8E8),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Text(
                        text = msg,
                        color = Color(0xFFB91C1C),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (state.isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            when (state.currentScreen) {
                DeliveryNavScreen.ASSIGNMENTS -> AssignmentsScreen(
                    assignments = state.assignments,
                    state = state,
                    onRefresh = onRefreshAssignments,
                    onSelect = onSelectAssignment,
                    onSyncNow = onSyncOutboxNow
                )
                DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT -> EntranceHandoverScreen(
                    state = state,
                    onSelectEntrance = onSelectEntrance,
                    onSelectHandover = onSelectHandover,
                    onSelectProfile = onSelectProfile,
                    onPreviewRoute = onPreviewRoute,
                    onBack = { onBackTo(DeliveryNavScreen.ASSIGNMENTS) }
                )
                DeliveryNavScreen.ROUTE_PREVIEW -> RoutePreviewScreen(
                    state = state,
                    onSelectAlternative = onSelectAlternative,
                    onStartNavigation = onStartNavigation,
                    onDownloadOffline = onDownloadOfflineBundle,
                    onCancelDownload = onCancelOfflineDownload,
                    onRetryDownload = onRetryOfflineDownload,
                    onEvictCache = onEvictOfflineCache,
                    onBack = { onBackTo(DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT) }
                )
                DeliveryNavScreen.ACTIVE_NAVIGATION -> ActiveNavigationScreen(
                    state = state,
                    onRecalculate = onRecalculate,
                    onMarkArrived = onMarkArrived,
                    onCompleteDelivery = onCompleteDelivery,
                    onOpenCachedPhoto = onOpenCachedPhoto,
                    onDismissCachedPhoto = onDismissCachedPhoto,
                    onReportIncorrectEntrance = onReportIncorrectEntrance,
                    onSyncOutboxNow = onSyncOutboxNow,
                    onOpenChat = onOpenChat,
                    onExit = { onBackTo(DeliveryNavScreen.ROUTE_PREVIEW) }
                )
                DeliveryNavScreen.DELIVERY_CHAT -> DeliveryChatPanel(
                    state = state,
                    onBack = onCloseChat,
                    onDraftChange = onChatDraftChange,
                    onSend = onSendChatMessage,
                    onRequestMicVoice = onRequestMicVoice,
                    onConfirmMicConsent = onConfirmMicConsent,
                    onDismissMicConsent = onDismissMicConsent
                )
            }
        }
    }
}

@Composable
private fun AssignmentsScreen(
    assignments: List<DeliveryAssignment>,
    state: DeliveryNavigationUiState,
    onRefresh: () -> Unit,
    onSelect: (DeliveryAssignment) -> Unit,
    onSyncNow: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Assigned Deliveries (${assignments.size})", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.syncConnectivityState == SyncConnectivityState.SYNC_PENDING) {
                OutlinedButton(onClick = onSyncNow) { Text("Sync") }
            }
            OutlinedButton(onClick = onRefresh) { Text("Refresh") }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    if (state.conflictItems.isNotEmpty()) {
        Surface(
            color = Color(0xFFFEE2E2),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    "Sync Conflict Needs Review (${state.conflictItems.size})",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF991B1B)
                )
                state.conflictItems.firstOrNull()?.conflictReason?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF7F1D1D))
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(assignments, key = { it.id }) { item ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(item) },
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Delivery #${item.id.take(8)}", fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SyncConnectivityBadge(state = state.syncConnectivityState, pendingCount = 0, onSyncClick = onSyncNow)
                            VerificationBadge(status = item.status)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Destination ID: ${item.destinationId}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.EntranceHandoverScreen(
    state: DeliveryNavigationUiState,
    onSelectEntrance: (String) -> Unit,
    onSelectHandover: (String) -> Unit,
    onSelectProfile: (TravelProfile) -> Unit,
    onPreviewRoute: () -> Unit,
    onBack: () -> Unit
) {
    val dest = state.destinationDetail
    LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            dest?.let {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(it.name, fontWeight = FontWeight.Bold)
                        Text(it.address, style = MaterialTheme.typography.bodySmall)
                        val unitCue = listOfNotNull(it.buildingName, it.tower, it.floor, it.flatNumber).joinToString(" • ")
                        if (unitCue.isNotEmpty()) {
                            Text(unitCue, style = MaterialTheme.typography.bodySmall)
                        }
                        it.landmarkNotes?.let { notes ->
                            Text("Landmark: $notes", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item {
            Text("Travel Mode", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TravelProfile.entries.forEach { profile ->
                    FilterChip(
                        selected = state.selectedProfile == profile,
                        onClick = { onSelectProfile(profile) },
                        label = { Text(profile.name.replace('_', ' ')) }
                    )
                }
            }
        }

        item {
            Text("Entrances (${state.entrances.size})", fontWeight = FontWeight.SemiBold)
        }
        items(state.entrances, key = { it.id }) { entrance ->
            val selected = entrance.id == state.selectedEntranceId
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelectEntrance(entrance.id) },
                border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entrance.name, fontWeight = FontWeight.Bold)
                        Text(entrance.entranceType, style = MaterialTheme.typography.bodySmall)
                    }
                    VerificationBadge(status = entrance.verificationStatus)
                }
            }
        }

        state.handoverRecommendation?.let { rec ->
            if (rec.customerPreferenceOverridden && !rec.overrideReason.isNullOrBlank()) {
                item {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Preference Advisory", fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                            Text(rec.overrideReason, style = MaterialTheme.typography.bodySmall, color = Color(0xFF78350F))
                        }
                    }
                }
            }
        }

        item {
            val rankedCount = state.handoverRecommendation?.candidates?.size ?: state.handoverPoints.size
            Text("Handover Points ($rankedCount)", fontWeight = FontWeight.SemiBold)
        }
        val ranked = state.handoverRecommendation?.candidates.orEmpty()
        if (ranked.isNotEmpty()) {
            items(ranked, key = { it.handoverPointId }) { candidate ->
                val selected = candidate.handoverPointId == state.selectedHandoverPointId
                val isTop = candidate.handoverPointId == state.handoverRecommendation?.recommendedHandoverPointId
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onSelectHandover(candidate.handoverPointId) },
                    border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("#${candidate.rank} ${candidate.name}", fontWeight = FontWeight.Bold)
                            VerificationBadge(status = candidate.verificationStatus)
                        }
                        if (isTop) {
                            Text(
                                "Top Recommended • ${(candidate.score * 100).roundToInt()}% score",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(candidate.explanation, style = MaterialTheme.typography.bodySmall)
                        if (candidate.restrictions.isNotEmpty()) {
                            Text(
                                "Restrictions: ${candidate.restrictions.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB91C1C)
                            )
                        }
                        candidate.navigationInstructions?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        } else {
            items(state.handoverPoints, key = { it.id }) { point ->
                val selected = point.id == state.selectedHandoverPointId
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onSelectHandover(point.id) },
                    border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(point.name, fontWeight = FontWeight.Bold)
                            VerificationBadge(status = point.verificationStatus)
                        }
                        point.navigationInstructions?.let {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Back") }
        Button(onClick = onPreviewRoute, modifier = Modifier.weight(2f)) { Text("Preview Route") }
    }
}

@Composable
private fun ColumnScope.RoutePreviewScreen(
    state: DeliveryNavigationUiState,
    onSelectAlternative: (Int?) -> Unit,
    onStartNavigation: () -> Unit,
    onDownloadOffline: () -> Unit,
    onCancelDownload: () -> Unit,
    onRetryDownload: () -> Unit,
    onEvictCache: () -> Unit,
    onBack: () -> Unit
) {
    val route = state.activeRoute ?: return
    LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            val primarySelected = state.selectedAlternativeIndex == null
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelectAlternative(null) },
                border = if (primarySelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Recommended Route (${route.provider})", fontWeight = FontWeight.Bold)
                    Text("${route.distanceMeters.roundToInt()} m • ${(route.durationSeconds / 60).coerceAtLeast(1)} min")
                }
            }
        }

        items(route.alternatives, key = { it.alternativeIndex }) { alt ->
            val selected = state.selectedAlternativeIndex == alt.alternativeIndex
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelectAlternative(alt.alternativeIndex) },
                border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(alt.summary, fontWeight = FontWeight.Bold)
                    Text("${alt.distanceMeters.roundToInt()} m • ${(alt.durationSeconds / 60).coerceAtLeast(1)} min")
                }
            }
        }

        item {
            route.lastFiftyMetersGuidance?.let { Last50mGuidanceCard(it) }
        }

        item {
            OfflinePackageCard(
                state = state,
                onDownload = onDownloadOffline,
                onCancel = onCancelDownload,
                onRetry = onRetryDownload,
                onEvict = onEvictCache
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Change Target") }
        Button(onClick = onStartNavigation, modifier = Modifier.weight(2f)) { Text("Start Navigation") }
    }
}

@Composable
private fun OfflinePackageCard(
    state: DeliveryNavigationUiState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onEvict: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Offline Destination Package", fontWeight = FontWeight.Bold)
                state.offlineFreshnessStatus?.let { freshness ->
                    VerificationBadge(status = freshness.name)
                }
            }

            if (state.offlineFreshnessStatus == CacheFreshnessStatus.EXPIRED ||
                state.offlineFreshnessStatus == CacheFreshnessStatus.STALE_WARNING
            ) {
                Text(
                    "Warning: Cached bundle freshness is ${state.offlineFreshnessStatus}. Refresh while online before relying on directions.",
                    color = Color(0xFFB45309),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            state.offlineTileProgress?.let { progress ->
                Text(
                    "Map Package (${progress.regionId}): ${progress.status.name} (${progress.progressPercent}%)",
                    style = MaterialTheme.typography.bodySmall
                )
                LinearProgressIndicator(
                    progress = { (progress.progressPercent.coerceIn(0, 100)) / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            state.storageUsage?.let { usage ->
                Text(
                    "Storage: ${usage.totalMegabytes} MB " +
                        "(Tiles ${usage.mapTilesBytes / 1024} KB, Photos ${usage.photosBytes / 1024} KB, DB ${usage.databaseBytes / 1024} KB)",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            state.offlineCapabilityWarning?.let { warning ->
                Text(warning, style = MaterialTheme.typography.bodySmall, color = Color(0xFF92400E))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val downloading = state.offlineTileProgress?.status == OfflineTileDownloadStatus.DOWNLOADING
                if (downloading) {
                    OutlinedButton(onClick = onCancel) { Text("Cancel") }
                } else {
                    Button(onClick = if (state.offlineTileProgress?.status == OfflineTileDownloadStatus.FAILED) onRetry else onDownload) {
                        Text(
                            if (state.offlineTileProgress?.status == OfflineTileDownloadStatus.FAILED) {
                                "Retry Offline Download"
                            } else if (state.cachedBundle != null) {
                                "Refresh Offline Bundle"
                            } else {
                                "Download Offline Bundle"
                            }
                        )
                    }
                }
                if (state.cachedBundle != null || (state.storageUsage?.totalBytes ?: 0L) > 0L) {
                    OutlinedButton(onClick = onEvict) { Text("Evict Cache") }
                }
            }
        }
    }
}

@Composable
private fun ActiveNavigationScreen(
    state: DeliveryNavigationUiState,
    onRecalculate: () -> Unit,
    onMarkArrived: () -> Unit,
    onCompleteDelivery: () -> Unit,
    onOpenCachedPhoto: (String) -> Unit,
    onDismissCachedPhoto: () -> Unit,
    onReportIncorrectEntrance: (String) -> Unit,
    onSyncOutboxNow: () -> Unit,
    onOpenChat: () -> Unit,
    onExit: () -> Unit
) {
    val route = state.activeRoute ?: return
    val progress = state.progress
    var feedbackNote by remember { mutableStateOf("Entrance gate locked or mislabeled") }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = progress.activeStep?.instruction ?: route.instructions.firstOrNull() ?: "Follow route",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Remaining: ${progress.remainingDistanceMeters.roundToInt()} m • " +
                                "ETA: ${(progress.remainingDurationSeconds / 60).coerceAtLeast(1)} min • " +
                                "Tracking: ${if (state.trackingActive) "LIVE" else "PAUSED"}"
                        )
                        if (progress.offRouteDetected) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Off-route (${progress.offRouteDistanceMeters.roundToInt()}m) — Recalculations: ${state.recalculationCount}",
                                color = Color(0xFFB45309),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            state.offlineCapabilityWarning?.let { warning ->
                item {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = warning,
                            color = Color(0xFF92400E),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            state.lastFeedbackQueuedMessage?.let { queued ->
                item {
                    Surface(
                        color = Color(0xFFDBEAFE),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(queued, color = Color(0xFF1E40AF), style = MaterialTheme.typography.bodySmall)
                            if (state.syncConnectivityState == SyncConnectivityState.SYNC_PENDING) {
                                OutlinedButton(onClick = onSyncOutboxNow) { Text("Sync") }
                            }
                        }
                    }
                }
            }

            item {
                route.lastFiftyMetersGuidance?.let { Last50mGuidanceCard(it) }
            }

            state.cachedBundle?.let { cached ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Offline Visual & Translated Cues", fontWeight = FontWeight.Bold)
                                VerificationBadge(status = cached.freshnessStatus.name)
                            }
                            cached.visualInstructions.forEach { cue ->
                                Text("• $cue", style = MaterialTheme.typography.bodySmall)
                            }
                            cached.translatedTemplates.forEach { (key, value) ->
                                Text("$key: $value", style = MaterialTheme.typography.bodySmall, color = Color(0xFF1E3A8A))
                            }
                            if (cached.photos.isNotEmpty()) {
                                Text("Cached Reference Photos (${cached.photos.size})", fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    cached.photos.forEach { photo ->
                                        OutlinedButton(onClick = { onOpenCachedPhoto(photo.mediaId) }) {
                                            Text("View ${photo.category}")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            state.openedPhoto?.let { opened ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFECFDF5)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Cached Photo Loaded (${opened.metadata.category})", fontWeight = FontWeight.Bold)
                                OutlinedButton(onClick = onDismissCachedPhoto) { Text("Close") }
                            }
                            Text(
                                "Bytes: ${opened.bytes.size} • SHA-256 verified: ${opened.checksumVerified} • Expired: ${opened.isExpired}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            opened.metadata.caption?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Offline Entrance Issue Report", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = feedbackNote,
                            onValueChange = { feedbackNote = it },
                            label = { Text("Issue details") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { onReportIncorrectEntrance(feedbackNote) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Report Incorrect Entrance")
                        }
                    }
                }
            }

            if (progress.arrivedAtTarget) {
                item {
                    Surface(
                        color = Color(0xFFDCFCE7),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (state.deliveryCompleted) "Delivery Completed" else "Arrived within target entrance zone!",
                            color = Color(0xFF166534),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRecalculate, modifier = Modifier.weight(1f)) { Text("Recalculate") }
            OutlinedButton(onClick = onMarkArrived, modifier = Modifier.weight(1f)) { Text("Arrived at Gate") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExit, modifier = Modifier.weight(1f)) { Text("Preview") }
            OutlinedButton(onClick = onOpenChat, modifier = Modifier.weight(1f)) { Text("Chat") }
            Button(
                onClick = onCompleteDelivery,
                enabled = !state.deliveryCompleted,
                modifier = Modifier.weight(1.5f)
            ) {
                Text(if (state.deliveryCompleted) "Completed" else "Complete")
            }
        }
    }
}

@Composable
private fun DeliveryChatPanel(
    state: DeliveryNavigationUiState,
    onBack: () -> Unit,
    onDraftChange: (String, String?) -> Unit,
    onSend: () -> Unit,
    onRequestMicVoice: () -> Unit,
    onConfirmMicConsent: () -> Unit,
    onDismissMicConsent: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("WebSocket: ${state.chatWsStatus.name}", fontWeight = FontWeight.SemiBold)
            OutlinedButton(onClick = onBack) { Text("Back to Nav") }
        }

        state.chatVoiceFallbackMessage?.let { fallback ->
            Surface(
                color = Color(0xFFFEF3C7),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = fallback,
                    color = Color(0xFF92400E),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        if (state.showMicPrivacyDisclosure) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF2FF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Microphone Audio Privacy Notice", fontWeight = FontWeight.Bold)
                    Text(
                        "RECORD_AUDIO permission processes speech strictly in memory for translation. Raw audio files are never stored locally or on servers.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onConfirmMicConsent) { Text("Allow Microphone") }
                        OutlinedButton(onClick = onDismissMicConsent) { Text("Use Text Instead") }
                    }
                }
            }
        }

        if (state.chatTemplates.isNotEmpty()) {
            Text("Quick Localized Templates", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.chatTemplates.take(3).forEach { tpl ->
                    val display = tpl.renderedText ?: tpl.template
                    FilterChip(
                        selected = state.chatSelectedTemplateKey == tpl.key,
                        onClick = { onDraftChange(display, tpl.key) },
                        label = { Text(display) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.chatMessages, key = { it.id }) { msg ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (msg.senderRole == "DELIVERY_PARTNER") Color(0xFFDBEAFE) else Color(0xFFF8FAFC)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${msg.senderRole} (${msg.sourceLanguage.uppercase()})", fontWeight = FontWeight.Bold)
                            VerificationBadge(status = msg.deliveryStatus)
                        }
                        Text(msg.originalText)
                        msg.translatedText?.let { translated ->
                            Text(
                                "Translated (${msg.targetLanguage?.uppercase().orEmpty()}): $translated",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF1E3A8A)
                            )
                        } ?: if (msg.translationStatus == "FALLBACK_ORIGINAL_ONLY") {
                            Text(
                                "Translation unavailable — original text shown",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF92400E)
                            )
                        } else {
                            Unit
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.chatDraftText,
                onValueChange = { onDraftChange(it, null) },
                label = { Text("Message customer") },
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = onRequestMicVoice) { Text("Voice") }
            Button(
                onClick = onSend,
                enabled = state.chatDraftText.isNotBlank() && state.chatConversation != null
            ) {
                Text("Send")
            }
        }
    }
}

@Composable
private fun SyncConnectivityBadge(
    state: SyncConnectivityState,
    pendingCount: Int = 0,
    onSyncClick: () -> Unit = {}
) {
    val (bg, fg, label) = when (state) {
        SyncConnectivityState.ONLINE -> Triple(Color(0xFFDCFCE7), Color(0xFF166534), "ONLINE")
        SyncConnectivityState.LIMITED_CONNECTIVITY -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), "LIMITED")
        SyncConnectivityState.OFFLINE -> Triple(Color(0xFFFEE2E2), Color(0xFF991B1B), "OFFLINE")
        SyncConnectivityState.SYNC_PENDING -> Triple(
            Color(0xFFDBEAFE),
            Color(0xFF1E40AF),
            if (pendingCount > 0) "SYNC PENDING ($pendingCount)" else "SYNC PENDING"
        )
        SyncConnectivityState.SYNCED -> Triple(Color(0xFFDCFCE7), Color(0xFF166534), "SYNCED")
        SyncConnectivityState.CONFLICT_NEEDS_REVIEW -> Triple(Color(0xFFFEE2E2), Color(0xFF991B1B), "CONFLICT REVIEW")
    }
    Surface(
        color = bg,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .padding(end = 6.dp)
            .clickable { onSyncClick() }
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun Last50mGuidanceCard(guidance: LastFiftyMetersGuidance) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF2FF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("Last 50m Entrance & Handover Guidance", fontWeight = FontWeight.Bold)
            guidance.entranceName?.let {
                Text("Entrance: $it (${guidance.entranceVerificationStatus ?: "UNVERIFIED"})")
            }
            guidance.handoverPointName?.let {
                Text("Handover Spot: $it")
            }
            guidance.handoverInstructions?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            guidance.accessPathInstructions.forEach { step ->
                Text("• $step", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun VerificationBadge(status: String) {
    val bg = when (status.uppercase()) {
        "VERIFIED", "COMPLETED", "DELIVERED" -> Color(0xFFDCFCE7)
        "EN_ROUTE", "ARRIVED_AT_ENTRANCE", "ARRIVED_AT_GATE" -> Color(0xFFDBEAFE)
        "REJECTED", "CANCELLED" -> Color(0xFFFEE2E2)
        else -> Color(0xFFF3F4F6)
    }
    Surface(color = bg, shape = MaterialTheme.shapes.small) {
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
