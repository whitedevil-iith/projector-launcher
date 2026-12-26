#!/usr/bin/env bash
# Tests, builds and publishes the version in gradle.properties to GitHub.
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")/.."
version=$(sed -n 's/^appVersion=//p' gradle.properties)
repo=$(sed -n 's/^updateRepo=//p' gradle.properties)
tag="v$version"
[ -f signing/signing.properties ] || { echo "signing/ is missing. Restore it from your backup."; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "Commit your changes first."; exit 1; }
git rev-parse -q --verify "refs/tags/$tag" >/dev/null && { echo "$tag exists already. Raise appVersion."; exit 1; }
[ -z "$(git ls-files signing '*.jks' '*.keystore' '*.p12')" ] || { echo "A signing file is tracked by git. Stopping."; exit 1; }
# Uses the account that owns the repository, whichever one gh has active.
GH_TOKEN=$(gh auth token --user "${repo%%/*}"); export GH_TOKEN
export JAVA_HOME="${JAVA_HOME:-$HOME/Android/jdk17}"
gradle="$HOME/Android/gradle-8.13/bin/gradle"; [ -x "$gradle" ] || gradle=./gradlew
"$gradle" --console=plain -q testDebugUnitTest assembleRelease
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
"$sdk"/build-tools/34.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk 2>/dev/null | grep -q "CN=Glass Home" || { echo "Not signed with the release key."; exit 1; }
apk="app/build/glass-home-$version.apk"
cp app/build/outputs/apk/release/app-release.apk "$apk"
git -c credential.helper= -c credential.helper='!gh auth git-credential' push origin HEAD
gh release create "$tag" "$apk" --repo "$repo" --target "$(git rev-parse HEAD)" --title "Glass Home $version" --generate-notes
git tag "$tag"
