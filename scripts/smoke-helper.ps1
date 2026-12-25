<#
.SYNOPSIS
Shows what the Windows helper reads from the running players, and optionally sends one command.

.DESCRIPTION
For tests by hand with real players. Without -Action nothing is changed: the script only reads.
Build the helper first: .\scripts\dev.cmd compileHelper

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1
Lists all sessions.

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1 -App Spotify -Action next

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts\smoke-helper.ps1 -App Apple -SaveCover cover.jpg
#>
param(
    # Part of the application id, as shown in the list.
    [string]$App,
    [ValidateSet('play', 'pause', 'playPause', 'stop', 'next', 'previous', 'seek', 'fastForward', 'rewind',
        'setShuffle', 'setRepeat', 'setRate')]
    [string]$Action,
    [long]$PositionMs,
    [bool]$Shuffle,
    [ValidateSet('none', 'track', 'list')]
    [string]$Repeat = 'none',
    [double]$Rate = 1,
    [string]$SaveCover
)

$ErrorActionPreference = 'Stop'
$helper = Join-Path (Split-Path -Parent $PSScriptRoot) 'build\helper\fmmb-smtc-helper.exe'
if (-not (Test-Path -LiteralPath $helper)) {
    Write-Host 'The helper has not been built yet. Run: .\scripts\dev.cmd compileHelper' -ForegroundColor Red
    exit 1
}
if (($Action -or $SaveCover) -and -not $App) {
    Write-Host '-App is required together with -Action and -SaveCover.' -ForegroundColor Red
    exit 2
}

$utf8 = New-Object Text.UTF8Encoding $false
$start = New-Object Diagnostics.ProcessStartInfo $helper, "--parent-pid $PID"
$start.UseShellExecute = $false
$start.RedirectStandardInput = $true
$start.RedirectStandardOutput = $true
$start.StandardOutputEncoding = $utf8
$process = [Diagnostics.Process]::Start($start)
$script:lastId = 0

function Send-Request([hashtable]$Fields) {
    $script:lastId++
    $Fields.v = 1
    $Fields.id = $script:lastId
    # Written as bytes, because the text writer of PowerShell may add a byte order mark.
    $bytes = $utf8.GetBytes((ConvertTo-Json $Fields -Compress) + "`n")
    $process.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length)
    $process.StandardInput.BaseStream.Flush()
    $answer = $process.StandardOutput.ReadLineAsync()
    if (-not $answer.Wait(10000)) { throw 'The helper did not answer within 10 seconds.' }
    # ConvertFrom-Json has a length limit that a large cover exceeds.
    Add-Type -AssemblyName System.Web.Extensions
    $json = New-Object Web.Script.Serialization.JavaScriptSerializer
    $json.MaxJsonLength = 8MB
    return $json.DeserializeObject($answer.Result)
}

function Format-Time($Milliseconds) {
    if ($null -eq $Milliseconds) { return '-' }
    $time = [TimeSpan]::FromMilliseconds($Milliseconds)
    return '{0}:{1:00}' -f [Math]::Floor($time.TotalMinutes), $time.Seconds
}

function Show-Session($Session) {
    $caps = $Session['caps'].GetEnumerator() | Where-Object { $_.Value } | ForEach-Object { $_.Key }
    Write-Host ''
    Write-Host "$($Session['aumid'])$(if ($Session['isCurrent']) { '  (current)' })" -ForegroundColor Cyan
    Write-Host "  status    $($Session['status'])"
    Write-Host "  title     $($Session['title'])"
    Write-Host "  artist    $($Session['artist'])"
    Write-Host "  album     $($Session['album'])"
    Write-Host "  time      $(Format-Time $Session['positionMs']) / $(Format-Time $Session['durationMs'])"
    Write-Host "  cover     $($Session['hasThumbnail'])"
    Write-Host "  commands  $($caps -join ', ')"
}

$exitCode = 0
$consoleEncoding = [Console]::OutputEncoding
try {
    [Console]::OutputEncoding = $utf8
    $state = Send-Request @{ cmd = 'getState' }
    if (-not $state['ok']) { throw "getState failed: $($state['error']['code'])" }
    $sessions = @($state['sessions'] | Where-Object { -not $App -or $_['aumid'].ToLower().Contains($App.ToLower()) })
    if ($sessions.Count -eq 0) { Write-Host 'No matching media session.' }
    $sessions | ForEach-Object { Show-Session $_ }

    if ($Action -or $SaveCover) {
        if ($sessions.Count -ne 1) { throw "-App must match exactly one session, but it matches $($sessions.Count)." }
        $sessionId = $sessions[0]['sessionId']
    }
    if ($SaveCover) {
        $cover = Send-Request @{ cmd = 'getCover'; sessionId = $sessionId; trackKey = $sessions[0]['trackKey'] }
        if (-not $cover['ok']) { throw "getCover failed: $($cover['error']['code'])" }
        $data = [Convert]::FromBase64String($cover['dataBase64'])
        $file = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($SaveCover)
        [IO.File]::WriteAllBytes($file, $data)
        Write-Host "`nCover: $($cover['mime']), $($data.Length) bytes, saved."
    }
    if ($Action) {
        $request = @{ cmd = 'control'; sessionId = $sessionId; action = $Action }
        switch ($Action) {
            'seek' { $request.positionMs = $PositionMs }
            'setShuffle' { $request.shuffle = $Shuffle }
            'setRepeat' { $request.repeat = $Repeat }
            'setRate' { $request.rate = $Rate }
        }
        $answer = Send-Request $request
        if ($answer['ok']) {
            Write-Host "`n${Action}: accepted. State one second later:"
            Start-Sleep -Seconds 1
            (Send-Request @{ cmd = 'getState' })['sessions'] | Where-Object { $_['sessionId'] -eq $sessionId } |
                ForEach-Object { Show-Session $_ }
        }
        else {
            Write-Host "`n${Action}: $($answer['error']['code'])" -ForegroundColor Yellow
            $exitCode = 3
        }
    }
}
catch {
    Write-Host $_.Exception.Message -ForegroundColor Red
    $exitCode = 1
}
finally {
    $process.StandardInput.Close()
    if (-not $process.WaitForExit(3000)) { $process.Kill() }
    [Console]::OutputEncoding = $consoleEncoding
}
exit $exitCode
