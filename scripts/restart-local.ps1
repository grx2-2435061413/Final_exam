# Redeploy built WARs to the local Tomcat base and restart Tomcat.
param(
    [int]$HttpPort = 18080,
    [int]$DbPort = 3307,
    [int]$ShutdownPort = 18005
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'D:\environment' }
$tomcatHome = if ($env:CATALINA_HOME) { $env:CATALINA_HOME } else { 'D:\apache-tomcat-9.0.123-windows-x64\apache-tomcat-9.0.123' }
$base = Join-Path $root 'runtime\tomcat-18080'

$env:JAVA_HOME = $javaHome
$env:JRE_HOME = $javaHome
$env:CATALINA_HOME = $tomcatHome
$env:CATALINA_BASE = $base
$env:GATEWAY_BASE_URL = "http://localhost:$HttpPort"
$env:DB_HOST = 'localhost'
$env:DB_PORT = "$DbPort"
$env:JAVA_OPTS = '-Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai'

if (-not (Test-Path (Join-Path $base 'conf\server.xml'))) {
    New-Item -ItemType Directory -Path (Join-Path $base 'conf'), (Join-Path $base 'webapps'), (Join-Path $base 'logs'), (Join-Path $base 'temp'), (Join-Path $base 'work') -Force | Out-Null
    Copy-Item -Path (Join-Path $tomcatHome 'conf\*') -Destination (Join-Path $base 'conf') -Recurse -Force
    $serverXml = Join-Path $base 'conf\server.xml'
    $text = Get-Content -LiteralPath $serverXml -Raw -Encoding UTF8
    $text = $text.Replace('port="8005"', ('port="' + $ShutdownPort + '"')).Replace('port="8080"', ('port="' + $HttpPort + '"'))
    Set-Content -LiteralPath $serverXml -Value $text -Encoding UTF8
}

# Ask the old instance to shut down if it is running. Ignore failures when it is not.
try { & (Join-Path $tomcatHome 'bin\shutdown.bat') 2>$null | Out-Null } catch { }
Start-Sleep -Seconds 3

$wars = @{
    'passport.war' = 'passport\target\passport.war'
    'shop.war' = 'shop\target\shop.war'
    'ad.war' = 'adhub\target\ad.war'
    'news.war' = 'news\target\news.war'
    'video.war' = 'video\target\video.war'
}
foreach ($name in $wars.Keys) {
    $source = Join-Path $root $wars[$name]
    if (-not (Test-Path $source)) { throw "Missing WAR: $source. Run scripts\build.ps1 first." }
    Copy-Item -LiteralPath $source -Destination (Join-Path $base "webapps\$name") -Force
}

# Keep this call simple and without output redirection: for interactive use the
# Tomcat window starts and this script returns after Tomcat has been launched.
& (Join-Path $tomcatHome 'bin\startup.bat')
Write-Output "Tomcat starting. Open http://localhost:$HttpPort/shop/"
