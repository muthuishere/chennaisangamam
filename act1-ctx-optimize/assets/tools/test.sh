#!/usr/bin/env bash
# Compile Gson (main + tests) with javac and run the JUnit tests, one line per test (no Maven here).
# usage: test.sh <gson-checkout>
# Left out: integration tests (need Maven/OSGi) and two tests that only pass in a Maven build
# (GsonVersionDiagnosticsTest needs the real version string, EnumWithObfuscatedTest needs ProGuard).
set -eu
WT=$(cd "${1:?checkout dir}" && pwd)
HERE=$(cd "$(dirname "$0")" && pwd)
OUT=$(mktemp -d /tmp/gsontest.XXXXXX)
BUILD_OUT="$OUT" bash "$HERE/build.sh" "$WT" >/dev/null
CP=$(jbang info classpath "$HERE/test/Deps.java" 2>/dev/null)
mkdir -p "$OUT/test" "$OUT/runner"
find "$WT/gson/src/test/java" -name '*.java' | grep -v -E 'IT\.java$|/integration/' > "$OUT/tests.txt"
javac -nowarn -proc:none -cp "$OUT/classes:$CP" -d "$OUT/test" @"$OUT/tests.txt" 2> "$OUT/testc.log" || { cat "$OUT/testc.log"; echo "TEST COMPILE FAILED"; exit 1; }
( cd "$OUT/test" && find . -name '*Test.class' ) | sed -e 's|^[.]/||' -e 's|[.]class$||' -e 's|/|.|g' \
  | grep -v -F '$' | grep -v -E 'GsonVersionDiagnosticsTest|EnumWithObfuscatedTest' > "$OUT/names.txt"
javac -nowarn -cp "$CP" -d "$OUT/runner" "$HERE/test/RunAll.java"
java -cp "$OUT/classes:$OUT/test:$OUT/runner:$CP:$WT/gson/src/test/resources" RunAll "$OUT/names.txt"
