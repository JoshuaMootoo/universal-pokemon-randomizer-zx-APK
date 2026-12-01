#!/usr/bin/env bash
# Compares the Android option model with the real desktop window class, control by control (Git Bash on Windows).
# Needs ROMs in testroms/ and the baseline worktree (made by tools/golden/run-baseline).
#   tools/options/run-oracle.sh [steps per ROM, default 1500] [extensions, default gb,gbc,gba,nds]
set -e
cd "$(dirname "$0")/../.."
STEPS="${1:-1500}"
EXT="${2:-gb,gbc,gba,nds}"
W=testroms/golden-work/options
B=testroms/golden-work/baseline-src/src
[ -d "$B" ] || { echo "SKIPPED: no baseline worktree, run tools/golden/run-baseline first"; exit 2; }
case "$(uname -s)" in MINGW*|MSYS*) S=';';; *) S=':';; esac
rm -rf "$W"; mkdir -p "$W/gui" "$W/model" "$W/root"
./gradlew :core:jar -q --console=plain
CORE=core/build/libs/core.jar
javac -encoding UTF-8 -nowarn -Xlint:none -cp "$CORE" -d "$W/model" \
  tools/options/oracle/uprzx/trace/TraceDriver.java tools/options/oracle/uprzx/core/options/ModelTrace.java
find "$B" -name '*.java' -not -path '*/src/launcher/*' > "$W/sources.txt"
find tools/options/oracle -name '*.java' -not -name ModelTrace.java >> "$W/sources.txt"
javac -encoding UTF-8 -nowarn -Xlint:none -d "$W/gui" @"$W/sources.txt" 2> "$W/javac.log" || { cat "$W/javac.log"; exit 1; }
[ "$(ls testroms/*.* | wc -l)" -gt 0 ] || { echo "SKIPPED: no ROMs"; exit 2; }
echo "== Android option model"
java -Xmx4g -Djava.awt.headless=true -cp "$W/model$S$CORE" uprzx.core.options.ModelTrace testroms tools/golden/profiles.tsv "$W/model.txt" "$STEPS" "$EXT" "$W/root" "$W/names.txt"
echo "== Desktop window"
java -Xmx4g -Djava.awt.headless=true -cp "$W/gui$S$B" com.dabomstew.pkrandom.newgui.GuiTrace testroms tools/golden/profiles.tsv "$W/gui.txt" "$STEPS" "$EXT" "$B" "$W/names.txt"
N=$(wc -l < "$W/gui.txt")
[ "$N" -gt 0 ] || { echo "NOTHING COMPARED"; exit 2; }
# What the real window makes of each test profile, for the on-device test. Profiles it fails to load are left out.
if [ "$EXT" = "gb,gbc,gba,nds" ]; then
  awk -F'\t' '/^restore threw/ { skip = 1; next }
    { n = index($1, " profile "); if (n && !skip) print substr($1, 1, n - 1) "\t" substr($1, n + 9) "\t" $NF; skip = 0 }' \
    "$W/gui.txt" > tools/options/expected-settings.tsv
fi
if cmp "$W/model.txt" "$W/gui.txt"; then echo "PASS: $N states identical"; else echo "FAIL: states differ"; exit 1; fi
