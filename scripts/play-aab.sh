#!/bin/sh
# The Play artifact: the CI-built AAB, re-signed with the private upload key.
#
# The AAB on the release page is signed with the committed test key, on purpose: that key is what
# the sideloaded APK carries, so an APK installs over the last one without an uninstall. The test
# key is public, so an AAB signed with it must never reach Play. Play App Signing wants the private
# upload key instead, and it takes the bundle from the same code.
#
# So: build and test in CI, then sign the bundle here, at the moment of the upload.
#
#   UPLOAD_KEYSTORE=... UPLOAD_STORE_PASSWORD=... UPLOAD_KEY_ALIAS=uncomplace-upload \
#     scripts/play-aab.sh app-release.aab play/uncomplace-0.9.250.aab
#
# The certificate the result carries is printed. It must be the upload key's, whose SHA-256 is
# recorded in docs/PLAY-LISTING.md.
set -eu

IN=${1:?usage: play-aab.sh <in.aab> <out.aab>}
OUT=${2:?usage: play-aab.sh <in.aab> <out.aab>}
: "${UPLOAD_KEYSTORE:?set UPLOAD_KEYSTORE to the upload keystore}"
: "${UPLOAD_STORE_PASSWORD:?set UPLOAD_STORE_PASSWORD}"
: "${UPLOAD_KEY_ALIAS:?set UPLOAD_KEY_ALIAS}"
UPLOAD_KEY_PASSWORD=${UPLOAD_KEY_PASSWORD:-$UPLOAD_STORE_PASSWORD}
JARSIGNER=${JARSIGNER:-jarsigner}
KEYTOOL=${KEYTOOL:-keytool}

[ -f "$IN" ] || { echo "no such bundle: $IN" >&2; exit 1; }
mkdir -p "$(dirname "$OUT")"

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT

# The bundle is a zip. Drop the signature the build put on it, then sign the whole thing again:
# a bundle with two signers is not something Play will take.
unzip -q "$IN" -d "$WORK/bundle"
rm -f "$WORK/bundle/META-INF"/*.SF "$WORK/bundle/META-INF"/*.RSA \
      "$WORK/bundle/META-INF"/*.DSA "$WORK/bundle/META-INF"/*.EC
( cd "$WORK/bundle" && zip -q -r -X "$WORK/unsigned.aab" . )

"$JARSIGNER" -keystore "$UPLOAD_KEYSTORE" -storepass "$UPLOAD_STORE_PASSWORD" \
  -keypass "$UPLOAD_KEY_PASSWORD" -sigalg SHA256withRSA -digestalg SHA-256 \
  "$WORK/unsigned.aab" "$UPLOAD_KEY_ALIAS"
mv "$WORK/unsigned.aab" "$OUT"

"$JARSIGNER" -verify "$OUT" > /dev/null || { echo "the signed bundle does not verify" >&2; exit 1; }
echo "signed: $OUT"
"$KEYTOOL" -printcert -jarfile "$OUT" | sed -n 's/^Owner: /owner: /p; s/^[[:space:]]*SHA256: /sha256: /p'
