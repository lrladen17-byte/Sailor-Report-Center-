#!/bin/bash
set -euo pipefail
SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
JAR=$(ls -d "$SDK"/platforms/android-3[4-9]*/android.jar | sort -V | tail -1)
rm -rf out && mkdir -p out/res/drawable-xxxhdpi out/assets out/classes out/src
cp icon.png out/res/drawable-xxxhdpi/ic_launcher.png
cp index.html app.js out/assets/
cp MainActivity.java out/src/
CDN=https://cdnjs.cloudflare.com/ajax/libs
for u in xlsx/0.18.5/xlsx.full.min.js html2canvas/1.4.1/html2canvas.min.js jspdf/2.5.1/jspdf.umd.min.js \
         jspdf-autotable/3.5.31/jspdf.plugin.autotable.min.js html5-qrcode/2.3.8/html5-qrcode.min.js; do
  curl -fsSL --retry 5 --retry-all-errors -o "out/assets/$(basename "$u")" "$CDN/$u"
done
"$BT/aapt2" compile --dir out/res -o out/res.zip
"$BT/aapt2" link -o out/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml -A out/assets out/res.zip \
  --min-sdk-version 24 --target-sdk-version 34 --version-code "${GITHUB_RUN_NUMBER:-1}" --version-name "1.${GITHUB_RUN_NUMBER:-0}"
javac -encoding UTF-8 --release 8 -classpath "$JAR" -d out/classes out/src/MainActivity.java
"$BT/d8" --release --min-api 24 --lib "$JAR" --output out out/classes/com/sailor/reportcenter/*.class
(cd out && zip -q -j unsigned.apk classes.dex)
"$BT/zipalign" -f 4 out/unsigned.apk out/aligned.apk
"$BT/apksigner" sign --ks app-key.p12 --ks-pass pass:sailor123 --out SailorReportCenter.apk out/aligned.apk
"$BT/apksigner" verify SailorReportCenter.apk
echo "APK READY"
