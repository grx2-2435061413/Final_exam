# Create/refresh the local four-service Tomcat base used by the V4 scripts.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$tomcatHome = if ($env:CATALINA_HOME) { $env:CATALINA_HOME } else { 'D:\apache-tomcat-9.0.123-windows-x64\apache-tomcat-9.0.123' }
$base = Join-Path $root 'runtime\tomcat-v3'

New-Item -ItemType Directory -Path (Join-Path $base 'conf'), (Join-Path $base 'logs'), (Join-Path $base 'temp'), (Join-Path $base 'work'),
    (Join-Path $base 'webapps-shop'), (Join-Path $base 'webapps-ad'), (Join-Path $base 'webapps-news'), (Join-Path $base 'webapps-video') -Force | Out-Null

if (-not (Test-Path (Join-Path $base 'conf\web.xml'))) {
    Copy-Item -Path (Join-Path $tomcatHome 'conf\*') -Destination (Join-Path $base 'conf') -Recurse -Force
}
Copy-Item -LiteralPath (Join-Path $root 'config\tomcat-v3\server.xml') -Destination (Join-Path $base 'conf\server.xml') -Force
Write-Output "Tomcat V4 base ready: $base"
