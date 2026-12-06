# coreMinas (produto CorePlugins)

Minas com reset automático para Spigot/Paper **1.8.x até 1.21.x**. O mesmo jar roda no servidor da mina (`modo: MINA`)
e no spawn (`modo: SPAWN`). **Toda a configuração das minas é feita por menu.**

## Instalação no repositório coreplugins
1. Copie esta pasta para a raiz do repositório como `produto-coreminas`.
2. No `pom.xml` da raiz: `<module>produto-coreminas</module>`.
3. `mvn -pl produto-coreminas -am clean package` -> `produto-coreminas/target/produto-coreminas-1.0.0.jar`.
4. Painel admin -> Produtos -> enviar o jar. Marque o plugin nos dois servidores.
5. `PlayerPoints` agora é softdepend: confirme que está no `softdepend` do `plugin.yml` do loader (como no coreSpawners).

Pasta de dados: `plugins/coreMinas/` (antes era `plugins/Minas/`; mova a pasta `minas/` se já tinha minas).

## Configurar uma mina (`/minaadmin`)
1. `/minaadmin` -> **Criar mina** (digite o nome no chat).
2. **Região (machado)**: botão esquerdo entrega o machado da mina; clique esquerdo num bloco = pos1, direito = pos2
   (igual ao WorldEdit). Botão direito no menu limpa as posições. O machado é de ouro por padrão
   (`machado.material` no `config.yml`); depois de clicar nesse botão, qualquer machado desse material define pos1/pos2 da mina
   (vale até você pedir outra mina ou sair). Alternativa: `/minaadmin pos1|pos2 [mina]` usa o bloco onde você está.
3. **Spawn**: esquerdo define onde você está, direito leva você até ele.
4. **Blocos**: pegue o bloco no inventário, clique em **Adicionar bloco** e depois clique no bloco no seu inventário.
   Abre a edição dele: chance em % (±1 e ±0,1, ou digitada no chat), preço (digitado no chat) e remover.
   Se a soma das chances não for 100, o reset usa a proporção entre elas (o menu mostra a "chance real").
5. **Moeda**: lista as economias detectadas; `Automática` usa `coins` do coreEconomias. Essa é a moeda principal da mina.
   **Várias economias:** no menu do bloco, o botão **Economias extras** lista as economias detectadas; esquerdo define quanto o
   bloco paga naquela economia (digitado no chat, 0 remove), direito remove. Cada bloco quebrado paga a moeda da mina **e**
   todas as extras dele, com Fortuna e Multiplicador valendo para todas. Precisa da venda automática ligada. No arquivo da mina
   fica `MATERIAL:data;chance;preco;gems=2.5;vault=10`.
6. Também no menu da mina: ícone (mesmo esquema de clicar no item do inventário), nome de exibição, permissão,
   venda automática, manutenção, tempo e porcentagem de reset, prioridade, nível, resetar agora e remover.

## Picareta customizada (`picareta.yml`)
Quem chega na mina pelo `/mina ir` (ou pelo menu `/mina`) recebe a **picareta customizada**: inquebrável, não pode ser largada
nem guardada em baú, e volta ao renascer. O progresso (nível, energia, blocos e encantamentos) fica no banco, por jogador.
- **Nível e energia:** cada bloco quebrado dá energia; ao completar a barra a picareta sobe de nível e ganha +1 nível num
  encantamento sorteado (`energia.encantamento-aleatorio`).
- **Evoluir:** botão direito na picareta abre o menu. Esquerdo = +1, direito = +10, shift ou Q = o máximo que der.
  Custo do nível N = `custo-base + (N-1) x custo-por-nivel`.
- **Moeda da evolução:** `picareta.moeda` no `picareta.yml`. `blocos` (padrão) = cada bloco minerado vale 1; ou o id de uma
  economia detectada (`coins`, `gems`, `vault`, `playerpoints`, `auto`...; veja `/minaadmin economias`). Cada encantamento pode
  ter a sua própria com `moeda: id` dentro dele. A moeda precisa saber consultar saldo e cobrar: Vault e PlayerPoints sabem; no
  coreEconomias o plugin procura os métodos `remove`/`get` do serviço por nome, e se não achar avisa no console com a lista de
  métodos que existem (aí a picareta não cobra naquela moeda e mostra a mensagem `moeda-indisponivel`).
- **Encantamentos:** `Eficiencia` (encantamento de eficiência do Minecraft), `Fortuna` (+% nos ganhos e drops),
  `Multiplicador` (+% nos ganhos) e os de área, que sorteiam a chance (nível x `chance-por-nivel`) a cada bloco quebrado
  e só quebram blocos dentro da mina:
  `Explosao` (cubo ao redor), `Laser` (linha reta na direção do olhar), `Esfera`, `Destruidor` (cubo grande),
  `Nuclear` (a camada inteira da mina na altura do bloco), `Furadeira` (coluna para baixo), `Linear` (linha horizontal de
  lado a lado) e `X` (as duas diagonais no plano à frente do jogador). Tamanhos, chances e o limite de blocos extras por
  quebra (`efeitos.limite-blocos`) ficam em `efeitos:`. Ajuste custos, máximos e nível exigido em `picareta.yml`; apague os
  que não quiser. O pagamento dos blocos de uma quebra em área é somado e feito de uma vez.
- **Atualizando:** (as minas antigas continuam valendo: o formato do bloco só ganhou campos opcionais.)
- **Atualizando o picareta.yml:** se o servidor já tem um `picareta.yml` na pasta de dados, ele não ganha os novos encantamentos sozinho:
  apague-o (gera o novo) ou copie as seções `efeitos`, `encantamentos` e `menu.slots` do arquivo do jar.
- A 1ª linha da descrição da picareta (`Inquebrável ∞`) é como o plugin a reconhece: não coloque placeholders nela.
- `/minaadmin picareta [jogador]` entrega (ou repõe) a picareta. `/minaadmin reload` relê o `picareta.yml`.

## Recompensas ao quebrar (`recompensas.yml`, formato do yMinas)
As recompensas são **criadas no `recompensas.yml`**, dentro de `Recompensas:` (`Reco1`, `Reco2`...); no arquivo/menu da mina
só ficam o nome e a chance (%) por bloco quebrado (`recompensas: ['Reco1;0.5']`). Cada recompensa tem 4 blocos:
- `Preview`: o item que aparece nos menus de admin.
- `Item`: o item dado ao jogador. **Só é dado se `Command.Use` estiver `false`.**
- `Mensagens`: `Title`, `Actionbar` e `Chat` (lista de linhas). Cada um pode ficar vazio (`''` / `[]`).
- `Command`: `Use`, `PlaceholderAmount`, `MultiplyPlaceholder` e `List` (comandos rodados no console, só com `Use: true`).

Campos de item (Preview e Item): `CustomSkull` + `URL`, `ID` (nome do material; número só até a 1.12), `Data`, `Name`, `Amount`,
`Lore` e `Enchants` (`'NOME:nível'`). Placeholders: `{player}`, `{mina}`, `{recompensa}` e, nos comandos, `{amount}`.
Title e Actionbar funcionam do 1.8.x ao 1.21.x (API nova quando existe, pacote do servidor nas versões antigas).
`{amount}` vale `PlaceholderAmount`; a multiplicação pela quantidade acumulada (`MultiplyPlaceholder`) só passa a valer com o armazém.
No menu da mina: **Recompensas** -> adicionar da lista (chance inicial 1%), ajustar a chance (±1% e ±0,1%) ou remover.
`/minaadmin reload` relê o `recompensas.yml`.
**Atualizando de uma versão anterior:** o formato mudou (antes era `tipo: COMANDO/ITEM` na raiz). Apague o `recompensas.yml`
da pasta de dados para gerar o novo e refaça os nomes nas minas (as recompensas antigas aparecem como inexistentes).

## Economias (detecção automática)
Moedas do **coreEconomias** (todas, inclusive as criadas depois), Vault e PlayerPoints são detectados sozinhos (refeito a cada 5 s).
Sem coreEconomias, usa Vault/PlayerPoints. `/minaadmin economias` mostra o que foi detectado.
Se a venda automática está desligada ou não há economia, o bloco cai no inventário.

## Comandos e permissões
- `/mina` (menu), `/mina ir <mina>`, `/mina sair`, `/mina lista` - `coreminas.use` (padrão: todos)
- `/minaadmin` (menu), `/minaadmin <mina>`, `/minaadmin economias`, `/minaadmin reload` - `coreminas.admin` (op)
- `coreminas.bypass`: entrar em mina em manutenção e construir dentro da região (criativo)

## config.yml (só ajustes do servidor)
`modo`, `servidor`, `saida`, `banco`, `catalogo`, `teleporte`, `reset`, `debug-mode`.

## menus.yml e messages.yml
- `menus.yml`: títulos, nomes e descrições dos itens de todos os menus (`/mina`, `/minaadmin`) e o item do machado.
- `messages.yml`: só as mensagens de chat.
- Ambos são recarregados com `/minaadmin reload`; chaves apagadas voltam ao padrão do jar.

## Não tem ainda
Redis, classes, skins, filtro, boosters, top, hologramas e anti-nuker.
Não foi compilado com Maven nem testado em servidor real.
Armazém de recompensas, `{amount}` acumulado, resumo no chat e sorteio em duas etapas (LuckyBlock) ainda não existem.
