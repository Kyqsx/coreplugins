# corePlots — produto CorePlugins

Plots para Rankup: mundo infinito, menus para tudo, economia detectada sozinha.

## Build
Copie esta pasta para a raiz do repositório coreplugins, adicione `<module>produto-coreplots</module>` no pom.xml raiz
e rode `mvn -pl produto-coreplots -am clean package`. Publique o jar no painel (plataforma: Spigot/Paper).
O produto é Java 17 + Spigot 1.20.4 (API moderna de geração de mundo).

## Pastas / nomes
- Pasta de dados: `plugins/corePlots/` (config.yml, **mundo.yml**, messages.yml, menus.yml)
- **Banco de dados** (seção `banco` do config.yml): `tipo: sqlite` (padrão, arquivo `database.db` na pasta do plugin, sem configurar nada) ou `tipo: mysql` (preencha a subseção `mysql`). Sem conexão o plugin não liga. As tabelas `coreplots_*` são criadas sozinhas. Os drivers já vêm no Spigot/Paper.
- Permissões: `coreplots.*` — Comando: `/plot` (aliases plots, terreno, terrenos, coreplots, cplots)
- Console: `coreplots admin reload` / `coreplots admin economia [debug]`

## Mundo
Nada é criado automaticamente. As configurações do mundo ficam no **mundo.yml** (separado do config.yml). Um admin (`coreplots.admin`) cria o mundo em `/plot` > Administração > Criar mundo
(ou `/plot admin criarmundo`). O menu tem todos os atributos de geração do PlotSquared; ao confirmar, tudo fica
gravado no banco e, a partir daí, o mundo é recarregado a cada partida. NÃO crie/importe esse mundo no Multiverse nem no bukkit.yml.
O gerador é aritmético: não há limite de distância.

| Menu | Atributo (PlotSquared) | mundo.yml |
|---|---|---|
| Geometria | `plot.size`, `road.width`, `road.offset.x`, `road.offset.z` | `tamanho-plot`, `largura-rua`, `deslocamento-x/z` |
| Alturas | `plot.height`, `road.height`, `wall.height`, `world.min_gen_height`, `world.max_gen_height` | `altura-chao`, `altura-rua`, `altura-muro`, `altura-min-geracao`, `altura-max-geracao` |
| Blocos | `plot.filling`, `plot.floor`, `road.block`, `wall.filling`, `wall.block`, `wall.block_claimed` (+ camada de superfície) | `blocos.*` |
| Opções | `plot.bedrock`, `wall.place_top_block` | `bedrock`, `topo-do-muro` |
| Bioma | `plot.biome` | `bioma` |

- Blocos aceitam **mistura com pesos** (como o BlockBucket do PlotSquared): no config `"STONE:50,ANDESITE:30,DIORITE:20"`;
  no menu, clique no item e digite o bloco no chat (`stone`, `stone brick slab` ou mistura `stone:50,andesite:50`, até 6 blocos; `nenhuma` na camada; `cancelar` desiste). Números também são digitados no chat.
- **Editar depois de criado:** `/plot` > Administração > Editar mundo (mesmos menus). Duas formas de aplicar:
  *só chunks novos* (o que já foi gerado fica) ou *aplicar e regenerar* (reescreve o já gerado em fatias por tick;
  terrenos com dono nunca são tocados). Tamanho/rua/deslocamento só mudam sem terrenos com dono e sempre regeneram.
  Mudar alturas com terrenos com dono pode deixar a construção deles desalinhada da rua nova.
- O mundo.yml só dá os valores **iniciais** do menu. Depois de criado, o mundo usa o que está no banco.
- Mundos criados por versões anteriores continuam iguais e são migrados sozinhos para o formato novo no primeiro start.
- Fora do escopo desta versão (dependem de WorldEdit/schematics no PlotSquared): `plot.schematic`, `road.schematic`,
  `world.component_below_bedrock`, tipos de terreno vanilla (`terrain`/`type` PARTIAL/AUGMENTED).

- Versões antigas tinham a seção `mundo:` dentro do config.yml: ela agora é ignorada (o plugin avisa no console). Passe os valores para o mundo.yml, sem o `mundo:` na frente. Os mundos já criados não mudam, pois ficam gravados no banco.
- `/plot admin reload` relê o mundo.yml (nome e gamerules só valem após reiniciar).

## Economia
`economia.fonte: auto` tenta o produto coreEconomias (várias moedas, por reflexão) e cai no Vault.
Escolha a moeda em `/plot` > Administração, ou em `economia.moeda`.
A ponte com o coreEconomias usa o mesmo contrato do coreSpawners (getService/getCurrencies). Se algo falhar, `/plot admin economia debug` mostra o motivo de cada fonte.

## Mesclar, borda e parede

- `/plot mesclar [norte|sul|leste|oeste]` junta o terreno a um vizinho do mesmo dono (sem argumento abre o menu). A rua entre eles vira terreno e o muro passa a contornar o conjunto. `/plot separar [direção]` desfaz (a rua volta ao original; geradores/entidades que estavam nela são removidos).
- Terrenos mesclados não podem ser limpos, abandonados nem vendidos: separe antes.
- `/plot borda <bloco>` troca o bloco de cima do muro; `/plot parede <bloco|padrao>` troca o enchimento do muro (visível da altura do chão até `altura-muro`).
- `recursos.mesclar`, `recursos.borda` e `recursos.parede` no config.yml (ou no menu Administração) ligam/desligam cada recurso. Permissão: `coreplots.mesclar`. Preço: `economia.precos.mesclar`. Limite: `mesclar.max-terrenos`.
- Ao limpar/abandonar/separar, os geradores do coreSpawners naquela área são removidos. Exige o coreSpawners atualizado.

## Permissões

Mesmo modelo do coreEconomias: **ninguém tem as permissões de jogador por padrão**, é preciso conceder. Admin (`coreplots.admin`, padrão OP) tem tudo.

- `coreplots.player` — pacote que libera `use`, `claim`, `casa`, `visitar`, `info`, `mercado` e `gerenciar`.
- `coreplots.gerenciar` — atalho: pessoas, flags, bioma, borda, parede, mesclar, separar, limpar, abandonar, vender, definircasa.
- Nós avulsos: `coreplots.use`, `claim`, `casa`, `definircasa`, `visitar`, `info`, `pessoas`, `flags`, `bioma`, `borda`, `parede`, `mesclar`, `separar`, `limpar`, `abandonar`, `vender`, `mercado`.
- `coreplots.gratis`, `coreplots.limite.ilimitado`, `coreplots.limite.<n>` — extras (ninguém por padrão).
- `coreplots.admin` e `coreplots.admin.<reload|economia|criarmundo|definirdono|remover|ir|recursos|permissoes>`, `coreplots.admin.bypass` — padrão OP.

LuckPerms: `/lp group default permission set coreplots.player true`; negar algo: `/lp group novato permission set coreplots.vender false`.

## Menus e cabeças personalizadas
Todos os menus ficam em `menus.yml` (título, linhas, slot, material, nome e lore), no mesmo estilo do coreSpawners/coreEconomias.
O `material` aceita o nome de um material, `head:<jogador>`, ou uma textura: `texture:http://textures.minecraft.net/texture/<hash>`,
`texture:<hash>` ou `texture:<base64>` (também vale colar a URL direto). Textura inválida mostra a cabeça padrão.
Exemplo (já usado no botão "Pessoas"): `material: 'texture:http://textures.minecraft.net/texture/2697feadbb30fccea4324c8d798acf3dd213650a5b8d66024c730aa2d9939556'`.
Apague o `menus.yml` do servidor para gerar o novo.

## Vários mundos
Em `/plot` > Administração > **Mundos de terrenos** o admin cria mundos com nome (2 a 24 caracteres: letras minúsculas, números, `-` e `_`; até 10).
Todos são carregados, mas **só um é o ativo**: é nele que os jogadores adquirem terrenos (`/plot auto`, `adquirir`...). Os outros servem para teste.
- **Criar**: botão "Novo mundo" > digite o nome no chat > ajuste a geração > "Criar mundo". O primeiro mundo criado já fica ativo.
- **Ativar**: dentro do mundo, "Tornar ativo". Só troca se o ativo atual estiver sem terrenos com dono.
- **Editar**: os mesmos ajustes de geração, aplicados só aos chunks novos ou regenerando.
- **Deletar**: descarrega o mundo, apaga a pasta e os valores no banco. Se for o mundo ativo, os terrenos dele também são apagados (pede confirmação).
- **Ir até o mundo**: teleporta o admin para o cruzamento central.
Mundos de versões antigas (um só) são migrados sozinhos, mantendo o nome do `mundo.yml`, e ficam como o mundo ativo.

## Venda de terrenos

- `/plot vender` abre o menu: clique em **Economia** para abrir a lista (cada moeda do coreEconomias e o Vault, detectados sozinhos) e em **Valor** para digitar no chat; depois confirme para colocar o terreno à venda.
- Por comando: `/plot vender <preço> [economia]`.
- Cada terreno guarda a economia em que foi anunciado (coluna `sale_currency`, criada automaticamente); o comprador paga e o vendedor recebe nela.

## Regras (flags) dos terrenos

Menu do terreno > Regras, ou `/plot flag <regra> <on|off>`: `pvp`, `dano`, `fome`, `explosoes`, `fogo`, `mob-grief`, `pisoteio`, `redstone`, `crescimento`, `folhas`, `derretimento`, `interacao-visitantes`, `fechado`. Valores iniciais em `flags-padrao` no config.yml.

O spawn natural de mobs não é mais uma regra por terreno: fica desligado em todo o mundo (`mobs-naturais: false`); só nascem mobs de gerador (spawner, coreSpawners), ovos e comandos.
