#!/usr/bin/env bash
# Two-client harness (README.md): a dedicated NeoForge server on a fixed flat world in offline mode, then two Xvfb
# clients (smokeA, smokeB) that join it and play every scenario in TwoClientScenarios. Writes run-twoclient/:
#   server/logs/latest.log, A/twoclient.log, B/twoclient.log, A|B/screenshots/*.png, A|B/logs/latest.log, *-console.log
# Then run: python3 tools/twoclient/check.py run-twoclient
# Env: TWOCLIENT_ONLY=name1,name2 runs just those scenarios; TWOCLIENT_TIMEOUT (s, default 1200) caps the clients.
set -u
cd "$(dirname "$0")/../.."
OUT=run-twoclient
PORT=${TWOCLIENT_PORT:-25565}
TIMEOUT=${TWOCLIENT_TIMEOUT:-1200}
rm -rf "$OUT" && mkdir -p "$OUT/server" "$OUT/A" "$OUT/B"
log() { echo "[twoclient $(date +%H:%M:%S)] $*" | tee -a "$OUT/harness.log"; }

# ---- server: offline mode, fixed flat world, both players opped (offline UUIDs)
echo "eula=true" > "$OUT/server/eula.txt"
cat > "$OUT/server/server.properties" <<PROPS
online-mode=false
enforce-secure-profile=false
server-ip=127.0.0.1
server-port=$PORT
level-name=world
level-seed=20261217
level-type=minecraft\:flat
generator-settings={"layers"\:[{"block"\:"minecraft\:bedrock","height"\:1},{"block"\:"minecraft\:dirt","height"\:2},{"block"\:"minecraft\:grass_block","height"\:1}],"biome"\:"minecraft\:plains"}
generate-structures=false
spawn-protection=0
spawn-monsters=false
spawn-animals=false
spawn-npcs=false
difficulty=peaceful
gamemode=survival
max-players=4
view-distance=6
simulation-distance=6
max-tick-time=-1
sync-chunk-writes=false
allow-flight=true
motd=jjkcraft two-client harness
PROPS
python3 - "$OUT/server/ops.json" <<'PY'
import hashlib, json, sys, uuid
def offline(name):
    b = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode()).digest())
    b[6] = (b[6] & 0x0F) | 0x30
    b[8] = (b[8] & 0x3F) | 0x80
    return str(uuid.UUID(bytes=bytes(b)))
json.dump([{"uuid": offline(n), "name": n, "level": 4, "bypassesPlayerLimit": True} for n in ("smokeA", "smokeB")],
          open(sys.argv[1], "w"), indent=2)
PY

# ---- clients: no onboarding, no pause on focus loss, silent
for c in A B; do
  printf 'onboardAccessibility:false\npauseOnLostFocus:false\nnarrator:0\nsoundCategory_master:0.0\nguiScale:2\ntutorialStep:none\njoinedFirstServer:true\nskipMultiplayerWarning:true\nrenderDistance:6\nsimulationDistance:6\nmaxFps:30\nchatOpacity:0.0\ntextBackgroundOpacity:0.0\n' > "$OUT/$c/options.txt"
done

# ---- launch scripts (what runTwoServer / runTwoClientA / runTwoClientB would run), built once
log "building launch scripts"
if ! ./gradlew twoClientScripts --no-daemon > "$OUT/gradle.log" 2>&1; then
  log "FAIL gradle twoClientScripts (see gradle.log)"; tail -40 "$OUT/gradle.log"; exit 1
fi
grep '^wrote' "$OUT/gradle.log" | tee -a "$OUT/harness.log"

EXTRA=()
[ -n "${TWOCLIENT_ONLY:-}" ] && EXTRA+=("-Djjkcraft.twoclient.only=$TWOCLIENT_ONLY")

# ---- server
log "starting server"
setsid bash -c "timeout $((TIMEOUT + 600)) bash build/twoclient/twoServer.sh < /dev/null > '$OUT/server-console.log' 2>&1" &
SPID=$!
stop_server() {
  if kill -0 "$SPID" 2>/dev/null; then
    log "stopping server"
    kill -TERM -- "-$SPID" 2>/dev/null
    for i in $(seq 1 30); do kill -0 "$SPID" 2>/dev/null || break; sleep 1; done
    kill -KILL -- "-$SPID" 2>/dev/null
  fi
}
trap stop_server EXIT
for i in $(seq 1 300); do
  grep -q 'Done (' "$OUT/server/logs/latest.log" 2>/dev/null && break
  kill -0 "$SPID" 2>/dev/null || { log "FAIL server exited during startup"; tail -60 "$OUT/server-console.log"; exit 1; }
  sleep 2
done
grep -q 'Done (' "$OUT/server/logs/latest.log" 2>/dev/null || { log "FAIL server not up after 600 s"; exit 1; }
log "server up: $(grep -o 'Done ([^)]*)' "$OUT/server/logs/latest.log" | head -1)"

# ---- clients, each on its own X display
start_client() { # role display
  JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Djjkcraft.twoclient.server=127.0.0.1:$PORT ${EXTRA[*]:-}" \
    timeout "$TIMEOUT" xvfb-run -n "$2" -s "-screen 0 960x540x24" bash "build/twoclient/twoClient$1.sh" > "$OUT/$1-console.log" 2>&1
  echo "exit $?" > "$OUT/$1.exit"
}
log "starting client A"
start_client A 91 &
APID=$!
sleep 15
log "starting client B"
start_client B 92 &
BPID=$!
wait "$APID"; log "client A ended ($(cat "$OUT/A.exit" 2>/dev/null))"
wait "$BPID"; log "client B ended ($(cat "$OUT/B.exit" 2>/dev/null))"
stop_server
trap - EXIT
log "done"
