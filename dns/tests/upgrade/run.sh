#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
# Upgrade an install that has the old HaGeZi addresses, and roll it back. Runs on a GitHub runner only.
#   run.sh <old commit> <new commit>     in a clone of the repository that nothing else uses
set -euo pipefail
OLD=$1 NEW=$2
export ASSETS; ASSETS=$(cd "$(dirname "$0")" && pwd)
export WORK; WORK=$(mktemp -d)
export COMPOSE_PROJECT_NAME=ppdns-upgrade
ROOT=$PWD
mkdir -p "$WORK"/{files,state,github-certs,lib,saved}
compose() { (cd "$ROOT/dns" && docker compose -f compose.yaml -f compose.test.yaml -f "$ASSETS/compose.yaml" "$@"); }
say() { printf '\n=== %s\n' "$*"; }
trap 'status=$?; [ $status = 0 ] || { compose ps -a || true; compose logs --no-color --tail 60 api init github proxy || true; }; exit $status' EXIT

git checkout -q "$OLD"
cp -r dns/ppdns dns/tests "$WORK/lib/"
export PYTHONPATH="$WORK/lib" PYTHONDONTWRITEBYTECODE=1

say "The lists as GitHub had them, each with one extra name that only the old copy blocks"
for f in pro doh gambling.medium doh-vpn-proxy-bypass; do
  curl -fsSL --retry 3 "https://gitlab.com/hagezi/mirror/-/raw/main/dns-blocklists/adblock/$f.txt" -o "$WORK/files/$f.txt"
  echo "||old-${f%%.*}.example^" >> "$WORK/files/$f.txt"
done

say "Certificates and settings"
C=dns/tests/.certs; mkdir -p $C/certificates $C/upstream
python3 - "$ROOT/$C" "$WORK/github-certs" <<'PY'
import sys
from tests import fake_upstream as f
for name in ("good", "bad"):
    f.make_cert(f"{sys.argv[1]}/upstream", name, f.HOSTS + f.RETIRED)
f.make_cert(f"{sys.argv[1]}/certificates", "dns.test", ["dns.test", "*.dns.test"])
f.make_cert(sys.argv[2], "github", ["raw.githubusercontent.com"])
PY
cat /etc/ssl/certs/ca-certificates.crt $C/upstream/good.crt "$WORK/github-certs/github.crt" > $C/ca-bundle.crt
chmod -R a+rX $C "$WORK"
PASSWORD=$(openssl rand -hex 16) TOKEN=$(openssl rand -hex 32)
HASH=$(docker run --rm httpd:2.4-alpine htpasswd -nbBC 10 "" "$PASSWORD" | tr -d '\r\n' | cut -d: -f2)
cat > dns/.env <<ENV
PPDNS_DOMAIN=dns.test
CLOUDFLARE_DNS_API_TOKEN=unused
PPDNS_ADGUARD_USER=admin
PPDNS_ADGUARD_PASSWORD=$PASSWORD
PPDNS_ADGUARD_PASSWORD_HASH='$HASH'
PPDNS_API_TOKEN=$TOKEN
PPDNS_ADMIN_BIND=127.0.0.1
PPDNS_API_BIND=127.0.0.1
PPDNS_SELFTEST_MINUTES=0
ENV
git status --porcelain | head -3

up() { git checkout -q "$1"; compose up -d --build --wait --wait-timeout 600; }
port() { compose port "$1" "$2" | sed 's/.*://'; }
check() { compose exec -T api python - "$1" < "$ASSETS/check.py"; }
healthy() {
  for _ in $(seq 1 60); do curl -fsS "http://127.0.0.1:$(port api 8053)/healthz" 2>/dev/null && { echo; return 0; }; sleep 2; done
  echo "the API does not answer"; return 1
}
blocked() { # client, name, yes|no: waits until AdGuard has rebuilt its rules
  python3 - "$1" "$2" "$3" "$(port adguard 853)" <<'PY'
import sys, time
from ppdns import dot
client, name, want, port = sys.argv[1], sys.argv[2], sys.argv[3] == "yes", int(sys.argv[4])
end, seen = time.time() + 240, None
while time.time() < end:
    try:
        seen = dot.query(name, server="127.0.0.1", port=port, tls_name=f"{client}.dns.test", qtype=dot.TYPE_A, verify=False).blocked
        if seen == want:
            print(f"{name}: {'blocked' if seen else 'open'}")
            sys.exit(0)
    except (OSError, ValueError):
        pass
    time.sleep(2)
sys.exit(f"{name}: blocked={seen}, wanted {want}")
PY
}
new_client() {
  curl -fsS -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"profile":"child"}' \
    "http://127.0.0.1:$(port api 8053)/v1/clients" | python3 -c 'import json,sys; print(json.load(sys.stdin)["client_id"])'
}
known() { curl -fsS -o /dev/null -H "Authorization: Bearer $TOKEN" "http://127.0.0.1:$(port api 8053)/v1/clients/$1"; }
watch_start() { rm -f "$WORK/stop"; python3 "$ASSETS/watch.py" "$CID" "$(port adguard 853)" "$WORK/stop" > "$WORK/watch.txt" 2>&1 & WATCH=$!; }
watch_stop() { touch "$WORK/stop"; wait "$WATCH"; cat "$WORK/watch.txt"; }
ids() { docker inspect --format '{{.Name}} {{.State.StartedAt}}' "$(compose ps -q adguard)"; }
OLDNAMES="old-pro.example old-doh.example old-gambling.example old-doh-vpn-proxy-bypass.example"

say "1. The old version ($OLD) with the lists from GitHub"
up "$OLD"; healthy
CID=$(new_client)
check old
for n in $OLDNAMES nordvpn.com bet365.com; do blocked "$CID" $n yes; done

say "2. GitHub answers 404 from now on. A restart of the old version keeps its copies"
touch "$WORK/state/gone"
compose restart api; healthy; check old
blocked "$CID" old-pro.example yes

say "3. Copies before the upgrade: AdGuard's settings and the downloaded lists"
compose exec -T api python -m ppdns backup
docker run --rm -v ppdns-upgrade_conf:/conf:ro -v ppdns-upgrade_work:/work:ro -v "$WORK/saved":/saved alpine:3.24 sh -c \
  'umask 077; tar czf /saved/conf.tar.gz -C /conf AdGuardHome.yaml && tar czf /saved/lists.tar.gz -C /work userfilters data/filters && ls -l /saved'

say "4. Upgrade to $NEW while an old list cannot be removed"
touch "$WORK/state/refuse"
ids; watch_start
up "$NEW"; healthy
for _ in $(seq 1 30); do check both > /dev/null && break; sleep 2; done
check both
compose logs --no-color api | grep -c 'could not remove the retired filter list' | sed 's/^/refused removals logged: /'
compose logs --no-color proxy | grep -q 'refused to remove a list'
watch_stop; ids
grep -q 'blocked-name-answered=0 ' "$WORK/watch.txt"
known "$CID"
blocked "$CID" nordvpn.com yes; blocked "$CID" bet365.com yes

say "5. The next start removes the old addresses"
rm "$WORK/state/refuse"
watch_start
compose restart api; healthy
for _ in $(seq 1 30); do check new > /dev/null && break; sleep 2; done
check new
watch_stop
grep -q 'blocked-name-answered=0 ' "$WORK/watch.txt"
for n in $OLDNAMES; do blocked "$CID" $n no; done
for n in nordvpn.com bet365.com googlesyndication.com; do blocked "$CID" $n yes; done
compose exec -T api python -m ppdns selftest

say "6. One list off and on again without a new version, and it stays off after a restart"
AFTER='import sys; sys.path.insert(0, "/app")
from ppdns import config, lists; from ppdns.adguard import AdGuard
s = config.Settings.from_env(); a = AdGuard(s.adguard_url, s.adguard_user, s.adguard_password)
key, on = sys.argv[1], sys.argv[2] == "on"
url = next(lists.filter_url(s.lists_dir, x) for x in lists.SOURCES if x.key == key)
f = next(f for f in a.filters() if f["url"] == url)
a._call("POST", "/control/filtering/set_url", {"url": url, "whitelist": False, "data": {"name": f["name"], "url": url, "enabled": on}})
print(key, "on" if on else "off")'
compose exec -T api python -c "$AFTER" hagezi-bypass off
blocked "$CID" nordvpn.com no
compose restart api; healthy
blocked "$CID" nordvpn.com no
compose exec -T api python -c "$AFTER" hagezi-bypass on
blocked "$CID" nordvpn.com yes

say "7. Going back without the copies: what the old version does"
git checkout -q "$OLD"
compose up -d --build || true
sleep 45
if curl -fsS "http://127.0.0.1:$(port api 8053)/healthz"; then echo "NAIVE ROLLBACK: the API answers"; else echo "NAIVE ROLLBACK: the API does not answer"; fi
compose logs --no-color --tail 200 api | grep -E 'Error|error' | tail -3 || true
compose exec -T api python - old < "$ASSETS/check.py" || echo "NAIVE ROLLBACK: the four lists are not in place"

say "8. Going back with the copies"
compose stop api adguard
docker run --rm -v ppdns-upgrade_conf:/conf -v ppdns-upgrade_work:/work -v "$WORK/saved":/saved:ro alpine:3.24 sh -c \
  'rm -rf /work/userfilters /work/data/filters && tar xzf /saved/conf.tar.gz -C /conf && tar xzf /saved/lists.tar.gz -C /work'
up "$OLD"; healthy
check old
known "$CID"
for n in $OLDNAMES nordvpn.com bet365.com; do blocked "$CID" $n yes; done
compose exec -T api python -m ppdns selftest
compose restart api; healthy; check old

say "9. And forward again from there"
up "$NEW"; healthy
for _ in $(seq 1 30); do check new > /dev/null && break; sleep 2; done
check new
blocked "$CID" nordvpn.com yes
say "ALL STEPS PASSED"
