#!/bin/bash

# 策略档位配置：把下面默认值改成 winrate 或 l0/l1/l2/l3/l4/l5/l6，即可让同一个全能型 demo 切换风格。
# 最终强档也是配置组合；可按需设置 strength 或外部 config，环境变量优先于这里的默认值。
DEFAULT_ALL_PURPOSE_PROFILE="winrate"
DEFAULT_ALL_PURPOSE_STRENGTH=""
DEFAULT_ALL_PURPOSE_CONFIG=""

ALL_PURPOSE_PROFILE="${ALL_PURPOSE_PROFILE:-${DEFAULT_ALL_PURPOSE_PROFILE}}"
ALL_PURPOSE_STRENGTH="${ALL_PURPOSE_STRENGTH:-${DEFAULT_ALL_PURPOSE_STRENGTH}}"
ALL_PURPOSE_CONFIG="${ALL_PURPOSE_CONFIG:-${DEFAULT_ALL_PURPOSE_CONFIG}}"
export ALL_PURPOSE_PROFILE
if [ -n "${ALL_PURPOSE_STRENGTH}" ]; then
  export ALL_PURPOSE_STRENGTH
fi
if [ -n "${ALL_PURPOSE_CONFIG}" ]; then
  export ALL_PURPOSE_CONFIG
fi

# 参数校验
if [ $# -ne 3 ]; then
  echo "用法: $0 <playerId> <host> <port>"
  echo "示例: $0 6 127.0.0.1 30000"
  echo "策略档位: 修改脚本顶部 DEFAULT_ALL_PURPOSE_PROFILE，或运行前设置 ALL_PURPOSE_PROFILE 环境变量"
  exit 1
fi

PLAYER_ID=$1
HOST=$2
PORT=$3

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
JAR_PATH="${SCRIPT_DIR}/all-purpose-demo-java-client.jar"

if [ ! -f "${JAR_PATH}" ]; then
  echo "未找到 jar 包: ${JAR_PATH}"
  exit 1
fi

exec java -jar "${JAR_PATH}" "${PLAYER_ID}" "${HOST}" "${PORT}"
