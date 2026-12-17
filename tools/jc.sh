#!/usr/bin/env bash
# Fast local type-check against the real compile classpath that CI publishes to the 'classpath' branch.
# Usage: bash tools/jc.sh   (no output = clean)
set -euo pipefail
cd "$(dirname "$0")/.."
CP_DIR=${JJK_CP_DIR:-/tmp/jjk-classpath}
if [ ! -f "$CP_DIR/cp.txt" ] || [ "${1:-}" = "--refresh" ]; then
  rm -rf "$CP_DIR" && git clone -q --depth 1 --branch classpath "$(git remote get-url origin)" "$CP_DIR"
  for p in "$CP_DIR"/jars/*.part-aa; do [ -e "$p" ] || continue; b=${p%.part-aa}; cat "$b".part-* > "$b" && rm "$b".part-*; done
fi
CP=$(sed "s#^#$CP_DIR/#" "$CP_DIR/cp.txt" | paste -sd:)
rm -rf /tmp/jc && mkdir -p /tmp/jc
find src/main/java -name '*.java' > /tmp/jc-sources.txt
javac -Xmaxerrs 200 -proc:none -nowarn -d /tmp/jc -cp "$CP" @/tmp/jc-sources.txt 2>&1 | grep -v '^Note:' || true
