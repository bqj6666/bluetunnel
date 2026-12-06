#!/usr/bin/env bash
# 无 Gradle 构建脚本：aapt2 + javac + d8 + zipalign + apksigner
#
# 用法：
#   SDK=/path/to/sdk BUILD_TOOLS=35.0.0 PLATFORM=android-35 ./build.sh
#
# 依赖：
#   - aapt2（可用发行版自带，旧版 aapt2 需搭配较老的 android.jar 做资源链接）
#   - javac（JDK 17+）
#   - build-tools 里的 d8 / apksigner，以及 zipalign
set -euo pipefail

SDK=${SDK:?需要 SDK 路径}
BUILD_TOOLS=${BUILD_TOOLS:-35.0.0}
PLATFORM=${PLATFORM:-android-35}
BT="$SDK/build-tools/$BUILD_TOOLS"
AJ="$SDK/platforms/$PLATFORM/android.jar"

AAPT2=${AAPT2:-aapt2}
OUT=build
VERSION_CODE=${VERSION_CODE:-1}
VERSION_NAME=${VERSION_NAME:-1.0}

mkdir -p "$OUT/classes" "$OUT/dex"
[ -f keystore.jks ] || keytool -genkeypair -keystore keystore.jks -alias btpipe \
  -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=BTPipe" >/dev/null 2>&1

"$AAPT2" link --manifest AndroidManifest.xml -I "$AJ" -o "$OUT/base.apk"
javac --release 11 -cp "$AJ" -d "$OUT/classes" src/com/eta/btpipe/*.java
"$BT/d8" --lib "$AJ" --output "$OUT/dex" "$OUT"/classes/com/eta/btpipe/*.class
(cd "$OUT/dex" && zip -q -0 -X ../base.apk classes.dex)
zipalign -f 4 "$OUT/base.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks keystore.jks --ks-pass pass:android --key-pass pass:android \
  --out "btpipe-$VERSION_NAME.apk" "$OUT/aligned.apk"

echo "构建完成：btpipe-$VERSION_NAME.apk"
