#!/bin/sh
# The instrumented tests, on the emulator the smoke job just booted.
#
# A screenshot cannot say where the handle is or whether a gesture opened the ring. This can.
set -eu

export ANDROID_HOME="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"

./gradlew --no-daemon --no-configuration-cache --no-parallel --max-workers=2 \
    :app:connectedDebugAndroidTest
