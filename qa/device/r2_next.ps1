$adb = "D:\SDK\platform-tools\adb.exe"
$s = "J866Z20CQ61128000087"
$ev = "docs\qa\evidence\D-v0.1.1"
& $adb -s $s logcat -c
& $adb -s $s shell input tap 872 585
Start-Sleep -Milliseconds 1200
& $adb -s $s shell dumpsys window 2>&1 | Select-String -Pattern "mCurrentFocus" | Select-Object -First 1 | ForEach-Object Line | Tee-Object -FilePath "$ev\34-after-next-focus.txt"
& $adb -s $s exec-out screencap -p > "$ev\34-after-next.png"
$env:PYTHONIOENCODING = "utf-8"
& "qa\.ocr-venv\Scripts\python.exe" "qa\device\ocr_image.py" "$ev\34-after-next.png" --scale 1.5 2>&1 | Tee-Object -FilePath "$ev\34-after-next-ocr.txt"

