# Deploy four V4 WARs to one Tomcat with four Services/ports and run it.
# Keep this terminal open while using the sites. Default ports: 18081/18082/18083/18084.
param(
    [int]$DbPort = 3307
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'D:\environment' }
$tomcatHome = if ($env:CATALINA_HOME) { $env:CATALINA_HOME } else { 'D:\apache-tomcat-9.0.123-windows-x64\apache-tomcat-9.0.123' }
$base = Join-Path $root 'runtime\tomcat-v3'

$env:JAVA_HOME = $javaHome
$env:JRE_HOME = $javaHome
$env:CATALINA_HOME = $tomcatHome
$env:CATALINA_BASE = $base
$env:JAVA_OPTS = '-Dfile.encoding=UTF-8 -Duser.timezone=Asia/Shanghai'
$env:DB_HOST = 'localhost'
$env:DB_PORT = "$DbPort"
$env:ADHUB_BASE_URL = 'http://localhost:18082'
$env:SHOP_BASE_URL = 'http://localhost:18081'
$env:NEWS_BASE_URL = 'http://localhost:18083'
$env:VIDEO_BASE_URL = 'http://localhost:18084'

& (Join-Path $PSScriptRoot 'setup-tomcat-v3.ps1') | Out-Host

# Stop an older instance if it is listening.
try { & (Join-Path $tomcatHome 'bin\shutdown.bat') 2>$null | Out-Null } catch { }
Start-Sleep -Seconds 4

$deploy = @(
    @{ AppBase = 'webapps-shop'; War = 'shop\target\shop.war'; Fallback = 'dist\shop.war' },
    @{ AppBase = 'webapps-ad'; War = 'adhub\target\ad.war'; Fallback = 'dist\ad.war' },
    @{ AppBase = 'webapps-news'; War = 'news\target\news.war'; Fallback = 'dist\news.war' },
    @{ AppBase = 'webapps-video'; War = 'video\target\video.war'; Fallback = 'dist\video.war' }
)
foreach ($item in $deploy) {
    $source = Join-Path $root $item.War
    if (-not (Test-Path $source)) { $source = Join-Path $root $item.Fallback }
    if (-not (Test-Path $source)) { throw "Missing WAR: $source. Run scripts\build.ps1 first." }
    $appBase = Join-Path $base $item.AppBase
    $old = Join-Path $appBase 'ROOT'
    if (Test-Path $old) { Remove-Item -LiteralPath $old -Recurse -Force }
    Copy-Item -LiteralPath $source -Destination (Join-Path $appBase 'ROOT.war') -Force
}

Write-Output 'Starting V4 Tomcat...'
Write-Output 'Shop   http://localhost:18081/'
Write-Output 'AdHub  http://localhost:18082/'
Write-Output 'News   http://localhost:18083/'
Write-Output 'Video  http://localhost:18084/'
& (Join-Path $tomcatHome 'bin\catalina.bat') run
