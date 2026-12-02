#!/usr/bin/env bash
#
# Checks that a release APK still carries what R8 or resource shrinking could
# remove without failing the build:
#
#   - the JSON field names of the API (the kotlinx.serialization serializers),
#     which, if lost, make every answer from the node parse as empty;
#   - the network security config, without which Android refuses cleartext
#     HTTP and the app cannot reach the node at all.
#
# Only release builds run R8, so only release builds can be wrong this way.
#
# Usage: tools/verify-apk.sh <apk>
set -euo pipefail

apk="${1:?usage: tools/verify-apk.sh <apk>}"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

unzip -oq "$apk" 'classes*.dex' -d "$work"
symbols=$(cat "$work"/classes*.dex | strings)

required=(trusted_uplink portal_until setup_connection lan_address delay_ms in_use fail_closed temperature_c)
missing=()
for name in "${required[@]}"; do
    grep -qxF -- "$name" <<<"$symbols" || missing+=("$name")
done

# Read into a variable first: `grep -q` closing the pipe early would make
# pipefail report a failure for a resource that is there.
resources=$(unzip -p "$apk" resources.arsc | strings)
if ! grep -qF network_security_config <<<"$resources"; then
    missing+=("res/xml/network_security_config.xml")
fi

if [ ${#missing[@]} -ne 0 ]; then
    echo "The release APK lost what the app needs:" >&2
    printf '    %s\n' "${missing[@]}" >&2
    exit 1
fi

echo "$(basename "$apk"): the ${#required[@]} API field names and the network security config survived R8"
