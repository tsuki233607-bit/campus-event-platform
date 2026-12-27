[CmdletBinding()]
param(
    [string]$MySqlHome = 'D:\MySQL\MySQL Server 8.0',
    [int]$Port = 3307
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$runtime = Join-Path $root '.runtime'
$mysqladmin = Join-Path $MySqlHome 'bin\mysqladmin.exe'
$pidFile = Join-Path $runtime 'mysql.pid'

if (-not (Test-Path -LiteralPath $mysqladmin)) {
    throw "mysqladmin.exe was not found under '$MySqlHome'. Pass -MySqlHome with the correct MySQL installation directory."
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

if (-not (Test-DbPort)) {
    Write-Host "[local-db] MySQL is not running on 127.0.0.1:$Port."
    if (Test-Path -LiteralPath $pidFile) { Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue }
    exit 0
}

Write-Host "[local-db] Asking MySQL on 127.0.0.1:$Port to shut down gracefully..."
& $mysqladmin '--host=127.0.0.1' "--port=$Port" '--user=root' shutdown
if ($LASTEXITCODE -ne 0) {
    Write-Warning 'mysqladmin shutdown returned a non-zero status.'
}

$stopped = $false
for ($i = 0; $i -lt 40; $i++) {
    Start-Sleep -Milliseconds 250
    if (-not (Test-DbPort)) { $stopped = $true; break }
}
if (-not $stopped) {
    Write-Error "MySQL is still listening on port $Port. Check $pidFile and stop only the project mysqld process before retrying."
    exit 1
}

if (Test-Path -LiteralPath $pidFile) { Remove-Item -LiteralPath $pidFile -Force -ErrorAction SilentlyContinue }
Write-Host '[local-db] MySQL stopped.'
