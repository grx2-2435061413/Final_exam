# Stop the V4 Tomcat instance (four services on ports 18081-18084).
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $PSScriptRoot
$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'D:\environment' }
$tomcatHome = if ($env:CATALINA_HOME) { $env:CATALINA_HOME } else { 'D:\apache-tomcat-9.0.123-windows-x64\apache-tomcat-9.0.123' }
$base = Join-Path $root 'runtime\tomcat-v3'
$env:JAVA_HOME = $javaHome
$env:JRE_HOME = $javaHome
$env:CATALINA_HOME = $tomcatHome
$env:CATALINA_BASE = $base
& (Join-Path $tomcatHome 'bin\shutdown.bat')
