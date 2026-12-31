#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
source_file=app/src/main/java/br/com/atlaz/auto/LiveObd.java
if command -v javac >/dev/null; then
    javac --release 17 -d "$classes" "$source_file" tests/LiveObdSelfTest.java
else
    java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -d "$classes" "$source_file" tests/LiveObdSelfTest.java
fi
java -cp "$classes" br.com.atlaz.auto.LiveObdSelfTest
