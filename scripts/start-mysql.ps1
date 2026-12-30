# Start the project-local MySQL 8 development instance on port 3307.
# This is only for local development. Production should use an external/managed MySQL.
param(
    [int]$Port = 3307,
    [string]$MySQLHome = 'C:\Program Files\MySQL\MySQL Server 8.0'
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$data = Join-Path $root 'runtime\mysql-data'
$mysqld = Join-Path $MySQLHome 'bin\mysqld.exe'
$mysql = Join-Path $MySQLHome 'bin\mysql.exe'
$logDir = Join-Path $root 'runtime'
New-Item -ItemType Directory -Path $logDir -Force | Out-Null

function Test-Port([int]$p) {
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $client.Connect('127.0.0.1', $p)
        $client.Close()
        return $true
    } catch {
        return $false
    }
}

if (Test-Port $Port) {
    Write-Output "MySQL is already listening on $Port"
    exit 0
}
if (-not (Test-Path $mysqld)) {
    throw "mysqld not found: $mysqld"
}
if (-not (Test-Path (Join-Path $data 'mysql'))) {
    New-Item -ItemType Directory -Path $data -Force | Out-Null
    & $mysqld '--initialize-insecure' "--datadir=$data" '--console'
    if ($LASTEXITCODE -ne 0) { throw 'MySQL data initialization failed' }
}

$mysqlArgs = @(
    "--datadir=$data",
    "--port=$Port",
    '--bind-address=127.0.0.1',
    '--character-set-server=utf8mb4',
    '--collation-server=utf8mb4_0900_ai_ci',
    '--mysqlx=0',
    '--skip-log-bin',
    '--console'
)
Start-Process -FilePath $mysqld -ArgumentList $mysqlArgs -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $logDir 'mysql-console.log') `
    -RedirectStandardError (Join-Path $logDir 'mysql-error.log') | Out-Null

for ($i = 0; $i -lt 30; $i++) {
    Start-Sleep -Seconds 1
    if (Test-Port $Port) { break }
}
if (-not (Test-Port $Port)) {
    throw "MySQL did not start on port $Port; check runtime\mysql-error.log"
}

# Make sure the five schemas and app users exist. Safe to run on an existing schema.
$initSql = Join-Path $root 'database\init.sql'
if (Test-Path $initSql) {
    & $mysql '--user=root' '--host=127.0.0.1' "--port=$Port" '--default-character-set=utf8mb4' "--execute=source $($initSql.Replace('\','/'))"
}
Write-Output "MySQL started on $Port"
