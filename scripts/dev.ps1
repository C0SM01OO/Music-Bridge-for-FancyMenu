<#
.SYNOPSIS
Runs Gradle tasks with JDK 17 and the Windows certificate store.

.DESCRIPTION
Finds an installed JDK 17 and sets JAVA_HOME, PATH and JAVA_TOOL_OPTIONS for this one call only. Nothing is installed
and no Windows setting is changed; the previous values are restored afterwards.

JDK 17 is searched in this order: FMMB_JDK17_HOME, JAVA_HOME, the registry, common installation folders.

.EXAMPLE
.\scripts\dev.ps1 test

.EXAMPLE
.\scripts\dev.ps1 test --tests "*MusicStateTest"
#>

# No param() block on purpose: every argument, including those starting with '-', goes to Gradle unchanged.
$gradleArguments = $args

function Test-Jdk17([string]$Path) {
    if (-not $Path) { return $false }
    $release = Join-Path $Path 'release'
    if (-not (Test-Path -LiteralPath $release) -or -not (Test-Path -LiteralPath (Join-Path $Path 'bin\javac.exe'))) {
        return $false
    }
    return [bool](Select-String -LiteralPath $release -Pattern '^JAVA_VERSION="17[."]' -Quiet)
}

function Find-Jdk17 {
    if ($env:FMMB_JDK17_HOME) {
        if (Test-Jdk17 $env:FMMB_JDK17_HOME) { return $env:FMMB_JDK17_HOME }
        Write-Host "FMMB_JDK17_HOME is set, but does not point to a JDK 17: $env:FMMB_JDK17_HOME" -ForegroundColor Red
        return $null
    }

    $candidates = @($env:JAVA_HOME)
    $candidates += Get-Item 'HKLM:\SOFTWARE\Eclipse Adoptium\JDK\17*\hotspot\MSI', 'HKLM:\SOFTWARE\Microsoft\JDK\17*\hotspot\MSI' -ErrorAction SilentlyContinue |
        ForEach-Object { $_.GetValue('Path') }
    $folders = @(
        "$env:ProgramFiles\Eclipse Adoptium\jdk-17*",
        "$env:ProgramFiles\Microsoft\jdk-17*",
        "$env:ProgramFiles\Java\jdk-17*",
        "$env:ProgramFiles\Zulu\zulu-17*",
        "$env:ProgramFiles\Amazon Corretto\jdk17*",
        "$env:ProgramFiles\BellSoft\LibericaJDK-17*",
        "$env:USERPROFILE\.jdks\*17*"
    )
    $candidates += Get-Item $folders -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | ForEach-Object { $_.FullName }

    foreach ($candidate in $candidates) {
        if (Test-Jdk17 $candidate) { return $candidate }
    }
    return $null
}

if ($gradleArguments.Count -eq 0) {
    Write-Host 'Usage: .\scripts\dev.ps1 <Gradle tasks and options>'
    Write-Host 'Examples: test | build | runClient | test --tests "*MusicStateTest"'
    exit 2
}

$jdk = Find-Jdk17
if (-not $jdk) {
    Write-Host 'No JDK 17 was found. A JRE is not enough, because the project has to be compiled.' -ForegroundColor Red
    Write-Host 'If it is already installed, tell this script where, for example for this terminal only:'
    Write-Host '    $env:FMMB_JDK17_HOME = ''D:\Java\jdk-17'''
    Write-Host 'Otherwise install one first, for example from https://adoptium.net/temurin/releases/?version=17'
    Write-Host 'More options: docs\DEVELOPMENT.md'
    exit 1
}
$jdk = $jdk.TrimEnd('\')

$names = 'JAVA_HOME', 'PATH', 'JAVA_TOOL_OPTIONS'
$previous = @{}
foreach ($name in $names) { $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }

$exitCode = 1
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    $env:JAVA_HOME = $jdk
    $env:PATH = "$jdk\bin;$env:PATH"
    # Antivirus products that scan HTTPS add their certificate to Windows, not to Java. Certificates are still checked.
    if ("$env:JAVA_TOOL_OPTIONS" -notmatch 'javax\.net\.ssl\.trustStore') {
        $env:JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -Djavax.net.ssl.trustStoreType=Windows-ROOT".Trim()
    }
    Write-Host "JDK 17: $jdk"
    & .\gradlew.bat @gradleArguments
    $exitCode = $LASTEXITCODE
}
finally {
    Pop-Location
    foreach ($name in $names) { [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process') }
}
exit $exitCode
