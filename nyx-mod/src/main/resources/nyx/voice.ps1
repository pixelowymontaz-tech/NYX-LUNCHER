# Nyx – głosowe ostrzeżenia (syntezator mowy Windows). Każda linia z wejścia: "<głośność 0-100>|<tekst w base64 UTF-8>".
param([string]$Lang = 'pl')
$ErrorActionPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Speech
$s = New-Object System.Speech.Synthesis.SpeechSynthesizer
$v = $s.GetInstalledVoices() | Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.Name -like "$Lang*" } | Select-Object -First 1
if ($v) { $s.SelectVoice($v.VoiceInfo.Name) }
$s.Rate = 1
while ($true) {
    $line = [Console]::In.ReadLine()
    if ($line -eq $null) { break }
    $p = $line.Split('|', 2)
    if ($p.Count -lt 2) { continue }
    $s.Volume = [Math]::Max(0, [Math]::Min(100, [int]$p[0]))
    $text = [System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($p[1]))
    $s.SpeakAsyncCancelAll()
    $s.SpeakAsync($text) | Out-Null
}
