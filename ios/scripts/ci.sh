#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
#
# Build both unsigned simulator apps and run their unit tests.
set -euo pipefail
cd "$(dirname "$0")/.."

python3 scripts/check-myself-strings.py
xcodegen generate --spec project.yml

destination=$(xcrun simctl list devices available --json | python3 scripts/pick-simulator.py)
echo "Destination: $destination"

for scheme in PlainphoneDev Plainphone; do
  xcodebuild test -jobs 4 \
    -project PlainphoneDev.xcodeproj \
    -scheme "$scheme" \
    -destination "$destination" \
    -derivedDataPath build/DerivedData \
    -resultBundlePath "build/$scheme.xcresult" \
    CODE_SIGNING_ALLOWED=NO \
    CODE_SIGNING_REQUIRED=NO \
    CODE_SIGN_IDENTITY="" \
    -quiet
done
