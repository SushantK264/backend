param(
    [switch]$SkipTests = $false
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$mvn = "C:\Users\susha\.m2\wrapper\dists\apache-maven-3.9.16\0daed3be3ebd1c706f0e69e8b07c6b73f5cc4ea3dfce72a8d0ec2e849ca2ddb0\bin\mvn.cmd"
if (-not (Test-Path $mvn)) {
    $mvnCmd = Get-Command mvn -ErrorAction SilentlyContinue
    if ($mvnCmd) { $mvn = $mvnCmd.Source } else { throw "Maven not found." }
}

$services = @(
    "service-registry",
    "api-gateway",
    "auth-service",
    "master-data-service",
    "store-service",
    "production-service",
    "qa-service",
    "traceability-service"
)

foreach ($svc in $services) {
    Write-Host "=== Packaging $svc ===" -ForegroundColor Cyan
    $pom = Join-Path $root "$svc\pom.xml"
    if ($SkipTests) {
        & $mvn -f $pom -DskipTests package
    } else {
        & $mvn -f $pom package
    }
    if ($LASTEXITCODE -ne 0) {
        throw "Build failed for $svc"
    }
}

Write-Host "=== Building frontend ===" -ForegroundColor Cyan
Push-Location (Join-Path $root "frontend")
try {
    npm run build
    if ($LASTEXITCODE -ne 0) { throw "Frontend build failed" }
} finally {
    Pop-Location
}

Write-Host "All 8 services and frontend built successfully." -ForegroundColor Green
