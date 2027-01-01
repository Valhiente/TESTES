#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
source_files=(app/src/main/java/br/com/atlaz/auto/{LiveObd,FaultObd}.java)
test_files=(tests/{LiveObd,FaultObd}SelfTest.java)
if command -v javac >/dev/null; then
    javac --release 17 -d "$classes" "${source_files[@]}" "${test_files[@]}"
else
    java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -d "$classes" "${source_files[@]}" "${test_files[@]}"
fi
java -cp "$classes" br.com.atlaz.auto.LiveObdSelfTest
java -cp "$classes" br.com.atlaz.auto.FaultObdSelfTest
