#!/usr/bin/env bash
# Build helper: uses the JDK bundled with Android Studio when JAVA_HOME is not set. Usage: ./g.sh :app:assembleDebug
cd "$(dirname "$0")" && export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}" && ./gradlew "$@"
