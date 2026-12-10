$ErrorActionPreference = "Stop"

Write-Host "Checking Locator Docker Compose infrastructure..." -ForegroundColor Cyan

docker compose ps

$requiredHealthy = @(
    "locator-postgres",
    "locator-redis",
    "locator-kafka",
    "locator-kong"
)

foreach ($container in $requiredHealthy) {
    $status = docker inspect --format "{{.State.Health.Status}}" $container 2>$null
    if ($LASTEXITCODE -ne 0 -or $status -ne "healthy") {
        Write-Error "Container '$container' is not healthy (status: '$status')."
    }
    Write-Host "[OK] $container -> $status" -ForegroundColor Green
}

$minioResp = Invoke-WebRequest -Uri "http://127.0.0.1:9000/minio/health/live" -UseBasicParsing
if ($minioResp.StatusCode -ne 200) {
    Write-Error "MinIO live check failed with status $($minioResp.StatusCode)."
}
Write-Host "[OK] locator-minio -> HTTP $($minioResp.StatusCode) (/minio/health/live)" -ForegroundColor Green

$initExit = docker inspect --format "{{.State.Status}}:{{.State.ExitCode}}" locator-minio-init 2>$null
if ($initExit -ne "exited:0") {
    Write-Error "Container 'locator-minio-init' did not complete cleanly ($initExit)."
}
Write-Host "[OK] locator-minio-init -> $initExit" -ForegroundColor Green

Write-Host "Checking Kong Admin status..." -ForegroundColor Cyan
$kongStatus = Invoke-RestMethod -Uri "http://127.0.0.1:8001/status" -Method Get
Write-Host "[OK] Kong DB-less config hash=$($kongStatus.configuration_hash)" -ForegroundColor Green
