# Jalankan SnapMap di emulator tanpa Android Studio.
# Pakai: .\run-android.ps1            (default Pixel_7_Pro)
#        .\run-android.ps1 Medium_Phone
param([string]$Avd = "Pixel_7_Pro")

$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$sdk\platform-tools\adb.exe"

# 1. Nyalakan emulator hanya kalau belum ada yang menyala
$running = (& $adb devices) -match "emulator-\d+\s+device"
if (-not $running) {
    Write-Host "Menyalakan emulator $Avd ..." -ForegroundColor Cyan
    Start-Process "$sdk\emulator\emulator.exe" -ArgumentList "-avd", $Avd
    & $adb wait-for-device
    while ((& $adb shell getprop sys.boot_completed 2>$null) -notmatch "1") { Start-Sleep 2 }
} else {
    Write-Host "Emulator sudah menyala." -ForegroundColor Cyan
}

# 2. Build + install
Write-Host "Build & install SnapMap ..." -ForegroundColor Cyan
& "$PSScriptRoot\gradlew.bat" installDebug
if ($LASTEXITCODE -ne 0) { Write-Host "Build gagal." -ForegroundColor Red; exit 1 }

# 3. Buka app (restart supaya versi terbaru yang tampil)
& $adb shell am force-stop com.snapmap.app
& $adb shell am start -n com.snapmap.app/.MainActivity | Out-Null
Write-Host "SnapMap terbuka di emulator." -ForegroundColor Green
