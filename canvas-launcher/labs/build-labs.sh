#!/bin/bash
# Builds the SPD Labs add-on (labs/src) into src/main/assets/labs.dex.
#
# The add-on runs inside the official game, so it is compiled against the official game's classes:
#   GAME_CLASSES  the compiled core and SPD-classes of Shattered Pixel Dungeon (same version as the
#                 official app), separated by ':'
#   GDX_JAR       libGDX core jar, which those classes refer to
#   OFFICIAL_APK  (optional) the official release APK: the script checks that everything the add-on
#                 uses from the game is in it, since release builds drop members the game never uses
set -e
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/android-sdk}
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
ANDROID_JAR=$(ls -d "$SDK"/platforms/android-* | sort -V | tail -1)/android.jar
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/classes"

javac -nowarn --release 11 -d "$OUT/classes" -cp "$GAME_CLASSES:$GDX_JAR" $(find src -name '*.java')
(cd "$OUT/classes" && jar cf ../labs.jar .)
"$BT/d8" --release --min-api 21 --lib "$ANDROID_JAR" --classpath "$GDX_JAR" \
	$(echo "$GAME_CLASSES" | tr ':' '\n' | sed 's/^/--classpath /') \
	--output "$OUT" "$OUT/labs.jar"
mkdir -p ../src/main/assets
cp "$OUT/classes.dex" ../src/main/assets/labs.dex
echo "labs.dex: $(stat -c %s ../src/main/assets/labs.dex) bytes"

if [ -n "$OFFICIAL_APK" ]; then
	mkdir -p "$OUT/official"
	unzip -o -q "$OFFICIAL_APK" 'classes*.dex' -d "$OUT/official"
	for f in "$OUT"/official/classes*.dex; do "$BT/dexdump" "$f"; done > "$OUT/official.txt" 2>/dev/null
	"$BT/dexdump" -d "$OUT/classes.dex" > "$OUT/labs.txt" 2>/dev/null
	python3 -I check-refs.py "$OUT/labs.txt" "$OUT/official.txt"
fi
