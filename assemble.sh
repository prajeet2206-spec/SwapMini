#!/bin/bash
set -eu
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Set ANDROID_HOME to your SDK directory}"
BT=${BT:-$ANDROID_HOME/build-tools/35.0.0}
PLATFORM=${PLATFORM:-$ANDROID_HOME/platforms/android-35}
SRC=app/src/main
BUILD=build
mkdir -p $BUILD
rm -rf $BUILD/gen $BUILD/classes $BUILD/dex
mkdir -p $BUILD/gen $BUILD/classes $BUILD/dex
sed 's|<manifest |<manifest package="in.swapmini.prints" |' $SRC/AndroidManifest.xml >$BUILD/AndroidManifest.xml
"$BT/aapt2" compile --dir $SRC/res -o $BUILD/res.zip
"$BT/aapt2" link -o $BUILD/base.apk -I "$PLATFORM/android.jar" --min-sdk-version 28 --target-sdk-version 35 --version-code 2 --version-name 2.0 --manifest $BUILD/AndroidManifest.xml $BUILD/res.zip --java $BUILD/gen
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -bootclasspath "$PLATFORM/android.jar:$BT/core-lambda-stubs.jar" -d $BUILD/classes $(find $SRC/java $BUILD/gen -name '*.java')
"$BT/d8" --min-api 28 --lib "$PLATFORM/android.jar" --output $BUILD/dex $(find $BUILD/classes -name '*.class')
(cd $BUILD/dex && zip -q -0 ../base.apk classes*.dex)
"$BT/zipalign" -f 4 $BUILD/base.apk $BUILD/aligned.apk
if [ ! -f $BUILD/local.p12 ]; then
  keytool -genkeypair -noprompt -storetype PKCS12 -keystore $BUILD/local.p12 -keyalg RSA -keysize 3072 -validity 10000 -alias local -dname "CN=Swap Mini Local Build" -storepass changeit
fi
"$BT/apksigner" sign --ks $BUILD/local.p12 --ks-pass pass:changeit --out $BUILD/SwapMini.apk $BUILD/aligned.apk
"$BT/apksigner" verify --verbose $BUILD/SwapMini.apk
