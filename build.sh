#!/usr/bin/env bash
# 纯命令行构建脚本（无需 Gradle / Android Studio）
# 依赖：android.jar（platform-34）、build-tools 34（aapt2/d8/zipalign/apksigner）、ecj（Java 编译器）、openssl
set -euo pipefail

BT=${BT:-/home/user/andy/sdk/bt/android-14}
JAR=${JAR:-/home/user/andy/sdk/plat/android-34/android.jar}
ECJ=${ECJ:-/home/user/andy/ecj.jar}
OUT=${OUT:-StayAwake-1.0.apk}
KS=${KS:-build/keystore.p12}
KSPASS=${KSPASS:-StayAwake2026}

cd "$(dirname "$0")"
rm -rf build/obj build/gen build/dex build/res.zip build/base.apk build/aligned.apk
mkdir -p build/obj build/gen build/dex

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml \
    -R build/res.zip --java build/gen --auto-add-overlay

java -jar "$ECJ" -source 8 -target 8 -nowarn -bootclasspath "$JAR" -cp "$JAR" \
    -d build/obj $(find src build/gen -name '*.java')

(cd build/obj && zip -qr ../all.jar .)
"$BT/d8" --release --min-api 23 --lib "$JAR" --output build/dex build/all.jar

cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

"$BT/apksigner" sign --ks "$KS" --ks-type PKCS12 --ks-key-alias stayawake \
    --ks-pass "pass:$KSPASS" --key-pass "pass:$KSPASS" --min-sdk-version 23 \
    --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
    --out "$OUT" build/aligned.apk

"$BT/apksigner" verify --print-certs "$OUT"
ls -lh "$OUT"
