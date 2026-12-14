param(
    [string]$GatewayBaseUrl = "http://localhost:8000"
)

$ErrorActionPreference = "Stop"

$suffix = [Guid]::NewGuid().ToString("N").Substring(0, 8)
$customerEmail = "customer.$suffix@locator.local"
$riderEmail = "rider.$suffix@locator.local"

Write-Host "1. Registering customer ($customerEmail)..." -ForegroundColor Cyan
$custAuth = Invoke-RestMethod -Method Post -Uri "$GatewayBaseUrl/api/v1/auth/register" `
    -ContentType "application/json" `
    -Body (@{
        name = "Asha Customer"
        email = $customerEmail
        password = "Password123!"
        role = "CUSTOMER"
        preferredLanguage = "hi"
    } | ConvertTo-Json)

$custHeaders = @{ Authorization = "Bearer $($custAuth.accessToken)" }

Write-Host "2. Registering delivery partner ($riderEmail)..." -ForegroundColor Cyan
$riderAuth = Invoke-RestMethod -Method Post -Uri "$GatewayBaseUrl/api/v1/auth/register" `
    -ContentType "application/json" `
    -Body (@{
        name = "Ravi Rider"
        email = $riderEmail
        password = "Password123!"
        role = "DELIVERY_PARTNER"
        preferredLanguage = "kn"
    } | ConvertTo-Json)

$riderHeaders = @{ Authorization = "Bearer $($riderAuth.accessToken)" }

$entranceId = [Guid]::NewGuid().ToString()
$handoverPointId = [Guid]::NewGuid().ToString()

Write-Host "3. Customer creates destination with preferred entrance & handover point..." -ForegroundColor Cyan
$destination = Invoke-RestMethod -Method Post -Uri "$GatewayBaseUrl/api/v1/destinations" `
    -Headers $custHeaders `
    -ContentType "application/json" `
    -Body (@{
        name = "Home - Green Residency"
        address = "42 Indiranagar 100ft Rd, Bengaluru"
        buildingName = "Green Residency"
        tower = "Tower B"
        floor = "4"
        flatNumber = "B-402"
        landmarkNotes = "Blue Gate 2 signboard beside security cabin"
        coordinate = @{ latitude = 12.9716; longitude = 77.5946; accuracyMeters = 5.0 }
        preferredEntranceId = $entranceId
        preferredHandoverPointId = $handoverPointId
    } | ConvertTo-Json)

Write-Host "   Created destination id=$($destination.id)" -ForegroundColor Green

Write-Host "4. Creating simulated delivery assignment..." -ForegroundColor Cyan
$delivery = Invoke-RestMethod -Method Post -Uri "$GatewayBaseUrl/api/v1/deliveries" `
    -Headers $custHeaders `
    -ContentType "application/json" `
    -Body (@{
        customerId = $custAuth.user.id
        deliveryPartnerId = $riderAuth.user.id
        destinationId = $destination.id
    } | ConvertTo-Json)

Write-Host "   Created delivery id=$($delivery.id) status=$($delivery.status)" -ForegroundColor Green

Write-Host "5. Delivery partner retrieves assigned deliveries..." -ForegroundColor Cyan
$riderDeliveries = Invoke-RestMethod -Method Get -Uri "$GatewayBaseUrl/api/v1/deliveries" -Headers $riderHeaders
$assigned = $riderDeliveries.items | Where-Object { $_.id -eq $delivery.id } | Select-Object -First 1
if (-not $assigned) {
    throw "Assigned delivery $($delivery.id) was not returned to delivery partner"
}
$assignedDestination = Invoke-RestMethod -Method Get -Uri "$GatewayBaseUrl/api/v1/destinations/$($assigned.destinationId)" -Headers $riderHeaders
Write-Host "   Rider retrieved delivery $($assigned.id) -> destination '$($assignedDestination.buildingName)' ($($assignedDestination.flatNumber))" -ForegroundColor Green

Write-Host "6. Delivery partner progresses status and confirms manual handover..." -ForegroundColor Cyan
$null = Invoke-RestMethod -Method Patch -Uri "$GatewayBaseUrl/api/v1/deliveries/$($delivery.id)/status" `
    -Headers $riderHeaders -ContentType "application/json" -Body (@{ status = "EN_ROUTE" } | ConvertTo-Json)
$completed = Invoke-RestMethod -Method Post -Uri "$GatewayBaseUrl/api/v1/deliveries/$($delivery.id)/complete" `
    -Headers $riderHeaders -ContentType "application/json" -Body (@{ confirmedManually = $true } | ConvertTo-Json)

Write-Host "[PASS] End-to-end flow completed! Delivery status=$($completed.status) completedAt=$($completed.completedAt)" -ForegroundColor Green
