#!/bin/sh
# Builds a test APK with Ubuntu packages only: openjdk-17-jdk-headless aapt dalvik-exchange apksigner zipalign
set -e
J=${JAVA_HOME:+$JAVA_HOME/bin}; [ -x "$J/javac" ] || J=$(dirname "$(readlink -f "$(command -v javac)")"); [ -x "$J/javac" ] || J=/usr/lib/jvm/java-21-openjdk-amd64/bin; A="${ANDROID_JAR:?set ANDROID_JAR to an android.jar, API 28 or newer}"; O=build-local
rm -rf $O; mkdir -p $O/classes $O/gen
sed 's/<manifest /<manifest package="app.yunoball" /' app/src/main/AndroidManifest.xml > $O/AndroidManifest.xml
cp -r app/src/main/assets $O/assets; cp catalog/sources.txt CHANGELOG.md $O/assets/
aapt package -f -m -M $O/AndroidManifest.xml -S app/src/main/res -A $O/assets -I $A -J $O/gen -F $O/u.apk --min-sdk-version 24 --target-sdk-version 34 --version-code 2410 --version-name 0.24.1 --rename-manifest-package io.github.wishissue.yunoball
$J/javac -encoding utf-8 -nowarn -source 8 -target 8 -Xlint:-options -bootclasspath $A -d $O/classes $(find app/src/main/java $O/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=24 --output=$O/classes.dex $O/classes
(cd $O && zip -q u.apk classes.dex)
zipalign -f 4 $O/u.apk $O/a.apk
[ -f test.jks ] || $J/keytool -genkeypair -keystore test.jks -storepass android -keypass android -alias t -keyalg RSA -keysize 2048 -validity 3650 -dname CN=test
apksigner sign --ks test.jks --ks-pass pass:android --out yunoball-test.apk $O/a.apk
