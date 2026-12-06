# Atualização de segurança: CAPTCHA + alerta de login + admin só de IP conhecido

Fecha o que faltava de **M-03** (CAPTCHA e alerta; o rate-limit já existia) e **M-02** (rota admin previsível).
Não muda o banco. Para publicar: `deploy-web.ps1` (refaz o front) e reiniciar o serviço.

## 1. CAPTCHA (Cloudflare Turnstile) depois de falhas de login

- Só aparece **depois de falhas**: na loja, a partir de 3 tentativas erradas na mesma conta (ou 6 no mesmo IP,
  somando contas); no painel admin, 2 na conta ou 3 no IP. Quem acerta de primeira nunca vê.
- Sem token válido a tentativa é recusada (HTTP 428) **antes** de conferir a senha e sem gastar o limite de
  tentativas. Efeito colateral bom: um robô sem CAPTCHA não consegue acumular falhas para travar o login do dono.
- O token vale uma vez; o site pede outro depois de cada tentativa. Se o Cloudflare não responder, falha fechado.
- Configurar: Cloudflare → Turnstile → adicionar widget (domínio `coreplugins.com.br`). Defina no ambiente
  `TURNSTILE_SITE_KEY` (pública) e `TURNSTILE_SECRET`. **Sem as duas, o CAPTCHA fica desligado** (o log avisa na subida).
  No perfil `local` já vão as chaves de teste do Cloudflare (o widget sempre passa).
- Se o Caddy mandar um `Content-Security-Policy`, libere `https://challenges.cloudflare.com` em `script-src` e `frame-src`.

## 2. Alertas de login no Discord

`SECURITY_WEBHOOK_URL` = webhook do Discord (use um canal **diferente** do de bugs). Sem ela, nada é enviado.
Avisa: login da loja/cadastro bloqueado, várias falhas (5 na conta ou 10 no IP), **senha errada numa conta ADMIN**
(já na 1ª falha), painel bloqueado, **2FA errado** (a senha foi aceita: sinal mais forte de credencial vazada),
2FA bloqueado, acesso a `/api/admin` de IP fora da lista e **todo login de admin que deu certo**. Cada tipo tem
cooldown por IP (10 min) para um ataque não virar centenas de mensagens. Só vão IP, e-mail mascarado
(`j***@gmail.com`) e contagens: nunca senha nem token.

## 3. `/api/admin/**` só de IP conhecido (duas camadas)

- **Caddy** (`deploy/admin-guard.caddy`): edite a lista de IPs e use `import admin_guard`. Quem não está na lista
  recebe 404. Também nega `;` no caminho (`/api;x=1/admin/...`: o Tomcat descarta o trecho e roteia, o Caddy não veria).
- **App**: `ADMIN_ALLOWED_IPS="203.0.113.7,198.51.100.0/24"` (IPs e/ou CIDR, IPv4/IPv6). Fora da lista: 404 no
  formato de rota inexistente, antes do login. Vazio = desligado. Lista com erro de digitação **derruba a subida**
  de propósito (melhor que ninguém entrar, ou todo mundo, sem aviso).
- IP residencial muda: se ficar de fora, edite a variável (e o Caddyfile) e reinicie/recarregue. Alternativa estável:
  Tailscale (`100.64.0.0/10` já está no exemplo) acessando o app direto pelo IP da tailnet.
- Com `TRUST_FORWARDED_FOR=true`, a porta 8080 do Spring **não pode** ficar acessível direto (qualquer um forjaria o
  `X-Forwarded-For` e furaria a lista): deixe em `127.0.0.1`/firewall.
- A rota continua `/api/admin/**` de propósito: esconder o nome rende pouco perto de não responder a quem não é você.

## 4. Testar depois de subir

```
# CAPTCHA: 3 senhas erradas seguidas na loja e a 4ª tentativa sem token deve dar 428
curl -s -XPOST https://SEU_DOMINIO/api/store/auth/login -H 'Content-Type: application/json' \
     -d '{"email":"x@x.com","password":"errada"}'          # 401 (3x) e depois 428 {"code":"captcha_required"}
# trava de IP (de um IP fora da lista): 404
curl -s -o /dev/null -w '%{http_code}\n' https://SEU_DOMINIO/api/admin/auth/login
# chave pública do CAPTCHA (rota pública, é a que o site usa)
curl -s https://SEU_DOMINIO/api/store/auth/captcha
```

---

# Atualização de segurança: trava de pagamento simulado em prod + assinatura/checksum do jar

Fecha os achados A-02 e M-01 do pentest FINAL v3.

## 1. M-01 — `payment-mode=simulated` não sobe mais em prod por acidente

Antes, um deploy sem definir `PAYMENT_MODE` subia em modo simulado calado (o default do `application.yml`),
e `/api/store/orders/{id}/simulate-pay` liberava pedidos sem pagar. Agora:

- `application-prod.yml` fixa `store.payment-mode=mercadopago` e `store.require-live-gateway=true`.
- Com `require-live-gateway=true`, o servidor **recusa subir** (o bean `PaymentGateway` lança `IllegalStateException`)
  se o modo efetivo não for `mercadopago` — mesmo que alguém sobrescreva `PAYMENT_MODE=simulated` por variável de
  ambiente no perfil `prod`.

Nada a migrar: se seu deploy já usa `PAYMENT_MODE=mercadopago` + `MP_ACCESS_TOKEN` em produção (como o README
sempre recomendou), o comportamento não muda. Se por engano **não** usava, o próximo deploy em prod vai falhar
ao subir — ajuste `PAYMENT_MODE=mercadopago` e `MP_ACCESS_TOKEN` antes de atualizar.

## 2. A-02 — assinatura do jar + checksum publicado sem login

- Novo endpoint público (sem autenticação) `GET /api/v1/loader/checksum`: SHA-256 do `corePlugins.jar` atual,
  **assinado** com a mesma chave RSA que o loader já embute. Antes, o hash só dava pra ver de dentro da Área do
  Cliente (exigindo login, e confiando no mesmo servidor que se quer auditar).
- `loader/pom.xml` ganhou um passo opcional de `jarsigner` (`jarsigner.skip=true` por padrão — build normal não
  muda). Para assinar um release: `release/gerar-keystore.sh` (uma vez, keystore fora do repo) e depois
  `release/empacotar.sh` a cada release. Anote o SHA-256 de cada versão em `release/CHECKSUMS.md`.
- Veja "Verificando a integridade do corePlugins.jar" no README para o passo a passo de quem baixa o jar.

Nada a migrar no banco. Opcional e recomendado: gerar o keystore de assinatura e assinar o próximo release.

---

# Atualização de segurança: login de admin + 2FA

Copie estas pastas por cima do seu `coreplugins/` (mesmos caminhos). Depois:

1. **Apague** o bundle antigo: `license-server/src/main/resources/static/assets/index-BeFg_o5c.js`
   (o novo é `index-Bsrwp5aQ.js`; o `index.html` já aponta para ele).
2. Recompile: `mvn clean package` (o `license-server/target/` do seu zip é da versão antiga).
3. Suba o servidor com as variáveis (a senha precisa de 12+ caracteres):
   `ADMIN_EMAIL=voce@seudominio.com ADMIN_PASSWORD='...' java -jar license-server/target/license-server-1.0.0.jar`
4. Abra `/#/admin`, entre com e-mail e senha e **cadastre o app de autenticação na hora** (primeiro login).
   Depois remova `ADMIN_PASSWORD` do ambiente.
5. O `ADMIN_TOKEN` não existe mais. Revogue qualquer cópia dele (estava em LOCAL.md, seed.* e application-local.yml).

Perdeu a senha ou o celular? Suba uma vez com `ADMIN_RESET=true` + `ADMIN_EMAIL` + `ADMIN_PASSWORD` novos.

Em produção: nunca use o perfil `local` nem `ADMIN_REQUIRE_2FA=false` (desligam o 2FA).

---

# Atualização: somente PostgreSQL (sem H2, sem arquivos)

O license-server agora guarda **tudo no PostgreSQL**: contas, pedidos, licenças, os **jars dos produtos**
(`product_jars`) e os **segredos do servidor** (`server_secrets`: par RSA e segredo das sessões). `data/`, `products/`
e o H2 deixaram de existir.

1. Suba o banco: `DB_PASSWORD='senha-forte' docker compose up -d postgres` (ou use o seu PostgreSQL via `DB_URL`/`DB_USER`/`DB_PASSWORD`).
2. **Já distribuiu loaders?** Na primeira subida, passe as chaves antigas para o servidor reaproveitá-las
   (senão ele gera um par novo e os loaders atuais deixam de aceitar o servidor):
   `SEED_RSA_PRIVATE_KEY="$(cat data/keys/private.key)" SEED_RSA_PUBLIC_KEY="$(cat data/keys/public.key)" SEED_TOKEN_SECRET="$(cat data/keys/token.secret)"`
   Depois que subiu uma vez, remova essas variáveis.
3. Reenvie os jars dos produtos pelo painel admin (ou `local/seed.sh`). Contas do H2 antigo **não** são migradas
   automaticamente.
4. Apague `license-server/data/` e `license-server/products/` depois de confirmar que tudo funciona.
5. O `pg_dump` passa a conter a chave privada: guarde backups com o mesmo cuidado.

---

# Atualização: segredos cifrados, rotação de chave e sessões revogáveis

## 1. Segredos cifrados no banco (`MASTER_KEY`)

Os segredos de `server_secrets` (pares RSA e segredo das sessões) agora são cifrados com AES-256-GCM. A chave vem **só do ambiente**.

1. Gere uma vez: `openssl rand -base64 32`. Guarde fora do repositório e fora do banco, e faça backup separado do dump.
2. Suba o servidor com `MASTER_KEY='...'`. Segredos que já estavam em texto puro são cifrados automaticamente na primeira leitura (`enc:v1:...` na coluna `secret_value`).
3. No perfil `prod` o servidor **não sobe** sem `MASTER_KEY`. Sem o perfil, ele sobe e avisa que está em texto puro (só desenvolvimento).
4. Não troque a `MASTER_KEY` depois: ainda não existe comando para recifrar, e os valores gravados com a antiga ficam ilegíveis (o servidor para com um erro claro).

## 2. Rotação de chave sem redistribuir loaders

O servidor agora mantém dois pares RSA (`rsa-keypair` = atual, `rsa-keypair-next` = próximo; o segundo é criado sozinho na próxima subida). O loader aceita várias chaves públicas no `license-public.key`, uma por linha.

1. `curl -s http://SEU-SERVIDOR/api/v1/public-keys > loader-core/src/main/resources/license-public.key` e recompile o loader. **Loaders já distribuídos só com a chave antiga não têm a "próxima"**: eles não sobrevivem a uma rotação.
2. Para rotacionar: `POST /api/admin/keys/rotate` com `{"confirm":"ROTATE"}` (sessão de admin). A "próxima" passa a assinar; uma nova "próxima" é gerada.
3. Depois da rotação, baixe `/api/v1/public-keys` de novo e use na próxima build do loader.

## 3. Sessões revogáveis

Cada conta tem um número de "versão de sessão" gravado nos tokens. Subir o número derruba todos os tokens da conta, inclusive os de outros navegadores:

- `POST /api/store/logout` (site) e `POST /api/admin/auth/logout` (painel): os botões "Sair" do front já chamam essas rotas.
- `PUT /api/store/password` com `{"currentPassword","newPassword"}`: troca a senha, revoga as sessões antigas e devolve uma sessão nova.
- `ADMIN_RESET` também revoga as sessões do admin.
- Contas de admin e de cliente são a mesma conta: sair do painel também derruba o login dela no site.
- **Todos os tokens emitidos antes desta atualização deixam de valer** (formato novo): todo mundo precisa entrar de novo uma vez.
- A coluna `session_version` é criada sozinha (`ddl-auto: update`); contas antigas valem 0.
- Recompile o front: o bundle novo é `index-VMBtw5PO.js` e o `index.html` já aponta para ele. Apague `static/assets/index-Bsrwp5aQ.js`.
