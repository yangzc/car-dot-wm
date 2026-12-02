#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ ! -f keystore.properties ]]; then
    echo "覆盖安装包需要本机的 keystore.properties。开发调试可运行 ./gradlew :app:assembleDebug。" >&2
    exit 1
fi
exec ./gradlew :app:exportApk "$@"
