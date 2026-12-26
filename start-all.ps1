$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$logDir = Join-Path $root "logs"
New-Item -ItemType Directory -Path $logDir -Force | Out-Null

# Load .env variables into process environment
$envFile = Join-Path $root ".env"
if (Test-Path $envFile) {
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
            $parts = $line.Split("=", 2)
            [Environment]::SetEnvironmentVariable($parts[0].Trim(), $parts[1].Trim(), "Process")
        }
    }
}

$pids = @()

function Wait-HttpReady($url, $name, $timeoutSec = 60) {
    $deadline = (Get-Date).AddSeconds($timeoutSec)
    while ((Get-Date) -lt $deadline) {
        try {
            $resp = Invoke-RestMethod -Uri $url -Method Get -TimeoutSec 2
            if ($resp.status -eq "UP") {
                Write-Host "[UP] $name ($url)" -ForegroundColor Green
                return
            }
        } catch {
            Start-Sleep -Seconds 2
        }
    }
    throw "Timed out waiting for $name at $url"
}

function Start-JarService($name, $port) {
    $jar = Get-ChildItem (Join-Path $root "$name\target\*.jar") | Where-Object { $_.Name -notlike "*.original" } | Select-Object -First 1
    if (-not $jar) {
        throw "JAR not found for $name. Run .\build-all.ps1 first."
    }
    $outLog = Join-Path $logDir "$name.log"
    $errLog = Join-Path $logDir "$name.err.log"
    $proc = Start-Process -FilePath "java" -ArgumentList @("-jar", "`"$($jar.FullName)`"") `
        -WorkingDirectory $root -RedirectStandardOutput $outLog -RedirectStandardError $errLog -PassThru -WindowStyle Hidden
    Write-Host "Started $name (PID $($proc.Id), port $port)"
    return @{ name = $name; pid = $proc.Id; port = $port }
}

# 1. Start Service Registry
$pids += Start-JarService "service-registry" 8761
Wait-HttpReady "http://localhost:8761/actuator/health" "service-registry" 60

# 2. Start Auth & Master Data
$pids += Start-JarService "auth-service" 8081
$pids += Start-JarService "master-data-service" 8082
Wait-HttpReady "http://localhost:8081/actuator/health" "auth-service" 60
Wait-HttpReady "http://localhost:8082/actuator/health" "master-data-service" 60

# 3. Start Store, Production, QA, Traceability
$pids += Start-JarService "store-service" 8083
$pids += Start-JarService "production-service" 8084
$pids += Start-JarService "qa-service" 8085
$pids += Start-JarService "traceability-service" 8086
Wait-HttpReady "http://localhost:8083/actuator/health" "store-service" 60
Wait-HttpReady "http://localhost:8084/actuator/health" "production-service" 60
Wait-HttpReady "http://localhost:8085/actuator/health" "qa-service" 60
Wait-HttpReady "http://localhost:8086/actuator/health" "traceability-service" 60

# 4. Start API Gateway
$pids += Start-JarService "api-gateway" 8080
Wait-HttpReady "http://localhost:8080/actuator/health" "api-gateway" 60

# 5. Start Frontend Vite Server directly via Node API wrapper
$feOut = Join-Path $logDir "frontend.log"
$feErr = Join-Path $logDir "frontend.err.log"
$feProc = Start-Process -FilePath "node" -ArgumentList @("start-vite.mjs") `
    -WorkingDirectory (Join-Path $root "frontend") -RedirectStandardOutput $feOut -RedirectStandardError $feErr -PassThru -WindowStyle Hidden
$pids += @{ name = "frontend"; pid = $feProc.Id; port = 5173 }
Write-Host "Started frontend (PID $($feProc.Id), port 5173)" -ForegroundColor Green

$pids | ConvertTo-Json | Set-Content (Join-Path $logDir "pids.json")
Write-Host "`nSystem Ready:" -ForegroundColor Cyan
Write-Host "  Eureka Dashboard : http://localhost:8761"
Write-Host "  API Gateway      : http://localhost:8080"
Write-Host "  Web UI           : http://localhost:5173"
