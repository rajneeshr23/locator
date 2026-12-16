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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    onBackTo: (DeliveryNavScreen) -> Unit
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
                        }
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
                    onRefresh = onRefreshAssignments,
                    onSelect = onSelectAssignment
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
                    onBack = { onBackTo(DeliveryNavScreen.ENTRANCE_HANDOVER_SELECT) }
                )
                DeliveryNavScreen.ACTIVE_NAVIGATION -> ActiveNavigationScreen(
                    state = state,
                    onRecalculate = onRecalculate,
                    onMarkArrived = onMarkArrived,
                    onCompleteDelivery = onCompleteDelivery,
                    onExit = { onBackTo(DeliveryNavScreen.ROUTE_PREVIEW) }
                )
            }
        }
    }
}

@Composable
private fun AssignmentsScreen(
    assignments: List<DeliveryAssignment>,
    onRefresh: () -> Unit,
    onSelect: (DeliveryAssignment) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Assigned Deliveries (${assignments.size})", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = onRefresh) { Text("Refresh") }
    }
    Spacer(modifier = Modifier.height(12.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(assignments, key = { it.id }) { item ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(item) },
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Delivery #${item.id.take(8)}", fontWeight = FontWeight.Bold)
                        VerificationBadge(status = item.status)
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
    }

    Spacer(modifier = Modifier.height(8.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("Change Target") }
        Button(onClick = onStartNavigation, modifier = Modifier.weight(2f)) { Text("Start Navigation") }
    }
}

@Composable
private fun ActiveNavigationScreen(
    state: DeliveryNavigationUiState,
    onRecalculate: () -> Unit,
    onMarkArrived: () -> Unit,
    onCompleteDelivery: () -> Unit,
    onExit: () -> Unit
) {
    val route = state.activeRoute ?: return
    val progress = state.progress

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

        route.lastFiftyMetersGuidance?.let { Last50mGuidanceCard(it) }

        if (progress.arrivedAtTarget) {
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

        Spacer(modifier = Modifier.weight(1f))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRecalculate, modifier = Modifier.weight(1f)) { Text("Recalculate") }
            OutlinedButton(onClick = onMarkArrived, modifier = Modifier.weight(1f)) { Text("Arrived at Gate") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExit, modifier = Modifier.weight(1f)) { Text("Preview") }
            Button(
                onClick = onCompleteDelivery,
                enabled = !state.deliveryCompleted,
                modifier = Modifier.weight(2f)
            ) {
                Text(if (state.deliveryCompleted) "Completed" else "Complete Delivery")
            }
        }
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
        "EN_ROUTE", "ARRIVED_AT_GATE" -> Color(0xFFDBEAFE)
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
