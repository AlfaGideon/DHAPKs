#!/data/data/com.termux/files/usr/bin/bash
# Download a smallish Qwen GGUF once, then run its OpenAI-compatible local API.
set -euo pipefail

proot-distro login debian -- bash -s <<'MODEL_SERVER'
set -euo pipefail
model_dir="$HOME/models"
model_file="$model_dir/Qwen3-4B-Q4_K_M.gguf"
model_url="https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf"
mkdir -p "$model_dir"
if [[ ! -s "$model_file" ]]; then
  echo "Downloading Qwen3 4B Q4 GGUF (several GB) to $model_file"
  curl --fail --location --retry 4 --retry-delay 2 --continue-at - \
    --output "$model_file" "$model_url"
fi
exec /usr/local/bin/llama-server \
  --model "$model_file" \
  --alias qwen3-4b-local \
  --host 127.0.0.1 \
  --port 8081 \
  --ctx-size 4096 \
  --parallel 1 \
  --threads 4 \
  --threads-batch 4 \
  --jinja
MODEL_SERVER
