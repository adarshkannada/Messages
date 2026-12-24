$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
Push-Location $repoRoot

try {
    $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
    $env:SIGNING_STORE_FILE = "C:\Users\freedom\sms-keeper-release.jks"
    $env:SIGNING_KEY_ALIAS = "sms-keeper"

    if (-not (Test-Path $env:SIGNING_STORE_FILE)) {
        throw "Keystore not found at $env:SIGNING_STORE_FILE"
    }

    $pw = Read-Host "Enter keystore password" -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($pw)
    try {
        $plainPw = [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }

    $env:SIGNING_STORE_PASSWORD = $plainPw
    $env:SIGNING_KEY_PASSWORD = $plainPw

    .\gradlew.bat :app:assembleFossRelease

    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    $apk = Get-ChildItem -Path "app\build\outputs\apk\foss\release" -Filter "*.apk" | Select-Object -First 1
    if ($apk) {
        Write-Host "`nSigned APK ready: $($apk.FullName)" -ForegroundColor Green
    }
} finally {
    Remove-Item Env:SIGNING_STORE_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:SIGNING_KEY_PASSWORD -ErrorAction SilentlyContinue
    Pop-Location
}
