#!/bin/sh
# Builds a test APK with Ubuntu packages only: openjdk-17-jdk-headless aapt dalvik-exchange apksigner zipalign
set -e
J=${JAVA_HOME:+$JAVA_HOME/bin}; [ -x "$J/javac" ] || J=$(dirname "$(readlink -f "$(command -v javac)")"); [ -x "$J/javac" ] || J=/usr/lib/jvm/java-21-openjdk-amd64/bin; A="${ANDROID_JAR:?set ANDROID_JAR to an android.jar, API 28 or newer}"; O=build-local
rm -rf $O; mkdir -p $O/classes $O/gen
sed 's/<manifest /<manifest package="app.yunoball" /' app/src/main/AndroidManifest.xml > $O/AndroidManifest.xml
# VARIANT=test makes a copy that installs next to the released app, under its own name, id and key
ID=io.github.wishissue.yunoball; OUT=yunoball-test.apk; KS=test.jks; cp -r app/src/main/res $O/res
if [ "$VARIANT" = test ]; then
  ID=$ID.test; OUT=yunoball-beside.apk; KS=beside.jks
  sed -i 's|<string name="app_name">Yunoball</string>|<string name="app_name">Yunoball Test</string>|' $O/res/values/strings.xml
  sed -i 's|android:label="Yunoball Live"|android:label="Yunoball Test Live"|' $O/AndroidManifest.xml
fi
cp -r app/src/main/assets $O/assets; cp catalog/sources.txt CHANGELOG.md $O/assets/
aapt package -f -m -M $O/AndroidManifest.xml -S $O/res -A $O/assets -I $A -J $O/gen -F $O/u.apk --min-sdk-version 24 --target-sdk-version 36 --version-code 2800 --version-name 0.28.0 --rename-manifest-package $ID
$J/javac -encoding utf-8 -nowarn -source 8 -target 8 -Xlint:-options -bootclasspath $A -d $O/classes $(find app/src/main/java $O/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=24 --output=$O/classes.dex $O/classes
(cd $O && zip -q u.apk classes.dex)
zipalign -f 4 $O/u.apk $O/a.apk
[ -f $KS ] || $J/keytool -genkeypair -keystore $KS -storepass android -keypass android -alias t -keyalg RSA -keysize 2048 -validity 3650 -dname CN=test
apksigner sign --ks $KS --ks-pass pass:android --out $OUT $O/a.apk
