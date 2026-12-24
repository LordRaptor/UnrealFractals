# Builds the Windows app with a version number, checks that it starts, and leaves app\build\release\*.zip. The release job on
# GitHub calls this through semantic-release; see .releaserc.json.
param([Parameter(Mandatory)] [ValidatePattern('^\d+\.\d+\.\d+$')] [string] $Version)
$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot '..'

& (Join-Path $root 'gradlew.bat') -p $root :app:appZip "-PappVersion=$Version"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& (Join-Path $PSScriptRoot 'smoke-test-app.ps1') -Image
exit $LASTEXITCODE
