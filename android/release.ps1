# Builds with this repo as the update source and puts the APK and version.json in a new GitHub release.
# Before running: raise "code" and "name" in version.json, write "notes", commit and push.
param([Parameter(Mandatory)][string]$Repo, [string]$Tools = "$HOME\android-build")
$ErrorActionPreference = 'Stop'; $PSNativeCommandUseErrorActionPreference = $true
$gh = "$Tools\gh\bin\gh.exe"; $v = Get-Content "$PSScriptRoot\version.json" -Raw | ConvertFrom-Json
& "$PSScriptRoot\build.ps1" -Repo $Repo -Tools $Tools
& $gh release create "v$($v.name)" "$PSScriptRoot\out\durian-care.apk" "$PSScriptRoot\out\version.json" --repo $Repo --title "ดูแลทุเรียน $($v.name)" --notes $v.notes --latest
