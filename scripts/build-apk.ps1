param(
  [ValidateSet('release', 'debug')]
  [string]$BuildType = 'release',
  [switch]$NoBump
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

function Read-Version {
  $props = @{}
  foreach ($line in Get-Content (Join-Path $root 'version.properties')) {
    if ($line -match '^\s*([^#=]+?)\s*=\s*(.+?)\s*$') { $props[$Matches[1]] = $Matches[2] }
  }
  return $props
}

$version = Read-Version
$versionName = $version['versionName']
$versionCode = [int]$version['versionCode']
if (-not $versionName) { throw 'version.properties is missing versionName' }

$jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -ErrorAction SilentlyContinue |
  Sort-Object Name -Descending | Select-Object -First 1).FullName
if (-not $jdk) { throw 'JDK not found. Install Eclipse Temurin 21.' }
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
if (-not (Test-Path $sdk)) { throw "Android SDK not found at $sdk" }

$env:JAVA_HOME = $jdk
$env:ANDROID_HOME = $sdk
$env:Path = "$jdk\bin;$sdk\platform-tools;$env:Path"

if ($BuildType -eq 'release') {
  # Keep signing material out of the repository. The keystore is created once in
  # the user profile and reused so future builds can update the installed app.
  $keyDir = Join-Path $env:USERPROFILE '.android-keys'
  $keyStore = Join-Path $keyDir 'line-bubble-upload.jks'
  $credFile = Join-Path $keyDir 'line-bubble-signing.json'
  if (-not (Test-Path $keyStore)) {
    New-Item -ItemType Directory -Force -Path $keyDir | Out-Null
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $bytes = New-Object byte[] 24
    $rng.GetBytes($bytes)
    $password = [Convert]::ToBase64String($bytes)
    & "$jdk\bin\keytool.exe" -genkeypair -keystore $keyStore -storepass $password -keypass $password `
      -alias upload -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Line Bubble,O=Line Bubble,C=TW'
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed to create the release keystore' }
    @{ password = $password } | ConvertTo-Json | Set-Content -Encoding ascii $credFile
    Write-Host "Created release keystore: $keyStore" -ForegroundColor Yellow
  }
  $password = (Get-Content $credFile -Raw | ConvertFrom-Json).password
  $env:KEYSTORE_PATH = $keyStore
  $env:STORE_PASSWORD = $password
  $env:KEY_PASSWORD = $password
  $assembleTask = 'assembleRelease'
  $apkDir = 'app\build\outputs\apk\release'
}
else {
  $assembleTask = 'assembleDebug'
  $apkDir = 'app\build\outputs\apk\debug'
}

Write-Host "Building line-bubble v$versionName ($BuildType)..." -ForegroundColor Cyan
& 'C:\Program Files\Git\bin\bash.exe' -c "./gradlew $assembleTask -PappVersionName=$versionName -PappVersionCode=$versionCode --no-daemon"
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed with exit code $LASTEXITCODE" }

$apk = Get-ChildItem $apkDir -Filter '*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $apk) { throw "No APK found in $apkDir" }

$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$target = Join-Path $dist 'line-bubble.apk'
Copy-Item $apk.FullName $target -Force
$versionedTarget = Join-Path $dist "Line-bubble-$versionName.apk"
Copy-Item $apk.FullName $versionedTarget -Force
Write-Host "APK ready: $target" -ForegroundColor Green
Write-Host "Versioned APK: $versionedTarget" -ForegroundColor Green

if (-not $NoBump) {
  $nextName = ([decimal]::Parse($versionName, [Globalization.CultureInfo]::InvariantCulture) + 0.01).ToString(
    '0.00', [Globalization.CultureInfo]::InvariantCulture)
  $nextCode = $versionCode + 1
  Set-Content -Encoding ascii (Join-Path $root 'version.properties') "versionName=$nextName`nversionCode=$nextCode"
  Write-Host "Version bumped: $versionName -> $nextName (versionCode $nextCode)" -ForegroundColor Yellow
}
