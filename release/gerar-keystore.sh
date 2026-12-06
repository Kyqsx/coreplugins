#!/usr/bin/env bash
# Gera, UMA vez, o keystore que assina o corePlugins.jar de cada release (achado A-02 do pentest).
#
# NÃO rode isto dentro do repositório git nem comite o .p12 gerado: guarde-o como guarda a MASTER_KEY
# (cofre/gerenciador de segredos + backup separado). Perder o keystore não derruba nada em produção — só
# significa gerar um novo e publicar a fingerprint nova (veja abaixo); perder o controle dele pra terceiros
# é que permitiria assinar um jar malicioso que passaria na verificação de quem confia nessa fingerprint.
#
# Uso:
#   ./release/gerar-keystore.sh /caminho/fora-do-repo/coreplugins-release.p12
set -euo pipefail

OUT="${1:?uso: gerar-keystore.sh /caminho/fora-do-repo/coreplugins-release.p12}"
ALIAS="coreplugins-release"

if [ -e "$OUT" ]; then
  echo "Já existe $OUT — apague-o manualmente primeiro se quiser gerar um novo (isso troca a fingerprint publicada)." >&2
  exit 1
fi

read -r -s -p "Senha do keystore (guarde com o mesmo cuidado da MASTER_KEY): " STOREPASS
echo
read -r -s -p "Confirme a senha: " STOREPASS2
echo
if [ "$STOREPASS" != "$STOREPASS2" ]; then
  echo "Senhas diferentes." >&2
  exit 1
fi

keytool -genkeypair \
  -alias "$ALIAS" \
  -keyalg RSA -keysize 4096 \
  -validity 7300 \
  -keystore "$OUT" \
  -storetype PKCS12 \
  -storepass "$STOREPASS" \
  -dname "CN=CorePlugins Release Signing, OU=CorePlugins, O=CorePlugins, C=BR"

echo
echo "Keystore criado em $OUT (alias: $ALIAS)."
echo
echo "Fingerprint do certificado (publique esta linha no README / num release assinado / em outro canal —"
echo "é o que permite a quem baixa o jar verificar offline que ele foi assinado com ESTE keystore e não outro):"
keytool -list -v -keystore "$OUT" -storepass "$STOREPASS" -alias "$ALIAS" 2>/dev/null | grep -A1 "SHA256:"
