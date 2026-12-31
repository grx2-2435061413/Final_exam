# Start local MySQL (if needed), then run the V4 Tomcat instance in this terminal.
param(
    [switch]$SkipMySQL,
    [int]$DbPort = 3307
)
$ErrorActionPreference = 'Stop'
if (-not $SkipMySQL) {
    & (Join-Path $PSScriptRoot 'start-mysql.ps1') -Port $DbPort
}
& (Join-Path $PSScriptRoot 'restart-local.ps1') -DbPort $DbPort
