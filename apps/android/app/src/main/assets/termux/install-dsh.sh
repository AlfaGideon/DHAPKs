#!/data/data/com.termux/files/usr/bin/bash
# Bootstrap a glibc Linux userspace in Termux, then install the published DSH CLI.
# Run this script in Termux on an ARM64 Android device with network access.
set -euo pipefail

if [[ "$(uname -m)" != "aarch64" && "$(uname -m)" != "arm64" ]]; then
  echo "This bootstrap currently supports ARM64 Android phones only (found: $(uname -m))." >&2
  exit 1
fi

pkg update -y
pkg install -y proot-distro curl

if ! proot-distro login debian -- /bin/true >/dev/null 2>&1; then
  proot-distro install debian
fi

proot-distro login debian -- bash -s <<'DEBIAN_SETUP'
set -euo pipefail
apt-get update
apt-get install -y ca-certificates curl xz-utils python3 make g++

node_version="v26.13.1"
archive="node-${node_version}-linux-arm64.tar.xz"
tmp_dir="$(mktemp -d)"
trap 'rm -rf "$tmp_dir"' EXIT
cd "$tmp_dir"
curl --fail --location --silent --show-error --proto '=https' --tlsv1.2 \
  "https://nodejs.org/dist/${node_version}/${archive}" -o "$archive"
curl --fail --location --silent --show-error --proto '=https' --tlsv1.2 \
  "https://nodejs.org/dist/${node_version}/SHASUMS256.txt" -o SHASUMS256.txt
grep -F "  ${archive}" SHASUMS256.txt | sha256sum --check --status
mkdir -p /usr/local/lib/node
 tar -xJf "$archive" --strip-components=1 -C /usr/local/lib/node
ln -sf /usr/local/lib/node/bin/node /usr/local/bin/node
ln -sf /usr/local/lib/node/bin/npm /usr/local/bin/npm
ln -sf /usr/local/lib/node/bin/npx /usr/local/bin/npx
node --version
npm install --global @deepseek-ai/dsh
DEBIAN_SETUP

echo
echo "DSH installed in Debian on Termux. Start it with:"
echo "  proot-distro login debian -- bash -lc 'dsh web --no-open'"
echo "Keep Termux open while using DSH Mobile. Copy the complete 'dsh web:' URL into the app."
