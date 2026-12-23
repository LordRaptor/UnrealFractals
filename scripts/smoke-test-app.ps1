# Starts the installed app (run "gradlew :app:installDist" first), waits for its window and closes it again.
# Fails if the window does not appear, or if the app reports an error or warning.
$ErrorActionPreference = 'Stop'
$bat = Join-Path $PSScriptRoot '..\app\build\install\app\bin\app.bat' | Resolve-Path
$errorLog = New-TemporaryFile
$outputLog = New-TemporaryFile

function Get-Descendant([int] $ParentId) {
    Get-CimInstance Win32_Process -Filter "ParentProcessId = $ParentId" | ForEach-Object {
        $_
        Get-Descendant $_.ProcessId
    }
}

$launcher = Start-Process $bat -PassThru -WindowStyle Hidden `
    -RedirectStandardError $errorLog -RedirectStandardOutput $outputLog
$null = $launcher.Handle # keeps the exit code available after the process ends
$window = $null
$deadline = (Get-Date).AddSeconds(30)
while (-not $window -and -not $launcher.HasExited -and (Get-Date) -lt $deadline) {
    Start-Sleep -Milliseconds 250
    $window = Get-Descendant $launcher.Id |
        ForEach-Object { Get-Process -Id $_.ProcessId -ErrorAction SilentlyContinue } |
        Where-Object { $_.MainWindowTitle -eq 'Fractal Explorer' } | Select-Object -First 1
}

$problem = $null
if (-not $window) {
    $problem = 'The Fractal Explorer window did not appear.'
} else {
    $null = $window.CloseMainWindow()
    if (-not $launcher.WaitForExit(15000)) { $problem = 'The app did not end after its window was closed.' }
    elseif ($launcher.ExitCode -ne 0) { $problem = "The app ended with exit code $($launcher.ExitCode)." }
}
if (-not $launcher.HasExited) {
    Get-Descendant $launcher.Id | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
}

$messages = Get-Content $errorLog | Where-Object { $_ -and $_ -notmatch '^Picked up ' }
Remove-Item $errorLog, $outputLog -ErrorAction SilentlyContinue
if ($messages) { $messages | Out-Host }
if (-not $problem -and $messages) { $problem = 'The app printed errors or warnings.' }
if ($problem) { Write-Host "FAILED: $problem"; exit 1 }
Write-Host 'OK: the installed app opened its window and closed cleanly.'
