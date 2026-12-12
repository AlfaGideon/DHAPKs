#!/data/data/com.termux/files/usr/bin/bash
# One-paste, on-phone DSH + local GGUF model bootstrap and launch.
set -euo pipefail

if [[ "$(uname -m)" != "aarch64" && "$(uname -m)" != "arm64" ]]; then
  echo "This setup currently supports ARM64 Android phones only (found: $(uname -m))." >&2
  exit 1
fi

pkg update -y
pkg install -y proot-distro curl
termux-setup-storage
termux_model="$HOME/storage/shared/Download/DSHModels/Qwen3-4B-Q4_K_M.gguf"
if [[ ! -s "$termux_model" ]]; then
  echo "Download Qwen3 4B Q4 from the model card inside DSH Mobile first." >&2
  exit 1
fi
if ! proot-distro login debian -- /bin/true >/dev/null 2>&1; then
  proot-distro install debian
fi

proot-distro login debian -- bash -s <<'DEBIAN_LOCAL_AI'
set -euo pipefail
runtime_marker="$HOME/.dsh/android-local-ai-runtime-v1"
if [[ ! -f "$runtime_marker" ]]; then
  export DEBIAN_FRONTEND=noninteractive
  apt-get update
  apt-get install -y ca-certificates curl xz-utils python3 make g++ cmake git libcurl4-openssl-dev pkg-config

  node_version="v26.13.1"
  if [[ "$(node --version 2>/dev/null || true)" != "$node_version" ]]; then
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
    rm -rf "$tmp_dir"
    trap - EXIT
  fi

  if ! command -v dsh >/dev/null 2>&1; then
    npm install --global @deepseek-ai/dsh
  fi

  llama_dir="/opt/llama.cpp"
  if [[ ! -x /usr/local/bin/llama-server ]]; then
    rm -rf "$llama_dir"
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
    rm -rf "$llama_dir"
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
            contextWindow: 4096
            maxTokens: 2048
LOCAL_PROVIDER
  touch "$runtime_marker"
fi

model_file="$HOME/storage/shared/Download/DSHModels/Qwen3-4B-Q4_K_M.gguf"
if [[ ! -s "$model_file" ]]; then
  echo "Model file not found at $model_file" >&2
  echo "Download Qwen3 4B Q4 inside DSH Mobile, then run this command again." >&2
  exit 1
fi
mkdir -p "$HOME/.dsh"

echo "Starting the local model server on 127.0.0.1:8081..."
OMP_NUM_THREADS=4 nohup /usr/local/bin/llama-server \
  --model "$model_file" \
  --alias qwen3-4b-local \
  --host 127.0.0.1 \
  --port 8081 \
  --ctx-size 4096 \
  --parallel 1 \
  --threads 4 \
  --threads-batch 4 \
  --jinja > "$HOME/.dsh/local-llama.log" 2>&1 < /dev/null &
llama_pid=$!
cleanup() {
  if kill -0 "$llama_pid" 2>/dev/null; then
    kill "$llama_pid" 2>/dev/null || true
    wait "$llama_pid" 2>/dev/null || true
  fi
}
trap cleanup EXIT
trap 'exit 130' INT TERM

ready=0
for attempt in $(seq 1 150); do
  if curl --fail --silent http://127.0.0.1:8081/health >/dev/null; then
    ready=1
    break
  fi
  if ! kill -0 "$llama_pid" 2>/dev/null; then
    echo "The local model server stopped during startup. Its log follows:" >&2
    cat "$HOME/.dsh/local-llama.log" >&2
    exit 1
  fi
  if (( attempt % 10 == 0 )); then echo "Loading model... (${attempt}/150)"; fi
  sleep 2
done
if [[ "$ready" -ne 1 ]]; then
  echo "The local model server did not become ready. Its log follows:" >&2
  cat "$HOME/.dsh/local-llama.log" >&2
  exit 1
fi

echo
echo "Local model ready. Starting DSH Web."
echo "Model provider in DSH: Local GGUF (llama.cpp) / Qwen3 4B Q4 (on-device)."
set -o pipefail
dsh web --no-open --patch "$HOME/.dsh/local-gguf.patch.yml" 2>&1 | while IFS= read -r line; do
  printf '%s\n' "$line"
  case "$line" in
    'dsh web: http://'*|'dsh web: https://'*)
      printf '\nCOPY THIS COMPLETE URL INTO DSH MOBILE:\n%s\n\n' "${line#dsh web: }"
      ;;
  esac
done
DEBIAN_LOCAL_AI
