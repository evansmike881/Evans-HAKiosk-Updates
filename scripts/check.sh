#!/bin/sh
# Run lint, all tests, and the build. Exit non-zero on any failure.

set -e

echo "=== Running lint ==="
./gradlew lintDebug || exit 1

echo ""
echo "=== Running unit tests ==="
./gradlew testDebugUnitTest || exit 1

echo ""
echo "=== Running debug build ==="
./gradlew assembleDebug || exit 1

echo ""
echo "=== All checks passed ==="
