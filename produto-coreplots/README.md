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

Cada ação tem a sua (padrão: jogadores `true`, admin `op`). `coreplots.gerenciar` continua existindo como atalho que concede todas as de gerenciar o próprio terreno.

| Ação | Permissão |
|---|---|
| Abrir /plot e menus | `coreplots.use` |
| Adquirir (/plot adquirir, auto) | `coreplots.claim` |
| Ir para o terreno / definir ponto | `coreplots.casa` / `coreplots.definircasa` |
| Visitar / ver info | `coreplots.visitar` / `coreplots.info` |
| Confiar, membro, negar, remover, expulsar | `coreplots.pessoas` |
| Flags / bioma | `coreplots.flags` / `coreplots.bioma` |
| Borda / parede | `coreplots.borda` / `coreplots.parede` |
| Mesclar / separar | `coreplots.mesclar` / `coreplots.separar` |
| Limpar / abandonar | `coreplots.limpar` / `coreplots.abandonar` |
| Vender e cancelar venda | `coreplots.vender` |
| Mercado (ver e comprar) | `coreplots.mercado` |
| Sem preço / sem limite | `coreplots.gratis` / `coreplots.limite.ilimitado` |
| Admin | `coreplots.admin` (menu) e `coreplots.admin.<reload|economia|criarmundo|definirdono|remover|ir|recursos|permissoes>` |
| Construir/entrar em qualquer terreno | `coreplots.admin.bypass` |

Atenção: `coreplots.adquirir` foi renomeada para `coreplots.claim`.

`/plot admin permissoes` lista todas as permissões do plugin e mostra se você tem cada uma (e se estão registradas no servidor).
