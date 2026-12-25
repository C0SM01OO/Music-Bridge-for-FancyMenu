<#
.SYNOPSIS
Copies the FancyMenu, Konkrete and Melody JARs needed for development into libs/.
The JARs stay local: their licenses do not allow redistribution with this project.
#>
[CmdletBinding()]
param(
    [string]$ModsDir = (Join-Path $env:APPDATA 'ModrinthApp\profiles\test\mods')
)

$ErrorActionPreference = 'Stop'
$libs = Join-Path (Split-Path -Parent $PSScriptRoot) 'libs'
$jars = [ordered]@{
    'fancymenu_forge_3.11.2_MC_1.20.1.jar'     = 'fancymenu-3.11.2.jar'
    'konkrete_forge_1.8.0_MC_1.20-1.20.1.jar'  = 'konkrete-1.8.0.jar'
    'melody_forge_1.0.3_MC_1.20.1-1.20.4.jar'  = 'melody-1.0.3.jar'
}

$missing = @($jars.Keys | Where-Object { -not (Test-Path -LiteralPath (Join-Path $ModsDir $_)) })
if ($missing.Count -gt 0) {
    throw "Missing in '$ModsDir': $($missing -join ', ')"
}

New-Item -ItemType Directory -Force -Path $libs | Out-Null
foreach ($name in $jars.Keys) {
    Copy-Item -LiteralPath (Join-Path $ModsDir $name) -Destination (Join-Path $libs $jars[$name]) -Force
    Write-Output "OK  $name -> libs\$($jars[$name])"
}
