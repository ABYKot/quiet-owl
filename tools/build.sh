#!/bin/bash
# Needs: aapt dalvik-exchange apksigner zipalign libandroid-23-java android-framework-res (Ubuntu packages) and a JDK with --release 8 support.
set -e; cd "$(dirname "$0")/.."; W=build; rm -rf $W; mkdir -p $W/{gen,st,cls}
A=/usr/lib/android-sdk/platforms/android-23/android.jar; [ -f $A ] || A=/usr/share/java/com.android.android-23.jar
Q="-nowarn -Xlint:none -source 8 -target 8 -encoding UTF-8"
F=/usr/share/android-framework-res/framework-res.apk
aapt package -f -m -J $W/gen -M AndroidManifest.xml -S res -A assets -I $F -F $W/raw.apk
javac $Q -bootclasspath $A -d $W/st $(find stubs -name '*.java')
javac $Q -bootclasspath $W/st:$A -cp libs/zxing -d $W/cls $(find core app $W/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=$W/classes.dex $W/cls libs/zxing
(cd $W && aapt add raw.apk classes.dex >/dev/null)
zipalign -f 4 $W/raw.apk $W/al.apk
[ -f signing.p12 ] || keytool -genkeypair -keystore signing.p12 -storetype PKCS12 -storepass quietstream -alias qs -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Quiet Owl"
apksigner sign --ks signing.p12 --ks-pass pass:quietstream --v2-signing-enabled true --v3-signing-enabled true --min-sdk-version 26 --out Quiet-Owl.apk $W/al.apk
apksigner verify --min-sdk-version 29 -v Quiet-Owl.apk; ls -la Quiet-Owl.apk
