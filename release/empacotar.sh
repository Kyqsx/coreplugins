#!/usr/bin/env bash
# Compila, assina (jarsigner) e publica o checksum do corePlugins.jar de uma release.
# Pré-requisito: ter gerado o keystore uma vez com ./release/gerar-keystore.sh (fora do repo).
#
# Uso:
#   JARSIGNER_KEYSTORE=/caminho/fora-do-repo/coreplugins-release.p12 \
#   JARSIGNER_STOREPASS='...' \
#   ./release/empacotar.sh https://license.seudominio.com.br
set -euo pipefail

LICENSE_URL="${1:?uso: empacotar.sh https://license.seudominio.com.br}"
: "${JARSIGNER_KEYSTORE:?defina JARSIGNER_KEYSTORE (caminho do .p12 gerado por gerar-keystore.sh)}"
: "${JARSIGNER_STOREPASS:?defina JARSIGNER_STOREPASS}"

cd "$(dirname "$0")/.."

mvn -pl loader -am clean package \
  -Dlicense.api.url="$LICENSE_URL" \
  -Djarsigner.skip=false \
  -Djarsigner.keystore="$JARSIGNER_KEYSTORE" \
  -Djarsigner.storepass="$JARSIGNER_STOREPASS"

JAR="loader/target/corePlugins.jar"
SHA="$(sha256sum "$JAR" | awk '{print $1}')"

echo
echo "jarsigner -verify (confirma que o jar está assinado e com o certificado certo):"
jarsigner -verify -verbose -certs "$JAR" | tail -20
echo
echo "SHA-256: $SHA"
echo
echo "Confira contra o que o servidor publica (depois de subir este mesmo jar na Área do Cliente/admin):"
echo "  curl -s ${LICENSE_URL%/}/api/v1/loader/checksum"
echo
echo "Anote o SHA-256 acima em release/CHECKSUMS.md (uma linha por versão) antes de distribuir."
