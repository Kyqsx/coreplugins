# Report de bugs — como aplicar

1. Copie as pastas `web/` e `license-server/` deste zip por cima do projeto (só entram arquivos novos/alterados).
2. Recompile o site e copie para o license-server:
   ```powershell
   cd web; npm install; npm run build
   Copy-Item -Recurse -Force dist\* ..\license-server\src\main\resources\static\
   cd ..
   mvn -pl license-server -am clean package "-Dlicense.api.url=http://127.0.0.1:8080"
   ```
3. (Opcional) aviso no Discord a cada report novo: crie um webhook no canal e suba o servidor com
   `$env:BUG_WEBHOOK_URL='https://discord.com/api/webhooks/...'`.
4. As tabelas `bug_reports` e `bug_attachments` são criadas sozinhas (`ddl-auto: update`).

Cliente: Área do Cliente > Reportar bug. Admin: painel > aba Bugs.
