<#
  Creates dist\PatronHubDevsKeyboard-v<versionName>-build<versionCode>.zip from the
  committed sources (git archive), so the zip name always matches Settings › About.
  Run from the project root:  powershell -ExecutionPolicy Bypass -File tools\package-source.ps1
#>
$ErrorActionPreference = 'Stop'
$props = @{}
Get-Content version.properties | Where-Object { $_ -match '^\s*([^#=]+?)\s*=\s*(.+?)\s*$' } |
    ForEach-Object { $props[$Matches[1]] = $Matches[2] }
$name = "PatronHubDevsKeyboard-v$($props.versionName)-build$($props.versionCode)"

if (git status --porcelain) { throw "Uncommitted changes: commit first so the zip matches a commit." }
New-Item -ItemType Directory -Force dist | Out-Null
git archive --format zip --prefix "PatronHubDevsKeyboard/" -o "dist\$name.zip" HEAD
if ($LASTEXITCODE -ne 0) { throw "git archive failed" }
$hash = (Get-FileHash "dist\$name.zip" -Algorithm SHA256).Hash.ToLower()
"$hash  $name.zip" | Set-Content "dist\$name.zip.sha256"
Write-Host "dist\$name.zip`nSHA-256 $hash"
