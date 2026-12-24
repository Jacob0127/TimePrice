#!/system/bin/sh
rm -f /sdcard/v042-coll-*.png
(
  for i in 01 02 03 04 05 06 07 08 09 10 11 12 13 14 15 16 17 18; do
    screencap -p /sdcard/v042-coll-$i.png
    sleep 0.2
  done
) &
bg=$!
sleep 0.8
input tap 916 499
wait $bg
ls -l /sdcard/v042-coll-*.png
