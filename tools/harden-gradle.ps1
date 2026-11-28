<#
  One-time Gradle supply-chain hardening (KB-08). Run from the project root on a machine
  with internet access, review the resulting diff, then commit it.

  1. Pins the Gradle 8.9 distribution checksum, fetched from services.gradle.org, and
     regenerates gradlew, gradlew.bat and gradle-wrapper.jar from Gradle itself.
  2. Writes gradle/verification-metadata.xml (SHA-256 of every plugin and library) so later
     builds fail if any downloaded artifact changes.

  Nothing here touches signing keys or keystore.properties.
#>
$ErrorActionPreference = 'Stop'
$version = '8.9'

$sum = (Invoke-WebRequest "https://services.gradle.org/distributions/gradle-$version-bin.zip.sha256" -UseBasicParsing).Content.Trim()
if ($sum -notmatch '^[0-9a-f]{64}$') { throw "Unexpected checksum format: '$sum'" }
Write-Host "Gradle $version distribution SHA-256: $sum"

.\gradlew.bat wrapper --gradle-version $version --distribution-type bin --gradle-distribution-sha256-sum $sum
if ($LASTEXITCODE -ne 0) { throw "wrapper task failed" }
# Second run lets Gradle 8.9 itself regenerate the wrapper jar and scripts.
.\gradlew.bat wrapper --gradle-version $version --distribution-type bin --gradle-distribution-sha256-sum $sum
if ($LASTEXITCODE -ne 0) { throw "wrapper task failed" }

# Trust-on-first-use: review gradle/verification-metadata.xml before committing it.
.\gradlew.bat --write-verification-metadata sha256 help testDebugUnitTest lintDebug assembleDebug
if ($LASTEXITCODE -ne 0) { throw "verification metadata generation failed" }

Write-Host "Done. Review: git diff gradle/ gradlew gradlew.bat"
