#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p material
umask 022
printf '%s' 'lanyard' > material/db-password
printf '%s' 'local-browser-test-cookie-key-long-enough' > material/cookie-signing-key
printf '%s' 'local-browser-oidc-secret' > material/keycloak-client-secret
printf '%s' 'local-browser-github-client-secret' > material/github-app-client-secret
printf '%s' 'local-browser-webhook-secret' > material/github-webhook-secret
if [ ! -f material/github-app-private-key ]; then
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out material/github-app-private-key 2>/dev/null
fi
if [ ! -f material/trust.p12 ] || [ ! -f material/wiremock.p12 ]; then
  openssl req -new -newkey rsa:2048 -x509 -nodes -days 30 -subj /CN=github-stub \
    -addext subjectAltName=DNS:github-stub -keyout material/wiremock.key -out material/wiremock.crt 2>/dev/null
  openssl pkcs12 -export -inkey material/wiremock.key -in material/wiremock.crt \
    -out material/wiremock.p12 -passout pass:changeit
  rm -f material/trust.p12
  keytool -importcert -alias lanyard-test -file material/wiremock.crt -keystore material/trust.p12 \
    -storetype PKCS12 -storepass changeit -noprompt
fi
chmod a+r material/github-app-private-key material/trust.p12 material/wiremock.p12
