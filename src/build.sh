#!/bin/bash
# Builds build/terminal-clock.apk. Needs a JDK (11+), Python 3, Google's aapt2 and r8.jar, and a framework-res.apk from an Android phone:
#   JDK=/path/jdk R8=/path/r8.jar AAPT2=/path/aapt2 FRAMEWORK=/path/framework-res.apk ./build.sh
# The first run makes your own signing key (my.keystore). Keep it private.
set -e; cd "$(dirname "$0")"; J="$JDK/bin"; B=build; rm -rf $B; mkdir -p $B/stubs $B/classes $B/dex
"$J/javac" --release 11 -d $B/stubs $(find stubs -name '*.java')
"$J/javac" --release 11 -cp $B/stubs -d $B/classes $(find src -name '*.java')
"$J/java" -Xmx512m -cp "$R8" com.android.tools.r8.D8 --release --min-api 29 --classpath $B/stubs --output $B/dex $(find $B/classes -name '*.class')
"$AAPT2" compile --dir res -o $B/res.zip
"$AAPT2" link -I "$FRAMEWORK" --manifest AndroidManifest.xml -A assets -o $B/terminal-clock.apk $B/res.zip
python3 -I -c "import zipfile; zipfile.ZipFile('$B/terminal-clock.apk','a',zipfile.ZIP_DEFLATED).write('$B/dex/classes.dex','classes.dex')"
[ -f my.keystore ] || "$J/keytool" -genkeypair -keystore my.keystore -storepass changeit -alias k -keyalg RSA -keysize 2048 -validity 9000 -dname CN=termclock
"$J/jarsigner" -keystore my.keystore -storepass changeit -digestalg SHA-256 -sigalg SHA256withRSA $B/terminal-clock.apk k >/dev/null
"$J/jarsigner" -verify $B/terminal-clock.apk | head -2
