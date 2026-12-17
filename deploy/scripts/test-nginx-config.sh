#!/usr/bin/env bash
set -euo pipefail

project_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
temporary_root="$(cd "${TMPDIR:-/tmp}" && pwd -P)"
fixture="$(mktemp -d "$temporary_root/noviis-nginx-test.XXXXXX")"
cleanup() {
  case "$fixture" in "$temporary_root"/noviis-nginx-test.*) rm -rf -- "$fixture" ;; esac
}
trap cleanup EXIT

mkdir -p "$fixture/conf.d" "$fixture/snippets" "$fixture/letsencrypt/live/noviis.kr" "$fixture/site"
sed 's#root /var/www/app;#root /tmp/site;#' "$project_root/deploy/nginx/noviis.conf" > "$fixture/conf.d/default.conf"
sed -e 's#root /usr/share/nginx/html;#root /tmp/site;#' -e 's/listen 8080;/listen 8181;/' \
  "$project_root/frontend/nginx.conf" > "$fixture/conf.d/frontend.conf"
printf 'server { listen 127.0.0.1:8080; return 200 "mock-backend"; }\n' > "$fixture/conf.d/backend.conf"
cp "$project_root/deploy/nginx/security-headers.conf" "$fixture/snippets/noviis-security-headers.conf"
sed -i 's#ssl_dhparam /etc/letsencrypt/ssl-dhparams.pem;##' "$fixture/conf.d/default.conf"
# An additional loopback listener exercises the original locations without TLS client dependencies.
sed -i '/listen 443 ssl http2;/a\    listen 8180;' "$fixture/conf.d/default.conf"
touch "$fixture/letsencrypt/options-ssl-nginx.conf"
MSYS2_ARG_CONV_EXCL='/CN=' openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj '/CN=noviis.invalid' \
  -keyout "$fixture/letsencrypt/live/noviis.kr/privkey.pem" \
  -out "$fixture/letsencrypt/live/noviis.kr/fullchain.pem" >/dev/null 2>&1
chmod 0644 "$fixture/letsencrypt/live/noviis.kr/privkey.pem"
printf '<!doctype html><div id="app">nginx-fixture</div>\n' > "$fixture/site/index.html"
for page in boards board/topic/post/123; do
  mkdir -p "$fixture/site/$page"
  printf '<!doctype html><div id="app">prerender-fixture</div>\n' > "$fixture/site/$page/index.html"
done
printf '{"retired-fixture":1}\n' > "$fixture/site/.noviis-retired-assets.json"
printf 'fixture-release\n' > "$fixture/site/.noviis-release"
printf '// fixture\n' > "$fixture/site/service-worker.js"
printf '{}\n' > "$fixture/site/manifest.webmanifest"
for area in assets js css img fonts; do
  mkdir -p "$fixture/site/$area"
  printf 'static-fixture\n' > "$fixture/site/$area/present-AbCdEfGh.js"
done
printf '.app { color: black; }\n' > "$fixture/site/assets/components-AbCdEfGh.css"

docker_path() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else printf '%s\n' "$1"; fi
}

MSYS_NO_PATHCONV=1 docker run --rm -i --network none --read-only --user nginx --cap-drop ALL \
  --add-host backend:127.0.0.1 \
  --security-opt no-new-privileges:true --sysctl net.ipv4.ip_unprivileged_port_start=0 \
  --tmpfs /var/cache/nginx:uid=101,gid=101,mode=0755 --tmpfs /var/run:uid=101,gid=101,mode=0755 --tmpfs /tmp \
  -v "$(docker_path "$fixture/conf.d"):/etc/nginx/conf.d:ro" \
  -v "$(docker_path "$fixture/snippets"):/etc/nginx/snippets:ro" \
  -v "$(docker_path "$fixture/letsencrypt"):/etc/letsencrypt:ro" \
  -v "$(docker_path "$fixture/site"):/fixture:ro" \
  nginx:1.30.7-alpine3.24-slim@sha256:8c950211a641ec5b23f265450517001f6bcca533666120ebe36cb4cff3d00a55 \
  sh -eu <<'CONTAINER'
cp -R /fixture /tmp/site
nginx -t
nginx
trap 'nginx -s quit' EXIT

assert_response() {
  printf 'GET %s HTTP/1.1\r\nHost: noviis.kr\r\nConnection: close\r\n\r\n' "$1" \
    | nc -w 2 127.0.0.1 "$port" > /tmp/response
  tr -d '\r' < /tmp/response > /tmp/normalized
  test "$(awk 'NR == 1 { print $2 }' /tmp/normalized)" = "$2"
  test "$(grep -c '^Cache-Control:' /tmp/normalized)" = 1
  grep -Fqx "Cache-Control: $3" /tmp/normalized
  grep -Fqx 'X-Content-Type-Options: nosniff' /tmp/normalized
  grep -Fqx 'X-Frame-Options: DENY' /tmp/normalized
  grep -Fqx 'Referrer-Policy: strict-origin-when-cross-origin' /tmp/normalized
  grep -Fqx 'Permissions-Policy: camera=(), microphone=(), geolocation=()' /tmp/normalized
  grep -Fq "Content-Security-Policy: default-src 'self';" /tmp/normalized
  if [ "$2" = 404 ] && grep -Eq '(nginx|prerender|retired)-fixture' /tmp/normalized; then
    echo "Unexpected fallback or metadata in $1" >&2
    exit 1
  fi
  printf 'PASS :%s %s: HTTP %s, cache policy, security headers\n' "$port" "$1" "$2"
}

script_cache='no-cache, no-store, must-revalidate'
for port in 8180 8181; do
  assert_response /app-recovery.js 404 "$script_cache"
done
printf '// recovery-fixture\n' > /tmp/site/app-recovery.js
for port in 8180 8181; do
  if [ "$port" = 8180 ]; then
    immutable='public, max-age=2592000, immutable'
    html_cache='no-store, no-cache, must-revalidate, proxy-revalidate, max-age=0'
  else
    immutable='public, max-age=31536000, immutable'
    html_cache="$script_cache"
  fi
  for area in assets js css img fonts; do
    assert_response "/$area/present-AbCdEfGh.js" 200 "$immutable"
    grep -Eq '^Content-Type: (application|text)/javascript' /tmp/normalized
    assert_response "/$area/missing-AbCdEfGh.js" 404 'no-store'
  done
  assert_response /assets/components-AbCdEfGh.css 200 "$immutable"
  grep -Fqx 'Content-Type: text/css' /tmp/normalized
  assert_response /assets/components-missing1.css 404 'no-store'
  for path in / /index.html /unvisited-spa-route /unvisited.html; do
    assert_response "$path" 200 "$html_cache"
    grep -Fq 'nginx-fixture' /tmp/normalized
  done
  for path in /boards/ /board/topic/post/123/ /board/topic/post/123/index.html; do
    assert_response "$path" 200 "$html_cache"
    grep -Fq 'prerender-fixture' /tmp/normalized
  done
  assert_response /app-recovery.js 200 "$script_cache"
  grep -Eq '^Content-Type: (application|text)/javascript' /tmp/normalized
  grep -Fq 'recovery-fixture' /tmp/normalized
  assert_response /service-worker.js 200 "$script_cache"
  assert_response /.noviis-release 200 'no-store, max-age=0'
  assert_response /manifest.webmanifest 200 'no-cache, must-revalidate'
  assert_response /.noviis-retired-assets.json 404 'no-store'

  # Backend routes ending in .html must not be intercepted by the SPA.
  for prefix in api files oauth2 login/oauth2; do
    body="$(wget -q -T 2 -O - --header 'Host: noviis.kr' "http://127.0.0.1:$port/$prefix/example.html")"
    test "$body" = mock-backend
    printf 'PASS :%s /%s/example.html: proxied\n' "$port" "$prefix"
  done
done
printf 'Nginx syntax and HTTP contracts passed for production and Docker templates.\n'
CONTAINER
