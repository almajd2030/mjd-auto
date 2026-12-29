#!/bin/bash
# MJD Auto build script — no Gradle, straight aapt2 + javac + d8 + apksigner.
set -e
cd "$(dirname "$0")"
export JAVA_HOME=/workspace/sdk/jdk-11.0.33.1+1
export PATH=$JAVA_HOME/bin:$PATH
SDK=${SDK:-/workspace/sdk}
BT=$SDK/android-14
PLAT=$SDK/android-35/android.jar
OUT=build
VER_CODE=${VER_CODE:-1}
VER_NAME=${VER_NAME:-1.0}

rm -rf $OUT
mkdir -p $OUT/gen $OUT/classes $OUT/dex

echo "== aapt2 compile"
$BT/aapt2 compile --dir res -o $OUT/res.zip

echo "== aapt2 link"
$BT/aapt2 link -o $OUT/base.apk -I $PLAT --manifest AndroidManifest.xml $OUT/res.zip \
    --java $OUT/gen --min-sdk-version 23 --target-sdk-version 34 \
    --version-code $VER_CODE --version-name "$VER_NAME"

echo "== javac"
javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath $PLAT -classpath $PLAT -d $OUT/classes \
    $(find src $OUT/gen -name "*.java" | sort)

echo "== d8"
$BT/d8 --lib $PLAT --min-api 23 --output $OUT/dex $(find $OUT/classes -name "*.class" | sort)

cp $OUT/base.apk $OUT/unsigned.apk
(cd $OUT/dex && zip -q ../unsigned.apk classes.dex)

echo "== zipalign"
$BT/zipalign -f -p 4 $OUT/unsigned.apk $OUT/aligned.apk

echo "== sign"
if [ ! -f keystore.jks ]; then
  keytool -genkeypair -v -keystore keystore.jks -alias mjd -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass mjdauto2026 -keypass mjdauto2026 \
    -dname "CN=MJD Auto, O=Al Magd, L=Tanta, C=EG" >/dev/null 2>&1
fi
$BT/apksigner sign --ks keystore.jks --ks-pass pass:mjdauto2026 --key-pass pass:mjdauto2026 \
    --ks-key-alias mjd --out $OUT/mjdauto.apk $OUT/aligned.apk

echo "== verify"
$BT/apksigner verify --print-certs $OUT/mjdauto.apk | head -4
ls -lh $OUT/mjdauto.apk
