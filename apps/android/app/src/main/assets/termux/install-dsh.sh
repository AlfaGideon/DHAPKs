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
apt-get install -y ca-certificates curl xz-utils python3 make g++ cmake git libcurl4-openssl-dev pkg-config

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

llama_dir="/opt/llama.cpp"
if [[ ! -x /usr/local/bin/llama-server ]]; then
  git clone --depth 1 --branch v1.1.1 https://github.com/ggml-org/llama.cpp "$llama_dir"
  cmake -S "$llama_dir" -B "$llama_dir/build" \
    -DCMAKE_BUILD_TYPE=Release \
    -DGGML_NATIVE=OFF \
    -DGGML_OPENMP=ON \
    -DLLAMA_BUILD_SERVER=ON \
    -DLLAMA_BUILD_TESTS=OFF \
    -DLLAMA_BUILD_EXAMPLES=OFF \
    -DLLAMA_CURL=OFF
  cmake --build "$llama_dir/build" --target llama-server --parallel 1
  cmake --install "$llama_dir/build" --prefix /usr/local
  ldconfig
  test -x /usr/local/bin/llama-server
fi

mkdir -p "$HOME/.dsh"
cat > "$HOME/.dsh/local-gguf.patch.yml" <<'LOCAL_PROVIDER'
- insert:
    - id: llm-pi-ai-local-gguf
      name: '@deepseek-ai/dsh-llm-pi-ai/provider'
      config:
        provider: local-gguf
        displayName: Local GGUF (llama.cpp)
        api: openai-completions
        baseURL: http://127.0.0.1:8081/v1
        models:
          - id: qwen3-4b-local
            name: Qwen3 4B Q4 (on-device)
            contextWindow: 32768
            maxTokens: 4096
LOCAL_PROVIDER
DEBIAN_SETUP

echo
echo "On-device DSH and llama.cpp are installed in Termux/Debian."
echo "1) In DSH Mobile, tap Start local model and paste that command in Termux."
echo "2) Open a second Termux session, tap Start local DSH, and paste its command."
echo "3) Copy the complete 'dsh web:' URL into the app. Choose Local GGUF / Qwen3 4B Q4."
echo "Model weights are downloaded separately to the phone on first model start."
