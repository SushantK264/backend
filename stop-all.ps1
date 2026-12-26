$root = $PSScriptRoot
$pidFile = Join-Path $root "logs\pids.json"
if (Test-Path $pidFile) {
    $entries = Get-Content $pidFile | ConvertFrom-Json
    foreach ($entry in $entries) {
        try {
            & taskkill /PID $entry.pid /T /F 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) {
                Write-Host "Stopped $($entry.name) process tree (PID $($entry.pid))"
            } else {
                Write-Host "Process $($entry.name) (PID $($entry.pid)) already stopped."
            }
        } catch {
            Write-Host "Process $($entry.name) (PID $($entry.pid)) already stopped."
        }
    }
    Remove-Item $pidFile -Force -ErrorAction SilentlyContinue
} else {
    Write-Host "No pids.json found in logs/."
}

# Fallback: ensure any orphaned listener on service ports (e.g. Vite child node.exe) is stopped
$ports = @(8761, 8080, 8081, 8082, 8083, 8084, 8085, 8086, 5173)
foreach ($p in $ports) {
    $conns = Get-NetTCPConnection -LocalPort $p -State Listen -ErrorAction SilentlyContinue
    foreach ($c in $conns) {
        if ($c.OwningProcess -gt 0) {
            & taskkill /PID $c.OwningProcess /T /F 2>$null | Out-Null
            Write-Host "Stopped remaining listener on port $p (PID $($c.OwningProcess))"
        }
    }
}
