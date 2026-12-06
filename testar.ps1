# testar.ps1  ->  .\testar.ps1 -Versao 1.20.4 -Jar C:\dev\Informatica\coreplugins\loader\target\corePlugins.jar
param(
  [Parameter(Mandatory)][ValidateSet('1.8.8','1.12.2','1.13.2','1.16.5','1.20.4','1.21')][string]$Versao,
  [Parameter(Mandatory)][string]$Jar
)

$base = 'C:\Users\kaiqu\OneDrive\Documentos\CorePlugins'

# versões de Java aceitas por servidor, da preferida pra menos preferida
$aceitas = @{
  '1.8.8'  = @(8)
  '1.12.2' = @(8)
  '1.13.2' = @(8)
  '1.16.5' = @(11, 8, 17)
  '1.20.4' = @(17, 21)
  '1.21'   = @(21)
}

# procura java.exe nas pastas comuns e descobre a versão de cada um
$raizes = @(
  "$env:ProgramFiles\Java", "$env:ProgramFiles\Eclipse Adoptium", "$env:ProgramFiles\Microsoft",
  "$env:ProgramFiles\Zulu", "$env:ProgramFiles\Amazon Corretto", "$env:ProgramFiles\BellSoft",
  "$env:ProgramFiles\Android\Android Studio\jbr", "$env:LOCALAPPDATA\Programs\Eclipse Adoptium",
  "${env:ProgramFiles(x86)}\Java", $env:JAVA_HOME
) | Where-Object { $_ -and (Test-Path $_) }

$javas = @{}
foreach ($r in $raizes) {
  Get-ChildItem $r -Recurse -Filter java.exe -ErrorAction SilentlyContinue | ForEach-Object {
    $saida = & $_.FullName -version 2>&1 | Select-Object -First 1
    if ("$saida" -match 'version "(\d+)(?:\.(\d+))?') {
      $maior = [int]$Matches[1]; if ($maior -eq 1) { $maior = [int]$Matches[2] }
      if (-not $javas.ContainsKey($maior)) { $javas[$maior] = $_.FullName }
    }
  }
}
# o "java" do PATH também conta
$noPath = Get-Command java -ErrorAction SilentlyContinue
if ($noPath) {
  $saida = & $noPath.Source -version 2>&1 | Select-Object -First 1
  if ("$saida" -match 'version "(\d+)(?:\.(\d+))?') {
    $maior = [int]$Matches[1]; if ($maior -eq 1) { $maior = [int]$Matches[2] }
    if (-not $javas.ContainsKey($maior)) { $javas[$maior] = $noPath.Source }
  }
}

Write-Host "Javas encontrados: $(($javas.Keys | Sort-Object) -join ', ')"
$escolhido = $null
foreach ($v in $aceitas[$Versao]) { if ($javas.ContainsKey($v)) { $escolhido = $javas[$v]; break } }
if (-not $escolhido) {
  Write-Host "Nenhum Java compatível com $Versao. Precisa de: $($aceitas[$Versao] -join ' ou ')." -ForegroundColor Red
  exit 1
}
Write-Host "Usando: $escolhido"

$pasta = Join-Path $base "$Versao Server"
New-Item -ItemType Directory -Force (Join-Path $pasta 'plugins') | Out-Null
Copy-Item $Jar (Join-Path $pasta 'plugins\corePlugins.jar') -Force

$servidor = Get-ChildItem $pasta -Filter *.jar | Select-Object -First 1
if (-not $servidor) { Write-Host "Não achei o jar do servidor em $pasta" -ForegroundColor Red; exit 1 }
Push-Location $pasta
& $escolhido -Xmx1G -jar $servidor.Name nogui
Pop-Location