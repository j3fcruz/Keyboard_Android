<#
  Build the signed release APK and write its integrity manifest and report to .\release\.
  Run from the project root. Needs keystore.properties (see README), Python 3 and, ideally, the
  Android SDK (apksigner is found automatically and validates the signature).
  NOTE: this wrapper has not been run by its author; read it once before relying on it.
#>
param([string]$Channel = 'stable')
$ErrorActionPreference = 'Stop'
if (-not (Test-Path keystore.properties)) {
    throw 'keystore.properties not found: a signed release cannot be built. Create it first (README > Release signing).'
}
$props = @{}
Get-Content version.properties | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
    $k, $v = $_ -split '=', 2; $props[$k.Trim()] = $v.Trim()
}
.\gradlew.bat assembleRelease
if ($LASTEXITCODE -ne 0) { throw 'assembleRelease failed' }
$apk = Get-ChildItem app\build\outputs\apk\release\*.apk | Where-Object { $_.Name -notmatch 'unsigned' } | Select-Object -First 1
if (-not $apk) { throw 'No signed release APK was produced (only an unsigned one?). Check keystore.properties.' }
python tools\release\apk_integrity.py manifest --apk $apk.FullName --out release --project . --channel $Channel
if ($LASTEXITCODE -ne 0) { throw 'manifest generation failed' }
$manifest = "release\keyboard-$($props['versionName'])-$($props['versionCode']).manifest.json"
python tools\release\apk_integrity.py verify --apk $apk.FullName --manifest $manifest
if ($LASTEXITCODE -ne 0) { throw 'the APK did not verify against its own manifest' }
Copy-Item $apk.FullName release\ -Force
Write-Host "Done. Publish $manifest on the official release page, separately from the APK."
