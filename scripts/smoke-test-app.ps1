# Starts the app, waits for its window and closes it again. Fails if the window does not appear, or if the app reports an
# error or warning. Build the app first:
#   gradlew :app:installDist    then    scripts\smoke-test-app.ps1
#   gradlew :app:appImage       then    scripts\smoke-test-app.ps1 -Image
# The app gets an empty settings folder, so the settings of the user are neither read nor changed.
param(
    # Tests the app image instead of the installed app, and hides every installed Java from it.
    [switch] $Image,
    # Tests an app image in another folder.
    [string] $ImageFolder = (Join-Path $PSScriptRoot '..\app\build\app-image\Fractal Explorer')
)
$ErrorActionPreference = 'Stop'
if ($Image) {
    $app = Join-Path $ImageFolder 'Fractal Explorer.exe' | Resolve-Path
} else {
    $app = Join-Path $PSScriptRoot '..\app\build\install\app\bin\app.bat' | Resolve-Path
}
$errorLog = New-TemporaryFile
$outputLog = New-TemporaryFile
$appData = Join-Path ([IO.Path]::GetTempPath()) "fractal-explorer-smoke-test-$([guid]::NewGuid())"
$null = New-Item -ItemType Directory $appData

function Get-Descendant([int] $ParentId) {
    Get-CimInstance Win32_Process -Filter "ParentProcessId = $ParentId" | ForEach-Object {
        $_
        Get-Descendant $_.ProcessId
    }
}

# The app inherits the environment of this process, which is restored as soon as it runs.
$before = @{ APPDATA = $env:APPDATA; JAVA_HOME = $env:JAVA_HOME; PATH = $env:PATH }
try {
    $env:APPDATA = $appData
    if ($Image) {
        $env:JAVA_HOME = $null
        $env:PATH = ($env:PATH -split ';' | Where-Object { $_ -and -not (Test-Path (Join-Path $_ 'java.exe')) }) -join ';'
        if (Get-Command java -ErrorAction SilentlyContinue) { throw 'Java is still on the PATH.' }
    }
    $launcher = Start-Process $app -PassThru -WindowStyle Hidden `
        -RedirectStandardError $errorLog -RedirectStandardOutput $outputLog
} finally {
    foreach ($name in $before.Keys) { [Environment]::SetEnvironmentVariable($name, $before[$name]) }
}
$null = $launcher.Handle # keeps the exit code available after the process ends
$window = $null
$deadline = (Get-Date).AddSeconds(30)
while (-not $window -and -not $launcher.HasExited -and (Get-Date) -lt $deadline) {
    Start-Sleep -Milliseconds 250
    $window = @($launcher.Id) + @(Get-Descendant $launcher.Id | ForEach-Object { $_.ProcessId }) |
        ForEach-Object { Get-Process -Id $_ -ErrorAction SilentlyContinue } |
        Where-Object { $_.MainWindowTitle -eq 'Fractal Explorer' } | Select-Object -First 1
}

$problem = $null
if (-not $window) {
    $problem = 'The Fractal Explorer window did not appear.'
} else {
    $null = $window.CloseMainWindow()
    if (-not $launcher.WaitForExit(15000)) { $problem = 'The app did not end after its window was closed.' }
    elseif ($launcher.ExitCode -ne 0) { $problem = "The app ended with exit code $($launcher.ExitCode)." }
    elseif (-not (Test-Path (Join-Path $appData 'Fractal Explorer\*'))) {
        $problem = 'The app did not save its settings in the folder for this test.'
    }
}
if (-not $launcher.HasExited) {
    Get-Descendant $launcher.Id | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Stop-Process -Id $launcher.Id -Force -ErrorAction SilentlyContinue
}

$messages = Get-Content $errorLog | Where-Object { $_ -and $_ -notmatch '^Picked up ' }
Remove-Item $errorLog, $outputLog -ErrorAction SilentlyContinue
Remove-Item $appData -Recurse -ErrorAction SilentlyContinue
if ($messages) { $messages | Out-Host }
if (-not $problem -and $messages) { $problem = 'The app printed errors or warnings.' }
if ($problem) { Write-Host "FAILED: $problem"; exit 1 }
Write-Host "OK: $app opened its window and closed cleanly."
