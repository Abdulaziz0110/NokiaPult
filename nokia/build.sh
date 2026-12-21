#!/bin/sh
# NokiaPult MIDlet build: javac (stub CLDC/MIDP) -> ProGuard (-microedition preverify) -> JAR + JAD
# Talab: JDK 8+ (javac, jar), ProGuard 7.x (PROGUARD_JAR o'zgaruvchisi)
set -e
cd "$(dirname "$0")"
PROGUARD_JAR="${PROGUARD_JAR:-../../tools/proguard-7.6.1/lib/proguard.jar}"
VER="1.3.1"
PULT_URL="${PULT_URL:-graceful-fragment-deeply.ngrok-free.dev}"
B=build
rm -rf "$B" dist
mkdir -p "$B/stubs" "$B/classes" "$B/jar" dist

echo "[1/5] CLDC 1.1 / MIDP 2.0 stub API"
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$B/stubs" -extdirs "" -d "$B/stubs" $(find stubs -name '*.java')
(cd "$B/stubs" && jar cf ../stubs.jar .)

echo "[2/5] javac (faqat stub API ga qarshi)"
javac -Xlint:-options -source 8 -target 8 -g:none -bootclasspath "$B/stubs.jar" -extdirs "" -d "$B/classes" $(find src -name '*.java')

echo "[3/5] ProGuard: preverify (StackMap) + class v1.3"
(cd "$B/classes" && jar cf ../raw.jar .)
java -jar "$PROGUARD_JAR" \
  -injars "$B/raw.jar" -outjars "$B/pg.jar" -libraryjars "$B/stubs.jar" \
  -microedition -target 1.3 -dontoptimize -dontobfuscate -dontshrink -dontnote \
  -keep 'public class * extends javax.microedition.midlet.MIDlet'

echo "[4/5] JAR"
(cd "$B/jar" && jar xf ../pg.jar && rm -rf META-INF)
cp res/*.png "$B/jar/"
cat > "$B/MANIFEST.MF" <<EOF
Manifest-Version: 1.0
MIDlet-1: NokiaPult, /icon.png, uz.pult.PultMIDlet
MIDlet-Name: NokiaPult
MIDlet-Vendor: NokiaPult
MIDlet-Version: $VER
MIDlet-Icon: /icon.png
Pult-Url: $PULT_URL
MicroEdition-Configuration: CLDC-1.1
MicroEdition-Profile: MIDP-2.0
EOF
(cd "$B/jar" && jar cfm ../../dist/NokiaPult.jar ../MANIFEST.MF .)

echo "[5/5] JAD"
SIZE=$(wc -c < dist/NokiaPult.jar | tr -d ' ')
cat > dist/NokiaPult.jad <<EOF
MIDlet-1: NokiaPult, /icon.png, uz.pult.PultMIDlet
MIDlet-Jar-Size: $SIZE
MIDlet-Jar-URL: NokiaPult.jar
MIDlet-Name: NokiaPult
MIDlet-Vendor: NokiaPult
MIDlet-Version: $VER
MIDlet-Icon: /icon.png
Pult-Url: $PULT_URL
MicroEdition-Configuration: CLDC-1.1
MicroEdition-Profile: MIDP-2.0
EOF
ls -la dist
