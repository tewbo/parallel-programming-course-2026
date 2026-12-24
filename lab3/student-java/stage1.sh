#!/usr/bin/env bash
# Stage 1: builds into out/ and runs all queries from ../data/queries.txt.
#   ./stage1.sh [--mode sequential] > my-output.txt
set -euo pipefail
cd "$(dirname "$0")"
rm -rf out && mkdir -p out
javac --release 21 -d out $(find src -name '*.java')
exec java -Xmx3g -cp out lab3.FirstStage --data ../data "$@"
