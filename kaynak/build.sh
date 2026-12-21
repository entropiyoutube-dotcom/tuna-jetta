#!/bin/bash
set -e
SDK=/opt/asdk; BT=$SDK/build-tools/36.0.0; AJ=$SDK/platforms/android-28/android.jar
rm -rf out && mkdir -p out/res out/gen out/cls out/dex
$BT/aapt2 compile --dir res -o out/res/res.zip
$BT/aapt2 link -o out/base.apk -I $AJ --manifest AndroidManifest.xml -A assets --java out/gen out/res/res.zip --min-sdk-version 21 --target-sdk-version 28 --version-code 11 --version-name 0.4.4 -0 ttf
javac -nowarn --release 8 -encoding UTF-8 -cp $AJ -d out/cls $(find src out/gen -name '*.java') 2>&1 | grep -v "bootstrap\|source value 8\|target value 8\|To suppress" || true
ls out/cls/com/jetta/launcher/MainActivity.class >/dev/null
$BT/d8 --release --min-api 21 --lib $AJ --output out/dex $(find out/cls -name '*.class')
cp out/base.apk out/unsigned.apk
(cd out/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f -p 4 out/unsigned.apk out/aligned.apk
[ -f key.jks ] || keytool -genkeypair -keystore key.jks -alias jetta -keyalg RSA -keysize 2048 -validity 10000 -storepass jetta123 -keypass jetta123 -dname "CN=Jetta Launcher" >/dev/null 2>&1
$BT/apksigner sign --ks key.jks --ks-pass pass:jetta123 --key-pass pass:jetta123 --out out/Jetta-Launcher.apk out/aligned.apk
$BT/apksigner verify --min-sdk-version 21 out/Jetta-Launcher.apk && ls -l out/Jetta-Launcher.apk
