#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ ! -f app/libs/libXray.aar ]]; then
    echo "Native dependencies are missing; fetching pinned artifacts..."
    ./scripts/fetch-native-libs.sh
fi

./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug

APK="app/build/outputs/apk/debug/app-debug.apk"
test -f "$APK"
echo "Built $APK"
