param([int]$X,[int]$Y,[int]$TimeoutSeconds=35,[string]$Name="54-after-ready-tap")
$adb = "D:\SDK\platform-tools\adb.exe"
$s = "J866Z20CQ61128000087"
$ev = "docs\qa\evidence\D-v0.1.1"
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$hit = $false
$count = 0
while ((Get-Date) -lt $deadline) {
    $count++
    $prefs = (& $adb -s $s exec-out run-as com.timeprice.app cat shared_prefs/timeprice_preferences.xml 2>$null) -join "`n"
    if (($prefs -match 'name="active_price">[0-9]') -and ($prefs -match 'name="active_minutes" value="[1-9]')) {
        $hit = $true
        Write-Output ("READY at poll " + $count + "; tapping " + $X + "," + $Y)
        & $adb -s $s shell input tap $X $Y
        break
    }
    Start-Sleep -Milliseconds 120
}
if (-not $hit) { Write-Output ("NOT_READY after polls " + $count) }
Start-Sleep -Milliseconds 700
& $adb -s $s exec-out screencap -p > "$ev\$Name.png"
$env:PYTHONIOENCODING = "utf-8"
& "qa\.ocr-venv\Scripts\python.exe" "qa\device\ocr_image.py" "$ev\$Name.png" --json-out "$ev\$Name-ocr.json" 2>&1 | Tee-Object -FilePath "$ev\$Name-ocr.txt" | Select-Object -First 24
Write-Output "PREFS_AFTER"
& $adb -s $s shell "run-as com.timeprice.app cat shared_prefs/timeprice_preferences.xml | grep -E 'display_mode|active_price|active_minutes|recognition_message|recognition_status|overlay_hidden'"

