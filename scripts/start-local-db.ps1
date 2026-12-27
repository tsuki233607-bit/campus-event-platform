[CmdletBinding()]
param(
    [string]$MySqlHome = 'D:\MySQL\MySQL Server 8.0',
    [int]$Port = 3307,
    [switch]$Foreground
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$runtime = Join-Path $root '.runtime'
$data = Join-Path $runtime 'mysql-data'
$ini = Join-Path $runtime 'mysql-my.ini'
$errorLog = Join-Path $runtime 'mysql.err.log'
$outLog = Join-Path $runtime 'mysql.out.log'
$startErrorLog = Join-Path $runtime 'mysql.start.err.log'
$pidFile = Join-Path $runtime 'mysql.pid'
$mysqld = Join-Path $MySqlHome 'bin\mysqld.exe'
$mysql = Join-Path $MySqlHome 'bin\mysql.exe'

if (-not (Test-Path -LiteralPath $mysqld)) {
    throw "mysqld.exe was not found under '$MySqlHome'. Pass -MySqlHome with the correct MySQL installation directory."
}

function Test-DbPort {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne(300)) { return $false }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

if (Test-DbPort) {
    Write-Host "[local-db] MySQL is already listening on 127.0.0.1:$Port. No action needed."
    exit 0
}

New-Item -ItemType Directory -Force -Path $runtime | Out-Null

# The configuration is generated from the actual checkout path so the project
# remains runnable if the folder is moved. It binds to loopback only.
$logPath = $errorLog -replace '\\', '/'
@(
    '[mysqld]'
    "port=$Port"
    'bind-address=127.0.0.1'
    'mysqlx=0'
    'character-set-server=utf8mb4'
    'collation-server=utf8mb4_0900_ai_ci'
    'default-time-zone=+08:00'
    'innodb_buffer_pool_size=128M'
    'max_connections=60'
    "log-error=$logPath"
) | Set-Content -LiteralPath $ini -Encoding Ascii

$needsInit = $false
if (-not (Test-Path -LiteralPath $data)) {
    New-Item -ItemType Directory -Force -Path $data | Out-Null
    $needsInit = $true
} elseif (-not (Test-Path -LiteralPath (Join-Path $data 'mysql'))) {
    $existing = @(Get-ChildItem -LiteralPath $data -Force -ErrorAction SilentlyContinue)
    if ($existing.Count -eq 0) {
        $needsInit = $true
    } else {
        throw "The data directory exists but is not an initialized MySQL data directory: $data"
    }
}

if ($needsInit) {
    Write-Host "[local-db] First run: initializing a new local MySQL data directory..."
    & $mysqld "--defaults-file=$ini" '--initialize-insecure' "--datadir=$data"
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL initialization failed. Check $errorLog"
    }
    Write-Host '[local-db] Initialization finished.'
}

if ($Foreground) {
    Write-Host "[local-db] Running mysqld in this window on 127.0.0.1:$Port (Ctrl+C to stop)..."
    & $mysqld "--defaults-file=$ini" "--datadir=$data"
    exit $LASTEXITCODE
}

Write-Host "[local-db] Starting MySQL on 127.0.0.1:$Port ..."
$process = Start-Process -FilePath $mysqld -ArgumentList @("--defaults-file=$ini", "--datadir=$data") `
    -WorkingDirectory $runtime -WindowStyle Hidden -PassThru `
    -RedirectStandardOutput $outLog -RedirectStandardError $startErrorLog
Set-Content -LiteralPath $pidFile -Value $process.Id -Encoding Ascii

$ready = $false
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Milliseconds 250
    if (Test-DbPort) { $ready = $true; break }
    if ($process.HasExited) { break }
}

if (-not $ready) {
    Write-Host "[local-db] MySQL did not become ready. Last lines of $errorLog :"
    if (Test-Path -LiteralPath $errorLog) { Get-Content -LiteralPath $errorLog -Tail 20 }
    if (Test-Path -LiteralPath $startErrorLog) { Get-Content -LiteralPath $startErrorLog -Tail 20 }
    exit 1
}

$ensureSql = "CREATE DATABASE IF NOT EXISTS campus_event CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; CREATE DATABASE IF NOT EXISTS campus_event_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
& $mysql '--host=127.0.0.1' "--port=$Port" '--user=root' "--execute=$ensureSql"
if ($LASTEXITCODE -ne 0) {
    throw 'MySQL is running, but creating/checking the two local databases failed.'
}

Write-Host "[local-db] MySQL is ready on 127.0.0.1:$Port (PID $($process.Id))."
Write-Host '[local-db] Databases campus_event and campus_event_test are available.'
Write-Host "[local-db] Logs: $errorLog"
