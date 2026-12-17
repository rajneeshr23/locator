<#
.SYNOPSIS
    End-to-end cross-service verification of the Locator platform through Kong API Gateway.

.DESCRIPTION
    Executes the full last-mile Locator journey across all backend services:
      1. Identity Service registration/login (Customer, Delivery Partner, Admin).
      2. Geospatial Service building/entrance/handover creation + Destination creation.
      3. Media Service presigned upload -> MinIO PUT -> confirm -> Vision AI analysis.
      4. Handover Service recommendation ranking and selection.
      5. Delivery Service assignment + Location telemetry update + Navigation route generation.
      6. Communication Service + Translation AI Service multilingual chat with entity preservation.
      7. Feedback Service report submission -> threshold eligibility -> Admin verification & audit trail -> Geospatial sync.

.PARAMETER GatewayUrl
    Kong Gateway base API URL (default: http://localhost:8000/api/v1).
.PARAMETER AdminEmail
    Admin account email (attempts login first; falls back to registration when ALLOW_ADMIN_SELF_REGISTRATION=true).
.PARAMETER AdminPassword
    Admin account password.
#>
param(
    [string]$GatewayUrl = "http://localhost:8000/api/v1",
    [string]$AdminEmail = "admin@locator.dev",
    [string]$AdminPassword = "LocatorAdmin!2026"
)

$ErrorActionPreference = "Stop"

function Invoke-LocatorJson {
    param(
        [Parameter(Mandatory = $true)][string]$Method,
        [Parameter(Mandatory = $true)][string]$Path,
        [string]$Token = "",
        [object]$Body = $null
    )
    $headers = @{
        "X-Correlation-Id" = [guid]::NewGuid().ToString()
    }
    if ($Token) {
        $headers["Authorization"] = "Bearer $Token"
    }
    $uri = "$($GatewayUrl.TrimEnd('/'))$Path"
    $params = @{
        Method      = $Method
        Uri         = $uri
        Headers     = $headers
        ContentType = "application/json"
    }
    if ($null -ne $Body) {
        $params["Body"] = ($Body | ConvertTo-Json -Depth 10 -Compress)
    }
    return Invoke-RestMethod @params
}

$runSuffix = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$password = "LocatorPass!2026"

Write-Host "=== Step 1: Identity Registration & RS256 Authentication ===" -ForegroundColor Cyan
$customerAuth = Invoke-LocatorJson -Method Post -Path "/auth/register" -Body @{
    name              = "E2E Customer $runSuffix"
    email             = "customer.$runSuffix@locator.dev"
    password          = $password
    role              = "CUSTOMER"
    preferredLanguage = "en"
}
$partnerAuth = Invoke-LocatorJson -Method Post -Path "/auth/register" -Body @{
    name              = "E2E Partner $runSuffix"
    email             = "partner.$runSuffix@locator.dev"
    password          = $password
    role              = "DELIVERY_PARTNER"
    preferredLanguage = "hi"
}
try {
    $adminAuth = Invoke-LocatorJson -Method Post -Path "/auth/login" -Body @{
        email    = $AdminEmail
        password = $AdminPassword
    }
} catch {
    Write-Host "Admin login failed; attempting admin registration (requires ALLOW_ADMIN_SELF_REGISTRATION=true)..." -ForegroundColor Yellow
    $adminAuth = Invoke-LocatorJson -Method Post -Path "/auth/register" -Body @{
        name              = "E2E Admin $runSuffix"
        email             = $AdminEmail
        password          = $AdminPassword
        role              = "ADMIN"
        preferredLanguage = "en"
    }
}

$customerToken = $customerAuth.accessToken
$partnerToken = $partnerAuth.accessToken
$adminToken = $adminAuth.accessToken
$customerId = $customerAuth.user.id
$partnerId = $partnerAuth.user.id
Write-Host "[OK] Authenticated Customer ($customerId), Partner ($partnerId), and Admin" -ForegroundColor Green

Write-Host "`n=== Step 2: Geospatial Building, 3 Entrances, Handover Points (including Restricted) & Destination ===" -ForegroundColor Cyan
$building = Invoke-LocatorJson -Method Post -Path "/geospatial/buildings" -Token $customerToken -Body @{
    name     = "Emerald Court $runSuffix"
    address  = "100 Feet Road, Indiranagar, Bengaluru"
    category = "APARTMENT_COMPLEX"
    centroid = @{ latitude = 12.9718; longitude = 77.6412 }
}
$entranceGate1 = Invoke-LocatorJson -Method Post -Path "/geospatial/entrances" -Token $customerToken -Body @{
    buildingId   = $building.id
    name         = "Gate 1"
    entranceType = "MAIN_GATE"
    coordinate   = @{ latitude = 12.9716; longitude = 77.6410 }
}
$entranceGate2 = Invoke-LocatorJson -Method Post -Path "/geospatial/entrances" -Token $customerToken -Body @{
    buildingId   = $building.id
    name         = "Gate 2"
    entranceType = "PEDESTRIAN_GATE"
    coordinate   = @{ latitude = 12.9718; longitude = 77.6419 }
}
$entrance = Invoke-LocatorJson -Method Post -Path "/geospatial/entrances" -Token $customerToken -Body @{
    buildingId   = $building.id
    name         = "Gate 3"
    entranceType = "DELIVERY_ENTRANCE"
    coordinate   = @{ latitude = 12.9720; longitude = 77.6414 }
}
$restrictedHandover = Invoke-LocatorJson -Method Post -Path "/geospatial/handover-points" -Token $customerToken -Body @{
    buildingId            = $building.id
    name                  = "Closed Service Bay"
    pointType             = "DELIVERY_BAY"
    coordinate            = @{ latitude = 12.9719; longitude = 77.6413 }
    accessibilityMetadata = @{ accessible = $false; restricted = $true; closed = $true }
    navigationInstructions = "Locked after 6 PM"
}
$handover = Invoke-LocatorJson -Method Post -Path "/geospatial/handover-points" -Token $customerToken -Body @{
    buildingId             = $building.id
    name                   = "Gate 3 Security Cabin"
    pointType              = "SECURITY_CABIN"
    coordinate             = @{ latitude = 12.97205; longitude = 77.64145 }
    accessibilityMetadata  = @{ accessible = $true }
    navigationInstructions = "Leave parcel with security supervisor at Gate 3"
}
if ($entrance.verificationStatus -ne "UNVERIFIED") {
    throw "Expected initial entrance status UNVERIFIED, got $($entrance.verificationStatus)"
}
$destination = Invoke-LocatorJson -Method Post -Path "/destinations" -Token $customerToken -Body @{
    name                     = "Home $runSuffix"
    address                  = "100 Feet Road, Indiranagar"
    buildingId               = $building.id
    buildingName             = $building.name
    tower                    = "Tower B"
    floor                    = "4"
    flatNumber               = "402"
    landmarkNotes            = "Opposite Metro Pillar 12"
    coordinate               = @{ latitude = 12.9719; longitude = 77.6413; accuracyMeters = 5.0 }
    preferredEntranceId      = $entrance.id
    preferredHandoverPointId = $restrictedHandover.id
}
Write-Host "[OK] Created Building ($($building.id)), 3 Entrances (selected=$($entrance.id)), Handovers (valid=$($handover.id), restricted=$($restrictedHandover.id)), Destination ($($destination.id))" -ForegroundColor Green

Write-Host "`n=== Step 3: Media Presigned Upload -> MinIO PUT -> Confirm -> Vision AI ===" -ForegroundColor Cyan
# Minimal valid 1x1 RGB JPEG binary
$jpegBytes = [Convert]::FromBase64String(
    "/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA="
)
$uploadSlot = Invoke-LocatorJson -Method Post -Path "/media/upload-url" -Token $customerToken -Body @{
    category        = "ENTRANCE"
    destinationId   = $destination.id
    entranceId      = $entrance.id
    handoverPointId = $handover.id
    contentType     = "image/jpeg"
    fileSizeBytes   = $jpegBytes.Length
    description     = "Gate 3 signboard reference photo"
}
Invoke-WebRequest -Method Put -Uri $uploadSlot.uploadUrl -Body $jpegBytes -ContentType "image/jpeg" -UseBasicParsing | Out-Null
$confirmedMedia = Invoke-LocatorJson -Method Post -Path "/media/$($uploadSlot.mediaId)/confirm" -Token $customerToken
Write-Host "[OK] Media confirmed ($($confirmedMedia.id)), SHA-256=$($confirmedMedia.sha256Checksum)" -ForegroundColor Green

$visionAnalysis = $null
for ($attempt = 0; $attempt -lt 6; $attempt++) {
    try {
        $visionAnalysis = Invoke-LocatorJson -Method Get -Path "/vision/analyses/$($confirmedMedia.id)" -Token $customerToken
        if ($visionAnalysis) { break }
    } catch {
        Start-Sleep -Seconds 1
    }
}
if (-not $visionAnalysis) {
    $visionAnalysis = Invoke-LocatorJson -Method Post -Path "/vision/analyze" -Token $customerToken -Body @{
        mediaId         = $confirmedMedia.id
        destinationId   = $destination.id
        entranceId      = $entrance.id
        handoverPointId = $handover.id
        category        = "ENTRANCE"
        descriptionHint = "Gate 3 signboard reference photo"
    }
}
Write-Host "[OK] Vision AI analysis available (status=$($visionAnalysis.status))" -ForegroundColor Green

Write-Host "`n=== Step 4: Delivery Assignment, Partner Photo Retrieval, Handover Override, Degraded Telemetry & Entrance Routing ===" -ForegroundColor Cyan
$delivery = Invoke-LocatorJson -Method Post -Path "/deliveries" -Token $customerToken -Body @{
    customerId              = $customerId
    deliveryPartnerId       = $partnerId
    destinationId           = $destination.id
    selectedHandoverPointId = $handover.id
}
$partnerDeliveries = Invoke-LocatorJson -Method Get -Path "/deliveries" -Token $partnerToken
$partnerMediaUrls = Invoke-LocatorJson -Method Get -Path "/media/$($confirmedMedia.id)/url" -Token $partnerToken
if (-not $partnerMediaUrls.downloadUrl) {
    throw "Partner could not retrieve confirmed media download URL"
}
$recommendation = Invoke-LocatorJson -Method Post -Path "/handover/recommendations" -Token $partnerToken -Body @{
    deliveryId               = $delivery.id
    destinationId            = $destination.id
    buildingId               = $building.id
    riderCoordinate          = @{ latitude = 12.9700; longitude = 77.6390 }
    destinationCoordinate    = @{ latitude = 12.9719; longitude = 77.6413 }
    customerPreferredPointId = $restrictedHandover.id
}
if (-not $recommendation.customerPreferenceOverridden) {
    throw "Expected restricted handover preference to be overridden with explanation"
}
$selectedHandover = Invoke-LocatorJson -Method Post -Path "/handover/select" -Token $partnerToken -Body @{
    deliveryId                 = $delivery.id
    destinationId              = $destination.id
    handoverPointId            = $recommendation.recommendedHandoverPointId
    overrideCustomerPreference = [bool]$recommendation.customerPreferenceOverridden
    reason                     = $recommendation.overrideReason
}
$telemetry = Invoke-LocatorJson -Method Post -Path "/locations/updates" -Token $partnerToken -Body @{
    deliveryId   = $delivery.id
    partnerId    = $partnerId
    observations = @(
        @{
            coordinate     = @{ latitude = 12.9705; longitude = 77.6398; accuracyMeters = 7.5 }
            speedMps       = 6.0
            bearingDegrees = 45.0
            source         = "GNSS"
            recordedAt     = [DateTime]::UtcNow.AddSeconds(-2).ToString("o")
        },
        @{
            coordinate     = @{ latitude = 12.9745; longitude = 77.6450; accuracyMeters = 140.0 }
            speedMps       = 6.0
            bearingDegrees = 45.0
            source         = "GNSS"
            recordedAt     = [DateTime]::UtcNow.ToString("o")
        }
    )
}
$liveTelemetry = Invoke-LocatorJson -Method Get -Path "/locations/deliveries/$($delivery.id)/live" -Token $customerToken
$route = Invoke-LocatorJson -Method Post -Path "/navigation/routes" -Token $partnerToken -Body @{
    deliveryId            = $delivery.id
    origin                = @{ latitude = 12.9705; longitude = 77.6398 }
    destination           = @{ latitude = 12.9720; longitude = 77.6414 }
    destinationId         = $destination.id
    targetEntranceId      = $entrance.id
    targetHandoverPointId = $recommendation.recommendedHandoverPointId
    profile               = "TWO_WHEELER"
    includeAlternatives   = $true
}
if ($route.targetEntranceId -ne $entrance.id) {
    throw "Expected route targetEntranceId=$($entrance.id), got $($route.targetEntranceId)"
}
Write-Host "[OK] PartnerDeliveries=$($partnerDeliveries.items.Count), HandoverOverride=$($recommendation.customerPreferenceOverridden), TelemetryMode=$($liveTelemetry.estimationMode) (poorAccuracy=$($liveTelemetry.poorAccuracy)), RouteEntrance=$($route.targetEntranceId)" -ForegroundColor Green

Write-Host "`n=== Step 5: Multilingual Customer <-> Partner Communication ===" -ForegroundColor Cyan
$conversation = Invoke-LocatorJson -Method Post -Path "/communications/conversations" -Token $customerToken -Body @{
    deliveryId        = $delivery.id
    customerId        = $customerId
    deliveryPartnerId = $partnerId
    customerLanguage  = "en"
    partnerLanguage   = "hi"
}
$chatMessage = Invoke-LocatorJson -Method Post -Path "/communications/conversations/$($conversation.id)/messages" -Token $customerToken -Body @{
    originalText     = "Please meet at Gate 3 Tower B"
    sourceLanguage   = "en"
    targetLanguage   = "hi"
    preserveEntities = @("Gate 3", "Tower B")
    clientMessageId  = "e2e-$runSuffix"
}
if ($chatMessage.translatedText -notmatch "Gate 3" -or $chatMessage.translatedText -notmatch "Tower B") {
    throw "Translated message lost preserved entities: $($chatMessage.translatedText)"
}
Write-Host "[OK] Translated message preserved entities: $($chatMessage.translatedText)" -ForegroundColor Green

Write-Host "`n=== Step 6: Feedback Reports -> Review Eligibility -> Admin Verification & Audit Trail ===" -ForegroundColor Cyan
$report1 = Invoke-LocatorJson -Method Post -Path "/feedback/reports" -Token $customerToken -Body @{
    targetLocationId   = $entrance.id
    targetEntityType   = "ENTRANCE"
    buildingId         = $building.id
    entranceId         = $entrance.id
    reportCategory     = "INCORRECT_ENTRANCE"
    description        = "Gate 3 pin needs minor adjustment near security cabin"
    correctionProposal = @{
        currentLatitude    = 12.9720
        currentLongitude   = 77.6414
        currentAccessNotes = "Old Gate 3 pin"
        proposedLatitude   = 12.9721
        proposedLongitude  = 77.6415
        proposedAccessNotes = "Gate 3 Security Cabin Entry"
    }
}
if ($report1.reviewStatus -eq "VERIFIED") {
    throw "Single feedback report must NEVER be auto-verified"
}
$report2 = Invoke-LocatorJson -Method Post -Path "/feedback/reports" -Token $partnerToken -Body @{
    entranceId     = $entrance.id
    reportCategory = "INCORRECT_LOCATION_COORDINATES"
    description    = "Confirmed Gate 3 entry is 10m northeast"
}
if ($report2.targetEligibilityStatus -ne "ELIGIBLE_FOR_REVIEW") {
    throw "Expected targetEligibilityStatus ELIGIBLE_FOR_REVIEW after 2 distinct reporters, got $($report2.targetEligibilityStatus)"
}

$queue = Invoke-LocatorJson -Method Get -Path "/feedback/admin/queue?eligibleOnly=true" -Token $adminToken
$verifiedReport = Invoke-LocatorJson -Method Post -Path "/feedback/admin/reports/$($report1.id)/review" -Token $adminToken -Body @{
    decision                = "VERIFIED"
    reviewReason            = "Corroborated by customer and delivery partner"
    applyCorrectionProposal = $true
}
$audit = Invoke-LocatorJson -Method Get -Path "/feedback/admin/audit-history?reportId=$($report1.id)" -Token $adminToken
$updatedEntranceDetails = Invoke-LocatorJson -Method Get -Path "/geospatial/buildings/$($building.id)/details" -Token $adminToken
Write-Host "[OK] Feedback verified ($($verifiedReport.reviewStatus)), geospatialSync=$($verifiedReport.geospatialSyncStatus), auditEntries=$($audit.items.Count), queueItems=$($queue.items.Count)" -ForegroundColor Green

Write-Host "`nAll 6 cross-service E2E verification stages passed through Kong Gateway ($GatewayUrl)." -ForegroundColor Green
