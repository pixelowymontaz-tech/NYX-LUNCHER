# Nyx – odczyt aktualnie granej muzyki (Spotify i inne) przez Windows Media Session.
# Co ~0,5 s wypisuje jedną linię JSON. Polecenia (play/next/prev) czyta z pliku $args[0].
param([string]$CmdFile)
$ErrorActionPreference = 'SilentlyContinue'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, $type) {
    $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
    $t.Wait(3000) | Out-Null
    $t.Result
}
[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime] | Out-Null
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$last = $null; $props = $null; $loop = 0
while ($true) {
    $loop++
    $s = $null
    foreach ($x in $mgr.GetSessions()) { if ($x.SourceAppUserModelId -like '*Spotify*') { $s = $x } }
    if (-not $s) { $s = $mgr.GetCurrentSession() }
    if ($s -and (Test-Path $CmdFile)) {
        $c = (Get-Content $CmdFile -Raw).Trim()
        Remove-Item $CmdFile -Force
        $props = $null
        switch ($c) {
            'toggle' { Await ($s.TryTogglePlayPauseAsync()) ([bool]) | Out-Null }
            'next' { Await ($s.TrySkipNextAsync()) ([bool]) | Out-Null }
            'prev' { Await ($s.TrySkipPreviousAsync()) ([bool]) | Out-Null }
        }
    }
    if (-not $s) {
        [Console]::Out.WriteLine('{"active":false}')
        $props = $null
        [Console]::Out.Flush()
        Start-Sleep -Milliseconds 1500
        continue
    } else {
        $pb = $s.GetPlaybackInfo()
        $tl = $s.GetTimelineProperties()
        # tytuł/wykonawca tylko gdy utwór mógł się zmienić (inna długość / sesja) albo co ~3 s – mniej pracy w tle
        $sig = "$($s.SourceAppUserModelId)|$($tl.EndTime.Ticks)|$($tl.StartTime.Ticks)"
        if (-not $props -or $sig -ne $last -or $loop % 6 -eq 0) {
            $props = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
            $last = $sig
        }
        $p = $props
        $pos = $tl.Position.TotalSeconds
        if ($pb.PlaybackStatus -eq 4) { $pos += ([DateTimeOffset]::Now - $tl.LastUpdatedTime).TotalSeconds }
        $o = [ordered]@{
            active  = $true
            app     = $s.SourceAppUserModelId
            title   = $p.Title
            artist  = $p.Artist
            playing = ($pb.PlaybackStatus -eq 4)
            pos     = [Math]::Round([Math]::Max(0, $pos), 1)
            dur     = [Math]::Round($tl.EndTime.TotalSeconds, 1)
        }
        [Console]::Out.WriteLine(($o | ConvertTo-Json -Compress))
    }
    [Console]::Out.Flush()
    Start-Sleep -Milliseconds 500
}
