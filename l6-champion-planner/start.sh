#!/bin/bash

# 参数校验
if [ $# -ne 3 ]; then
  echo "用法: $0 <playerId> <host> <port>"
  echo "示例: $0 6 127.0.0.1 30000"
  exit 1
fi

PLAYER_ID=$1
HOST=$2
PORT=$3

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
JAR_PATH="${SCRIPT_DIR}/official-l6-champion-planner-java-client.jar"

if [ ! -f "${JAR_PATH}" ]; then
  echo "未找到 jar 包: ${JAR_PATH}"
  exit 1
fi

exec java -jar "${JAR_PATH}" \
  --player-id="${PLAYER_ID}" \
  --backend-host="${HOST}" \
  --backend-port="${PORT}" \
  --player-name="L6-champion-${PLAYER_ID}" \
  --version="l6-champion-v1"
