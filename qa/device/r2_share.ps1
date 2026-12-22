$adb = "D:\SDK\platform-tools\adb.exe"
$s = "J866Z20CQ61128000087"
$ev = "docs\qa\evidence\D-v0.1.1"
$env:PYTHONIOENCODING = "utf-8"
& $adb -s $s shell input tap 457 452
Start-Sleep -Milliseconds 700
& $adb -s $s exec-out screencap -p > "$ev\37-whole-screen-selected.png"
& "qa\.ocr-venv\Scripts\python.exe" "qa\device\ocr_image.py" "$ev\37-whole-screen-selected.png" --scale 1.5 2>&1 |
    Tee-Object -FilePath "$ev\37-whole-screen-selected-ocr.txt" |
    Select-String -Pattern "共享整个屏幕|共享一个应用|整个屏幕|下一步|取消|请务必" | ForEach-Object { $_.Line }
& $adb -s $s logcat -c
& $adb -s $s shell input tap 873 585
Start-Sleep -Milliseconds 2000
& $adb -s $s shell dumpsys window 2>&1 | Select-String -Pattern "mCurrentFocus" | Select-Object -First 1 | ForEach-Object Line | Tee-Object -FilePath "$ev\37-after-start-focus.txt"
& $adb -s $s exec-out screencap -p > "$ev\37-after-start.png"
& "qa\.ocr-venv\Scripts\python.exe" "qa\device\ocr_image.py" "$ev\37-after-start.png" 2>&1 |
    Tee-Object -FilePath "$ev\37-after-start-ocr.txt" | Select-Object -First 45

