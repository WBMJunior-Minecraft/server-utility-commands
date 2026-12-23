#!/usr/bin/env bash
# Runs the real-client tests on one loader: scripts/client-test.sh fabric|neoforge [port]
# Starts a dedicated server with SUC, then a game with SUC that joins it and runs every test in
# common/src/clienttest. Needs a display (xvfb-run works). Ends with 0 only when every check passed.
set -u
cd "$(dirname "$0")/.."
loader=${1:?fabric or neoforge}
port=${2:-25599}
probes=$((port - 1000))
server=$loader/runs/clienttestserver
client=$loader/runs/clienttest
mkdir -p "$server" "$client"
# A fresh world, fresh SUC data and nobody opped every time.
if [ -d "$server/world" ]; then mkdir -p "$server/old"; mv "$server/world" "$server/old/world-$(date +%s)"; fi
echo eula=true > "$server/eula.txt"
echo '[]' > "$server/ops.json"
cat > "$server/server.properties" <<P
online-mode=false
enforce-secure-profile=false
white-list=false
server-port=$port
level-seed=suc
spawn-protection=0
view-distance=4
simulation-distance=4
difficulty=peaceful
max-tick-time=-1
P
printf 'onboardAccessibility:false\npauseOnLostFocus:false\nguiScale:2\ntutorialStep:none\nrenderDistance:4\njoinedFirstServer:true\nskipMultiplayerWarning:true\nnarrator:0\nsoundCategory_master:0.0\n' > "$client/options.txt"
args=(-PtestPort="$port" -PprobePort="$probes" --console=plain)
# Maven Central sometimes turns build servers away for a moment, so the first build gets a few tries.
for try in 1 2 3; do
  ./gradlew ":$loader:clienttestClasses" "${args[@]}" -q && break
  [ $try = 3 ] && exit 1
  sleep $((try * 20))
done
./gradlew ":$loader:runClientTestServer" "${args[@]}" > "$loader-client-test-server.log" 2>&1 < /dev/null &
pid=$!
for _ in $(seq 240); do
  grep -q "SUC test probes ready" "$loader-client-test-server.log" && break
  kill -0 $pid 2>/dev/null || break
  sleep 1
done
if ! grep -q "SUC test probes ready" "$loader-client-test-server.log"; then
  tail -n 60 "$loader-client-test-server.log"; echo "The test server didn't start"; kill $pid 2>/dev/null; exit 1
fi
timeout 900 ./gradlew ":$loader:runClientTest" "${args[@]}" > "$loader-client-test.log" 2>&1
grep -E "SUC (SERVERTEST|SWEEP|CLIENTTEST|CLIENTTESTS) " "$loader-client-test.log" | sed 's/.*\(SUC [A-Z]*TEST[S]*\|SUC SWEEP\)/\1/'
for _ in $(seq 60); do kill -0 $pid 2>/dev/null || break; sleep 1; done
kill $pid 2>/dev/null
grep -q "SUC CLIENTTESTS PASSED" "$loader-client-test.log" || { tail -n 80 "$loader-client-test.log"; exit 1; }
