#!/usr/bin/env bash
# 手工流水线编译：aapt2 + javac + d8 + zipalign + apksigner，零 Gradle、零第三方依赖。
# 前置：JDK 17、Android build-tools 34、platform android-34 的 android.jar。
# 默认路径指向 ~/workspace/tools，可用环境变量覆盖：
#   JAVA_HOME / BUILD_TOOLS / ANDROID_JAR / KS_PASS
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk17}"
BUILD_TOOLS="${BUILD_TOOLS:-$HOME/workspace/tools/build-tools-34}"
ANDROID_JAR="${ANDROID_JAR:-$HOME/workspace/tools/android-34/android.jar}"
KS_PASS="${KEYSTORE_PASS:-}"
if [ -z "$KS_PASS" ]; then echo "请设置环境变量 KEYSTORE_PASS（keystore 密码）后重试" >&2; exit 1; fi
export PATH="$JAVA_HOME/bin:$BUILD_TOOLS:$PATH"
export _JAVA_OPTIONS="-Xmx256m"

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "[1/6] aapt2 compile"
aapt2 compile --dir res -o build/res.zip

echo "[2/6] aapt2 link"
aapt2 link -o build/app-unsigned.apk \
  -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml \
  --java build/gen \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 14 \
  --version-name 2.9 \
  build/res.zip

echo "[3/6] javac"
find src build/gen -name '*.java' > build/sources.txt
javac -J-Xmx256m -encoding UTF-8 -source 8 -target 8 \
  -bootclasspath "$ANDROID_JAR" \
  -d build/classes @build/sources.txt

echo "[4/6] d8"
find build/classes -name '*.class' > build/classes.txt
d8 --release --min-api 26 --output build/dex @build/classes.txt
(cd build/dex && zip -q ../app-unsigned.apk classes.dex)

echo "[5/6] zipalign"
zipalign -f -p 4 build/app-unsigned.apk build/app-aligned.apk

echo "[6/6] apksigner (self-signed)"
if [ ! -f clean-hongbao.keystore ]; then
  keytool -genkeypair -v \
    -keystore clean-hongbao.keystore \
    -alias clean-hongbao \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -dname "CN=Clean Hongbao, O=Personal, C=CN"
fi
apksigner sign \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --ks clean-hongbao.keystore \
  --ks-key-alias clean-hongbao \
  --ks-pass "pass:$KS_PASS" \
  --key-pass "pass:$KS_PASS" \
  --out clean-hongbao.apk \
  build/app-aligned.apk

apksigner verify --verbose --print-certs clean-hongbao.apk
ls -lh clean-hongbao.apk
sha256sum clean-hongbao.apk
echo "BUILD OK: $(pwd)/clean-hongbao.apk"
