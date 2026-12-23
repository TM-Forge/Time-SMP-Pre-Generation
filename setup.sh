#!/usr/bin/env bash
#
# Time SMP Open World - server setup script
#
# Builds a ready-to-run Fabric server folder for the OPEN WORLD branch:
# one survival overworld ("main") plus the lobby. No claims, no /duel, no
# world warps, no per-world Nether/End. The economy (shop, /ah, /order,
# /home, /pay, /mail) is included exactly as on the main branch.
#
# What it installs:
#   - Official Fabric loader/server jar        (meta.fabricmc.net)
#   - Fabric API                               (Modrinth)
#   - Time SMP Open World mod                  (release tag below)
#   - World generation mods (lithostitched + tectonic)
#   - Performance mods (lithium, c2me, ferritecore, ResourcefulConfig, ...)
#     bundled inside timesmp.jar, so mods/ holds no second copy
#   - The lobby world (world-lobby-2026-11-17.zip), embedded inside
#     timesmp.jar, into worlds/lobby - no download, no release asset
#   - server.properties tuned for a public open world:
#       survival locked, online-mode off, whitelist off, spawn-protection=0,
#       difficulty hard, 25 slots, view 8 / simulation 5
#   - the login queue is on: with all 25 slots taken the next player waits in
#     a dialog and is let in by arrival order instead of being refused
#   - run.sh supervisor (tmux, Aikar flags) + stop.sh
#
# Missing system tools (curl, jq, unzip, sha1sum, Java 25+) are installed
# with dnf automatically (sudo when not root).
#
# Usage:
#   ./setup.sh [server-dir]        # default: $HOME/mcserver-openworld
#   RAM=4G ./setup.sh [dir]        # skip the RAM prompt
#   FORCE=1 ./setup.sh [dir]       # overwrite an existing install
#   MAX_PLAYERS=40 ./setup.sh [d]  # different slot count (default 25)
#   MOD_URL=... ./setup.sh [dir]   # use a specific mod jar
#
set -euo pipefail

MC_VERSION="${MC_VERSION:-26.3}"
REPO="${REPO:-TimeAndTimeStudio/Mod}"
# Every TMOS-Ecosystem repo publishes one release: tag "latest", title
# "Latest build", never a pre-release. The legacy TimeAndTimeStudio/Mod
# repo keeps its own releases untouched.
MOD_TAG="${MOD_TAG:-latest}"
MOD_ASSET="${MOD_ASSET:-timesmp-openworld.jar}"
MOD_URL="${MOD_URL:-https://github.com/${REPO}/releases/download/${MOD_TAG}/${MOD_ASSET}}"
SERVER_DIR="${1:-$HOME/mcserver-openworld}"
MAX_PLAYERS="${MAX_PLAYERS:-25}"
VIEW_DISTANCE="${VIEW_DISTANCE:-8}"
SIM_DISTANCE="${SIM_DISTANCE:-5}"

die() { echo "[setup] ERROR: $*" >&2; exit 1; }
log() { echo "[setup] $*"; }

# ---------------------------------------------------------------------------
# 0) System dependencies
# ---------------------------------------------------------------------------
java_major() {
  local line num
  line=$(java -version 2>&1 | head -1) || return 0
  num=$(printf '%s\n' "$line" | sed -E 's/.*"([^"]+)".*/\1/')
  case "$num" in
    1.*) printf '%s' "$num" | cut -d. -f2 ;;
    *)   printf '%s' "$num" | grep -oE '^[0-9]+' || true ;;
  esac
}

need_pkgs=()
command -v curl >/dev/null 2>&1 || need_pkgs+=(curl)
command -v jq >/dev/null 2>&1 || need_pkgs+=(jq)
command -v unzip >/dev/null 2>&1 || need_pkgs+=(unzip)
command -v sha1sum >/dev/null 2>&1 || need_pkgs+=(coreutils)
command -v tmux >/dev/null 2>&1 || need_pkgs+=(tmux)

JAVA_MAJOR=$(java_major)
if [ "${JAVA_MAJOR:-0}" -lt 25 ]; then
  need_pkgs+=(java25)
fi

if [ ${#need_pkgs[@]} -eq 0 ]; then
  log "system dependencies: OK (Java $JAVA_MAJOR)"
else
  log "installing missing system dependencies with dnf: ${need_pkgs[*]}"
  command -v dnf >/dev/null 2>&1 || die "dnf is required to install system dependencies (dnf-only system)"
  SUDO=""
  if [ "$(id -u)" -ne 0 ]; then
    command -v sudo >/dev/null 2>&1 || die "need root (or sudo) to install: ${need_pkgs[*]}"
    SUDO="sudo"
  fi
  PKGS=()
  for p in "${need_pkgs[@]}"; do
    case "$p" in
      java25) PKGS+=(java-25-openjdk-headless) ;;
      *) PKGS+=("$p") ;;
    esac
  done
  $SUDO dnf install -y "${PKGS[@]}"
fi

for cmd in curl jq java sha1sum unzip tmux; do
  command -v "$cmd" >/dev/null 2>&1 || die "missing dependency: $cmd (install it and re-run)"
done
JAVA_MAJOR=$(java_major)
if [ "${JAVA_MAJOR:-0}" -lt 25 ]; then
  die "java ${JAVA_MAJOR:-?} found but Java 25+ is required (point PATH/JAVA_HOME at a Java 25 install and re-run)"
fi

# ---------------------------------------------------------------------------
# 0b) Heap
# ---------------------------------------------------------------------------
if [ -z "${RAM:-}" ]; then
  if [ -t 0 ]; then
    printf '[setup] RAM for the server in GB (e.g. 2, 4) [2]: '
    read -r RAM_INPUT || true
  fi
  RAM="${RAM_INPUT:-2}"
fi
if [[ "$RAM" =~ ^([0-9]+)$ ]]; then
  [ "$RAM" -ge 1 ] || die "invalid RAM '$RAM' (must be at least 1G)"
  RAM="${RAM}G"
elif [[ "$RAM" =~ ^([0-9]+)([GgMm])$ ]]; then
  RAM_NUM="${BASH_REMATCH[1]}"
  RAM_UNIT="${BASH_REMATCH[2]^^}"
  [ "$RAM_NUM" -ge 1 ] || die "invalid RAM '$RAM' (must be at least 1G)"
  RAM="${RAM_NUM}${RAM_UNIT}"
else
  die "invalid RAM '$RAM' (use a number of GB, e.g. 2, or a size like 4G)"
fi
log "server RAM: $RAM (change it in run.sh after setup)"

if [[ "$RAM" =~ ^([0-9]+)G$ ]]; then
  RAM_GB="${BASH_REMATCH[1]}"
  XMX="${RAM_GB}G"
  if [ "$RAM_GB" -ge 2 ]; then
    XMS="$(( RAM_GB * 2 / 3 ))G"
  else
    XMS="$XMX"
  fi
else
  XMS="$RAM"
  XMX="$RAM"
fi
log "heap: Xms=$XMS Xmx=$XMX (override at start with XMS=.. XMX=.. ./run.sh)"

if [ -e "$SERVER_DIR/server.jar" ] && [ "${FORCE:-0}" != "1" ]; then
  die "$SERVER_DIR already contains server.jar (use FORCE=1 to overwrite)"
fi

log "server directory: $SERVER_DIR"
mkdir -p "$SERVER_DIR/mods"
cd "$SERVER_DIR"

# ---------------------------------------------------------------------------
# 1) Fabric server jar
# ---------------------------------------------------------------------------
log "resolving Fabric loader/installer for Minecraft $MC_VERSION"
LOADER=$(curl -fsSL https://meta.fabricmc.net/v2/versions/loader \
  | jq -r '[.[] | select(.stable)][0].version')
INSTALLER=$(curl -fsSL https://meta.fabricmc.net/v2/versions/installer \
  | jq -r '[.[] | select(.stable)][0].version')
[ -n "$LOADER" ] && [ "$LOADER" != "null" ] || die "could not resolve Fabric loader"
[ -n "$INSTALLER" ] && [ "$INSTALLER" != "null" ] || die "could not resolve Fabric installer"

log "downloading Fabric server (loader $LOADER / installer $INSTALLER)"
curl -fL -o server.jar \
  "https://meta.fabricmc.net/v2/versions/loader/${MC_VERSION}/${LOADER}/${INSTALLER}/server/jar"

# ---------------------------------------------------------------------------
# 2) Fabric API
# ---------------------------------------------------------------------------
log "resolving Fabric API for Minecraft $MC_VERSION"
FABRIC_API_URL=$(curl -fsSL \
  "https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%22${MC_VERSION}%22%5D&loaders=%5B%22fabric%22%5D" \
  | jq -r '.[0].files[0].url')
[ -n "$FABRIC_API_URL" ] && [ "$FABRIC_API_URL" != "null" ] || die "could not resolve Fabric API"

log "downloading Fabric API"
curl -fL -o mods/fabric-api.jar "$FABRIC_API_URL"

# ---------------------------------------------------------------------------
# 3) Time SMP Open World mod (its own release tag)
# ---------------------------------------------------------------------------
log "downloading Time SMP Open World mod ($MOD_ASSET from tag $MOD_TAG)"
curl -fL -o mods/timesmp.jar "$MOD_URL" \
  || die "could not download $MOD_URL (is the openworld release published yet?)"
# The release must carry the open world jar, not the claim build.
if unzip -p mods/timesmp.jar fabric.mod.json 2>/dev/null | grep -qi "claim"; then
  log "note: mod description still mentions claims; this branch removed them (harmless)"
fi

# ---------------------------------------------------------------------------
# 4) World generation mods (published for 26.3 only)
#
# Performance mods (lithium, c2me, ferritecore, ResourcefulConfig, ...) are
# Jar-in-Jar inside timesmp.jar, so mods/ never needs a second copy.
# ---------------------------------------------------------------------------
WORLDGEN_RELEASE="${WORLDGEN_RELEASE:-mod_26.3}"
if [ "$MC_VERSION" = "26.3" ]; then
  log "downloading world generation mods (lithostitched + tectonic)"
  curl -fL -o mods/lithostitched-2.0.6-fabric-26.3.jar \
    "https://github.com/${REPO}/releases/download/${WORLDGEN_RELEASE}/lithostitched-2.0.6-fabric-26.3.jar"
  curl -fL -o mods/tectonic-3.0.32-fabric-26.3.jar \
    "https://github.com/${REPO}/releases/download/${WORLDGEN_RELEASE}/tectonic-3.0.32-fabric-26.3.jar"
else
  log "skipping world generation mods (published for 26.3 only)"
fi

# ---------------------------------------------------------------------------
# 5) Lobby world
#
# The zip is bundled inside timesmp.jar (src/main/resources), so this runs
# offline of the maplobby release: no download, no URL check, nothing to
# fail when the release asset moves.
# ---------------------------------------------------------------------------
log "installing lobby world embedded in mods/timesmp.jar"
rm -rf worlds/lobby worlds/find
mkdir -p worlds
rm -rf /tmp/timesmp-lobby-extract
unzip -p mods/timesmp.jar world-lobby-2026-11-17.zip > /tmp/timesmp-lobby.zip \
  || die "mods/timesmp.jar carries no embedded lobby zip (rebuild it from this branch)"
unzip -q /tmp/timesmp-lobby.zip -d /tmp/timesmp-lobby-extract
mv /tmp/timesmp-lobby-extract/world worlds/lobby
rm -rf worlds/lobby/players worlds/lobby/playerdata worlds/lobby/advancements worlds/lobby/stats
rm -f worlds/lobby/session.lock
rm -rf /tmp/timesmp-lobby.zip /tmp/timesmp-lobby-extract
log "lobby world installed at worlds/lobby (player data wiped)"

# The survival world is generated on first start; a per-world config keeps
# the open-world rules explicit.
mkdir -p world
cat > world/world.json <<'JSON'
{
  "gamemode": "survival",
  "random_spawn": true,
  "random_spawn_radius": 2500
}
JSON
log "world/world.json written (survival, random spawn 2500)"

# ---------------------------------------------------------------------------
# 6) EULA
# ---------------------------------------------------------------------------
printf 'eula=true\n' > eula.txt

# ---------------------------------------------------------------------------
# 7) server.properties (tuned for a public open world)
# ---------------------------------------------------------------------------
log "writing server.properties (max-players=$MAX_PLAYERS, view=$VIEW_DISTANCE, sim=$SIM_DISTANCE)"
cat > server.properties <<EOF
#Minecraft server properties - Time SMP Open World
server-port=25565
server-ip=
motd=Time SMP Open World
max-players=$MAX_PLAYERS
online-mode=false
enforce-secure-profile=false
white-list=false
enforce-whitelist=false
gamemode=survival
force-gamemode=true
hardcore=false
difficulty=hard
pvp=true
level-name=world
view-distance=$VIEW_DISTANCE
simulation-distance=$SIM_DISTANCE
entity-broadcast-range-percentage=60
network-compression-threshold=256
enable-status=true
sync-chunk-writes=false
spawn-protection=0
max-tick-time=180000
EOF

# ---------------------------------------------------------------------------
# 8) run.sh / stop.sh
# ---------------------------------------------------------------------------
log "writing run.sh (RAM=$RAM)"
cat > run.sh <<'EOF'
#!/usr/bin/env bash
# Time SMP Open World server launcher (generated by setup.sh).
#   ./run.sh               start detached in tmux (or say it is already running)
#   tmux attach -t mcow    watch the console (detach: Ctrl+B then D)
#   ./stop.sh              stop for good (no auto-restart)
# Override the heap any time:  XMS=4G XMX=5G ./run.sh
XMS="${XMS:-__XMS__}"
XMX="${XMX:-__XMX__}"
DIR="$(cd "$(dirname "$0")" && pwd)"
SELF="$DIR/$(basename "$0")"
cd "$DIR"
SESSION="${TMUX_SESSION:-mcow}"

if [ "${TIMESMP_SUPERVISOR:-0}" != "1" ] && command -v tmux >/dev/null 2>&1; then
  if tmux has-session -t "$SESSION" 2>/dev/null; then
    echo "[run] server is already running in tmux session '$SESSION'"
  else
    echo "[run] starting server in tmux session '$SESSION' (detached)"
    tmux new-session -d -s "$SESSION" \
      "TIMESMP_SUPERVISOR=1 XMS=$(printf %q "$XMS") XMX=$(printf %q "$XMX") exec $(printf %q "$SELF")"
  fi
  echo "[run] attach: tmux attach -t $SESSION    stop: ./stop.sh"
  exit 0
fi

if pgrep -f -- "-jar server\.jar" >/dev/null 2>&1; then
  echo "[run] server process already running - not starting another"
  exit 0
fi

FLAG=".timesmp-no-restart"
fails=0
while true; do
  started=$(date +%s)
  java -Xms"$XMS" -Xmx"$XMX" \
    -XX:+UseG1GC \
    -XX:+ParallelRefProcEnabled \
    -XX:MaxGCPauseMillis=200 \
    -XX:+UnlockExperimentalVMOptions \
    -XX:+DisableExplicitGC \
    -XX:+AlwaysPreTouch \
    -XX:G1NewSizePercent=30 \
    -XX:G1MaxNewSizePercent=40 \
    -XX:G1HeapRegionSize=8M \
    -XX:G1ReservePercent=20 \
    -XX:G1HeapWastePercent=5 \
    -XX:G1MixedGCCountTarget=4 \
    -XX:InitiatingHeapOccupancyPercent=15 \
    -XX:G1MixedGCLiveThresholdPercent=90 \
    -XX:G1RSetUpdatingPauseTimePercent=5 \
    -XX:+PerfDisableSharedMem \
    -XX:MaxTenuringThreshold=1 \
    -Dusing.aikars.flags=https://mcflags.emc.gs \
    -Daikars.new.flags=true \
    -jar server.jar nogui
  code=$?
  if [ -f "$FLAG" ]; then
    rm -f "$FLAG"
    echo "[run] stop requested - not restarting"
    exit "$code"
  fi
  elapsed=$(( $(date +%s) - started ))
  if [ "$elapsed" -lt 60 ]; then fails=$((fails+1)); else fails=0; fi
  if [ "$fails" -ge 10 ]; then
    echo "[run] server exited quickly ${fails}x - giving up to avoid a crash loop"
    exit 1
  fi
  echo "[run] server exited (code $code) after ${elapsed}s - restarting in 5s..."
  sleep 5
done
EOF
sed -i -e "s/__XMS__/$XMS/" -e "s/__XMX__/$XMX/" run.sh
chmod +x run.sh

cat > stop.sh <<'EOF'
#!/usr/bin/env bash
# Stop the server for good (no auto-restart). Start it again later with ./run.sh.
cd "$(dirname "$0")"
touch .timesmp-no-restart
SESSION="${TMUX_SESSION:-mcow}"
if command -v tmux >/dev/null 2>&1 && tmux has-session -t "$SESSION" 2>/dev/null; then
  tmux send-keys -t "$SESSION" stop C-m
  echo "[stop] sent 'stop' to tmux session '$SESSION' - it will NOT auto-restart"
else
  echo "[stop] no tmux session '$SESSION'; set the flag and stop the server yourself"
fi
EOF
chmod +x stop.sh

# ---------------------------------------------------------------------------
# Done
# ---------------------------------------------------------------------------
log "done"
echo
echo "Install dir : $SERVER_DIR"
echo "Minecraft   : $MC_VERSION (Fabric loader $LOADER)"
echo "Java        : $(java -version 2>&1 | head -1)"
echo "Mods        : $(ls -1 mods | tr '\n' ' ')"
echo
echo "Start with:"
echo "  cd \"$SERVER_DIR\" && ./run.sh     # tmux session 'mcow', detached"
echo "  tmux attach -t mcow               # watch the console (detach: Ctrl+B then D)"
echo
echo "This branch is an OPEN WORLD server:"
echo "  - only the lobby and one survival overworld exist"
echo "  - no claims, no /duel, no /wo, no per-world Nether/End"
echo "  - economy (shop, /ah, /order, /home, /pay, /mail) works as usual"
echo "  - the server is open (no whitelist); grant admin with /op <player>"
