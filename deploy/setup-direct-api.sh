#!/bin/bash
#
# Gives the API a second, un-proxied hostname whose TLS certificate is the
# origin's own, so the clients can pin it. Behind Cloudflare they cannot:
# Cloudflare terminates the client TLS and presents its own edge certificate
# (measured 2026-11-29 — CN=subrosamessenger.com issued by Google Trust
# Services, rotated on Cloudflare's schedule), so any pin would be a pin on
# Cloudflare's key and the next rotation would lock out every installed copy.
#
#   bash setup-direct-api.sh [hostname]
#
# Prerequisite, and the one step this script cannot do: an A record for the
# hostname pointing at this host, set to DNS only (grey cloud) in Cloudflare.
# The script refuses to go on if the name resolves anywhere else, because
# issuing a certificate for a proxied name would succeed and then pin the
# wrong key.
#
# Port 443, not 8443: without Cloudflare in the path there is no reason to
# use a non-standard port, and odd ports are what restrictive networks block
# first. 443 already reaches the nginx stream demuxer, whose default route is
# the local https server, so this needs no new port and no firewall change.
set -euo pipefail

HOST="${1:-direct.subrosamessenger.com}"
SITE="/etc/nginx/sites-available/direct-subrosa"
ACME_ROOT=/var/www/html
STAMP=$(date +%Y%m%d-%H%M%S)

[ "$(id -u)" = 0 ] || { echo "run as root"; exit 1; }

spki_pin_from_key() {  # private key -> OkHttp pin
    printf 'sha256/'
    openssl pkey -in "$1" -pubout -outform der 2>/dev/null \
        | openssl dgst -sha256 -binary | openssl base64
}

# Resolution must not come from this host's stub resolver. Seen live: a cache
# flush produced the right answer and minutes later the same name was "not
# found" again — systemd-resolved was still holding the NXDOMAIN from before
# the record was created, and Cloudflare serves a 30-minute negative TTL. This
# check is the guard against pinning somebody else's key, so it asks a public
# resolver over HTTPS and only falls back to the local one.
resolve_a() {
    local n="$1" out
    out=$(curl -s --max-time 10 -H 'accept: application/dns-json'           "https://1.1.1.1/dns-query?name=$n&type=A" 2>/dev/null           | grep -oE '"data":"[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+"'           | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+' | head -1 || true)
    [ -n "$out" ] || out=$(getent hosts "$n" | awk '{print $1}' | head -1 || true)
    printf '%s' "$out"
}

echo "== DNS =="
PUBLIC_IP=$(curl -s -4 --max-time 10 ifconfig.me)
RESOLVED=$(resolve_a "$HOST")
echo "  $HOST -> ${RESOLVED:-<nothing>}   (this host: $PUBLIC_IP)"
if [ -z "$RESOLVED" ]; then
    echo "  STOP: no A record yet. In Cloudflare DNS add:"
    echo "        A   ${HOST%%.*}   $PUBLIC_IP   Proxy status: DNS only"
    exit 2
fi
if [ "$RESOLVED" != "$PUBLIC_IP" ]; then
    echo "  STOP: resolves to $RESOLVED, not to this host."
    echo "        That is what a PROXIED record looks like — switch the record"
    echo "        to 'DNS only' (grey cloud). A certificate issued now would"
    echo "        pin Cloudflare's key, which is the whole problem."
    exit 2
fi

# ── Port 80, before any certificate exists ────────────────────────────────
#
# http-01 needs this name answered on port 80 from ACME_ROOT, and it is not
# answered there by accident: the `default` site is NOT enabled on this host,
# so an unknown Host: header on port 80 falls into whichever enabled block
# listens first — the website's, whose root is /var/www/subrosa/v3. The
# challenge then 404s, which is exactly how the first attempt failed. A block
# that names this host explicitly wins over any fallback, so it is written
# first, with no TLS in it (the certificate it would reference does not exist
# yet and nginx refuses to load a block pointing at a missing file).
#
# It stays in place afterwards, inside the final config: renewal runs the same
# challenge every 60 days.
echo "== nginx: ACME on port 80 =="
[ -f "$SITE" ] && cp "$SITE" "/root/direct-subrosa-before-$STAMP"
install -d "$ACME_ROOT/.well-known/acme-challenge"
cat > "$SITE" <<EOF
# Bootstrap: ACME only, written by setup-direct-api.sh on $STAMP.
server {
    listen 80;
    server_name $HOST;
    location /.well-known/acme-challenge/ { root $ACME_ROOT; }
    location / { return 404; }
}
EOF
ln -sf "$SITE" /etc/nginx/sites-enabled/direct-subrosa
nginx -t
systemctl reload nginx

echo "== certificate =="
if [ -d "/etc/letsencrypt/live/$HOST" ]; then
    echo "  already have one, leaving it alone"
else
    # --reuse-key is what makes a pin survive renewal: the same private key
    # is kept, so the SPKI hash the clients pin never changes. Without it
    # certbot generates a fresh key on each renewal and every pinned client
    # would be locked out roughly every 60 days.
    certbot certonly --webroot -w "$ACME_ROOT" \
        -d "$HOST" \
        --key-type ecdsa --reuse-key \
        --non-interactive --agree-tos \
        --deploy-hook "systemctl reload nginx"
fi

echo "== nginx: the real block =="
cat > "$SITE" <<EOF
# The API on its own un-proxied name, serving the origin's own certificate so
# clients can pin it. Generated by setup-direct-api.sh on $STAMP.
#
# Deliberately NOT a copy of api-subrosa: no /ws/relay here. That location is
# the VLESS-over-WebSocket entrance used to reach the VPN through Cloudflare,
# and a name that bypasses Cloudflare has no use for it.
#
# No X-Real-IP, no X-Forwarded-For: the server must never receive a client
# address (KL-30). nginx sees it, the server does not.
server {
    listen 80;
    server_name $HOST;
    # Kept for renewal, which runs the same challenge every 60 days. Nothing
    # else is served over plaintext.
    location /.well-known/acme-challenge/ { root $ACME_ROOT; }
    location / { return 404; }
}

server {
    listen 8443 ssl;
    listen 127.0.0.1:4443 ssl;
    server_name $HOST;
    root $ACME_ROOT;

    location /ws {
        proxy_pass http://127.0.0.1:9000;
        proxy_http_version 1.1;
        proxy_set_header Upgrade \$http_upgrade;
        proxy_set_header Connection "Upgrade";
        proxy_set_header Host \$host;
        proxy_read_timeout 86400;
    }

    ssl_certificate /etc/letsencrypt/live/$HOST/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/$HOST/privkey.pem;
    include /etc/letsencrypt/options-ssl-nginx.conf;
    ssl_dhparam /etc/letsencrypt/ssl-dhparams.pem;
}
EOF
nginx -t
systemctl reload nginx
# A reload hands existing workers over gradually: for a moment the old
# ones still accept connections, and an old worker has no block for this
# name, so it answers with whatever is the default server on that port --
# api's certificate. Verifying immediately therefore reported the wrong
# certificate on 443 while the configuration was in fact correct.
sleep 3
echo "  nginx reloaded"

echo "== verify, over the wire =="
FAILED=0
for PORT in 443 8443; do
    # -connect by IP, -servername by name: this host's own resolver may still
    # be holding the NXDOMAIN from before the record existed, and a failed
    # connection used to sail straight through this check -- an empty pipeline
    # hashes to sha256 of NOTHING (47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU=),
    # which looks exactly like a pin and got reported as one. Emptiness is now
    # checked before anything is hashed.
    CHAIN=$(echo | openssl s_client -connect "$RESOLVED:$PORT" -servername "$HOST" 2>/dev/null || true)
    PUB=$(printf '%s' "$CHAIN" | openssl x509 -pubkey -noout 2>/dev/null || true)
    if [ -z "$PUB" ]; then
        echo "  :$PORT FAILED -- no certificate came back"
        FAILED=1
        continue
    fi
    SUBJ=$(printf '%s' "$CHAIN" | openssl x509 -noout -subject 2>/dev/null)
    ISS=$(printf '%s' "$CHAIN" | openssl x509 -noout -issuer 2>/dev/null)
    WIRE=$(printf '%s' "$PUB" | openssl pkey -pubin -outform der 2>/dev/null | openssl dgst -sha256 -binary | openssl base64)
    echo "  :$PORT $SUBJ / $ISS"
    echo "       pin on the wire: sha256/$WIRE"
done

echo
echo "== pins to ship =="
LIVE=$(spki_pin_from_key "/etc/letsencrypt/live/$HOST/privkey.pem")
echo "  live   : $LIVE"
echo "  backup : generated off this host and never stored here"
echo
echo "The live pin is derived from the private key, not the certificate, so it"
echo "stays valid across every --reuse-key renewal. Ship it together with the"
echo "backup pin; one pin alone turns the loss of that key into a permanent"
echo "outage for every install."
exit $FAILED
