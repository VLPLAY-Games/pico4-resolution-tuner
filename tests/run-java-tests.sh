#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
# This test requires a successful APK compilation first.
javac -cp build/classes -d build/classes tests/AdbFrameTest.java
java -cp build/classes AdbFrameTest
mkdir -p build/transaction-tests
javac -encoding UTF-8 -d build/transaction-tests \
  tests/fixtures/org/json/JSONObject.java \
  tests/fixtures/ru/local/picotuner/Shell.java \
  src/ru/local/picotuner/ResolutionSettings.java \
  tests/fixtures/ru/local/picotuner/ResolutionTest.java
java -cp build/transaction-tests ru.local.picotuner.ResolutionTest
javac -cp build/classes -d build/classes tests/StartupRetryTest.java
java -cp build/classes ru.local.picotuner.StartupRetryTest
