#!/bin/zsh
set -e
cd "$(dirname "$0")"
export RIVERS_GATEWAY_SECRET="$(cat "$HOME/.timev2/gateway-secret")"
export DASHSCOPE_API_KEY="$(cat "$HOME/.timev2/dashscope-key")"
if [ -f "$HOME/.timev2/container-secrets.env" ]; then
  set -a
  source "$HOME/.timev2/container-secrets.env"
  set +a
fi
if ! command -v docker >/dev/null 2>&1; then
  for d in /Applications/Docker.app "$HOME/Applications/Docker.app"; do
    if [ -x "$d/Contents/Resources/bin/docker" ]; then
      PATH="$d/Contents/Resources/bin:$PATH"
      break
    fi
  done
fi
exec docker compose "$@"