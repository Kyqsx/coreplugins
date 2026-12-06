$root = 'C:\dev\Informatica\coreplugins'
$vps  = 'deploy@189.24.31.69'

Set-Location "$root\web"
npm run build
if ($LASTEXITCODE) { throw 'falhou o build do front' }

Remove-Item "$root\license-server\src\main\resources\static\*" -Recurse -Force
Copy-Item .\dist\* "$root\license-server\src\main\resources\static\" -Recurse

Set-Location $root
mvn -pl license-server -am clean package -DskipTests
if ($LASTEXITCODE) { throw 'falhou o build do license-server' }

scp license-server\target\license-server-1.0.0.jar "${vps}:/opt/coreplugins/license-server.jar.new"
if ($LASTEXITCODE) { throw 'falhou o envio' }
ssh -t $vps "mv /opt/coreplugins/license-server.jar.new /opt/coreplugins/license-server.jar && sudo systemctl restart coreplugins"