# Build all five WAR files. Run from any directory.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'D:\environment' }
$env:JAVA_HOME = $javaHome
$env:Path = (Join-Path $javaHome 'bin') + ';' + $env:Path

$bundledMaven = Join-Path $root 'tools\apache-maven-3.9.9\bin\mvn.cmd'
$mvn = if (Test-Path $bundledMaven) { $bundledMaven } else { 'mvn' }
$settings = Join-Path $root 'tools\maven-settings.xml'
$mvnArgs = @('-q', '-f', (Join-Path $root 'pom.xml'), 'package', '-DskipTests')
if (Test-Path $settings) {
    $mvnArgs = @('-q', '-s', $settings) + $mvnArgs
}
& $mvn @mvnArgs
if ($LASTEXITCODE -ne 0) {
    throw "Maven build failed with exit code $LASTEXITCODE"
}
Write-Output 'Build OK: passport.war, shop.war, ad.war, news.war, video.war'
