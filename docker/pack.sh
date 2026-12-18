#!/usr/bin/env bash
set -euo pipefail

# 本地构建 SlimAdmin 前后端并将产物归集至 docker/ 目录，便于直接上传至服务器部署
# 用法：
#   ./docker/pack.sh                 # 全量构建并归集前后端
#   ./docker/pack.sh --only-server   # 仅构建并归集后端
#   ./docker/pack.sh --only-web      # 仅构建并归集前端
#   ./docker/pack.sh --skip-build    # 跳过编译，仅归集现有产物
#   ./docker/pack.sh --run-tests     # 后端打包时执行完整测试

ONLY_SERVER=0
ONLY_WEB=0
SKIP_BUILD=0
RUN_TESTS=0

for arg in "$@"; do
  case "$arg" in
    --only-server) ONLY_SERVER=1 ;;
    --only-web)    ONLY_WEB=1 ;;
    --skip-build)  SKIP_BUILD=1 ;;
    --run-tests)   RUN_TESTS=1 ;;
    -h|--help)
      echo "Usage: $0 [--only-server | --only-web] [--skip-build] [--run-tests]"
      exit 0
      ;;
    *)
      echo "Unknown option: $arg" >&2
      exit 1
      ;;
  esac
done

if [[ "$ONLY_SERVER" -eq 1 && "$ONLY_WEB" -eq 1 ]]; then
  echo "Error: cannot specify both --only-server and --only-web" >&2
  exit 1
fi

DOCKER_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$DOCKER_DIR/.." && pwd)"

if [[ "$ONLY_WEB" -eq 0 ]]; then
  if [[ "$SKIP_BUILD" -eq 0 ]]; then
    echo "==> Building backend (server)..."
    if [[ "$RUN_TESTS" -eq 1 ]]; then
      (cd "$ROOT_DIR/server" && mvn clean install)
    else
      (cd "$ROOT_DIR/server" && mvn clean package -DskipTests)
    fi
  fi

  JAR_FILE="$(find "$ROOT_DIR/server/slim-bootstrap/target" -maxdepth 1 -type f -name 'slim-bootstrap-*.jar' ! -name '*.original' | head -n 1)"
  if [[ -z "$JAR_FILE" ]]; then
    echo "Error: backend JAR not found in server/slim-bootstrap/target" >&2
    exit 1
  fi

  cp -f "$JAR_FILE" "$DOCKER_DIR/server/app.jar"
  echo "    Staged backend JAR -> docker/server/app.jar ($(du -h "$DOCKER_DIR/server/app.jar" | cut -f1))"
fi

if [[ "$ONLY_SERVER" -eq 0 ]]; then
  if [[ "$SKIP_BUILD" -eq 0 ]]; then
    echo "==> Building frontend (web)..."
    (cd "$ROOT_DIR/web" && pnpm build)
  fi

  if [[ ! -f "$ROOT_DIR/web/dist/index.html" ]]; then
    echo "Error: frontend dist not found in web/dist" >&2
    exit 1
  fi

  rm -rf "$DOCKER_DIR/web/dist"
  mkdir -p "$DOCKER_DIR/web/dist"
  cp -R "$ROOT_DIR/web/dist/." "$DOCKER_DIR/web/dist/"
  echo "    Staged frontend dist -> docker/web/dist ($(du -sh "$DOCKER_DIR/web/dist" | cut -f1))"
fi

echo ""
echo "Done! Ready to upload docker/ artifacts to your server:"
echo "  1) First deploy : upload docker/ -> copy .env.example to .env -> docker compose up -d --build"
echo "  2) Backend only : upload docker/server/app.jar -> docker compose up -d --build slim-server"
echo "  3) Frontend only: upload docker/web/dist -> docker compose up -d --build slim-web"
