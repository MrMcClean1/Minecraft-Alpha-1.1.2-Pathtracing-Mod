$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

if (-not (Test-Path "minecraft_server.jar") -or -not (Test-Path "libraries")) {
    Write-Error "Missing minecraft_server.jar or libraries/. Fetch them first."
    exit 1
}

$jars = (Get-ChildItem -Path "libraries\*.jar" | ForEach-Object { $_.FullName }) + (Resolve-Path "minecraft_server.jar").Path
$cp = $jars -join ";"

& java `
  -Xms1G -Xmx2G `
  -XX:+UseG1GC `
  -XX:MaxGCPauseMillis=20 `
  -XX:+ParallelRefProcEnabled `
  -Dfabric.gameVersion=a0.2.1 `
  -cp $cp `
  net.fabricmc.loader.impl.launch.knot.KnotServer nogui
