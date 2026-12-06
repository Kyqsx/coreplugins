package br.com.coreplugins.minas;

import br.com.coreplugins.minas.economia.Provedor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Toda a configuração das minas é feita aqui, por menus (modo MINA): lista de minas, menu da mina,
 * blocos, moeda e remoção. Textos digitados (nome, permissão, preço, chance) são pedidos no chat.
 *
 * <p>Posições: o botão do menu entrega o machado (veja {@link MachadoListener}). Blocos e ícone: o admin
 * clica na opção do menu e depois clica no item do próprio inventário, o mesmo esquema do coreSpawners.</p>
 *
 * <p>O menu é reconhecido pelo InventoryHolder e o evento não usa InventoryEvent#getView (mudou de classe
 * para interface na 1.21 e quebraria em runtime um jar compilado contra a API 1.8.8).</p>
 */
final class MenuAdmin implements Listener {

    private interface Clique {
        void rodar(Player p, ClickType tipo);
    }

    /** O que o próximo clique no inventário do jogador significa. */
    private enum Selecao {
        NENHUMA, ICONE, BLOCO
    }

    private enum Tipo {
        CRIAR, DISPLAY, PERMISSAO, PRECO, PRECO_EXTRA, CHANCE
    }

    private static final class Pergunta {
        final Tipo tipo;
        final String mina;
        final String extra;

        Pergunta(Tipo tipo, String mina, String extra) {
            this.tipo = tipo;
            this.mina = mina;
            this.extra = extra;
        }
    }

    private static final class Holder implements InventoryHolder {
        final String tipo;
        final String mina;
        final String extra;
        final int pagina;
        final Selecao selecao;
        final Map<Integer, Clique> acoes = new HashMap<Integer, Clique>();
        Inventory inv;

        Holder(String tipo, String mina, String extra, int pagina, Selecao selecao) {
            this.tipo = tipo;
            this.mina = mina;
            this.extra = extra;
            this.pagina = pagina;
            this.selecao = selecao;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    /** Chance (%) inicial de um bloco recém-adicionado. */
    private static final double CHANCE_PADRAO = 10D;
    private static final double CHANCE_MAXIMA = 100D;
    private static final double CHANCE_MINIMA = 0.01D;
    private static final double PRECO_MAXIMO = 1.0E12;

    private final MinasProduct plugin;
    private final Map<UUID, Pergunta> perguntas = new ConcurrentHashMap<UUID, Pergunta>();

    MenuAdmin(MinasProduct plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ utilidades

    /** Mensagens de chat (messages.yml). */
    private Mensagens ms() {
        return plugin.mensagens();
    }

    /** Textos dos menus (menus.yml). */
    private Mensagens mn() {
        return plugin.menus();
    }

    private Holder novo(String tipo, String mina, String extra, int pagina, Selecao selecao, int tamanho,
                        String titulo) {
        Holder h = new Holder(tipo, mina, extra, pagina, selecao);
        if (titulo.length() > 32) { // limite do título nas versões antigas
            titulo = titulo.substring(0, 32);
        }
        h.inv = Bukkit.createInventory(h, tamanho, titulo);
        return h;
    }

    private void colocar(Holder h, int slot, ItemStack item, Clique acao) {
        if (slot < 0 || slot >= h.inv.getSize()) {
            return;
        }
        h.inv.setItem(slot, item);
        if (acao != null) {
            h.acoes.put(slot, acao);
        }
    }

    /** Botão com nome e descrição vindos do messages.yml ({chave}.nome e {chave}.lore). */
    private ItemStack botao(Material material, int data, int quantidade, String chave, String... pares) {
        ItemStack item = Compat.item(material, data);
        item.setAmount(Math.max(1, Math.min(64, quantidade)));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(mn().texto(chave + ".nome", pares));
            meta.setLore(mn().lista(chave + ".lore", pares));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack botao(Material material, String chave, String... pares) {
        return botao(material, 0, 1, chave, pares);
    }

    private Mina mina(Player p, String nome) {
        Mina m = plugin.minas().get(nome);
        if (m == null) {
            ms().enviar(p, "mina-nao-existe", "{mina}", nome);
            p.closeInventory();
        }
        return m;
    }

    private static String bonito(Mina m) {
        return m.display == null || m.display.isEmpty() ? m.nome : m.display;
    }

    private static String ligado(boolean v) {
        return v ? "&aligado" : "&cdesligado";
    }

    private ItemStack iconeDa(Mina m) {
        Compat.MatData md = Compat.parse(m.icone);
        Material material = md == null ? Material.STONE : md.material;
        return Compat.item(material, m.iconeData);
    }

    private String moedaTexto(Mina m) {
        Provedor p = plugin.economias().get(m.moeda);
        boolean auto = m.moeda == null || m.moeda.isEmpty() || m.moeda.equalsIgnoreCase("auto");
        if (p == null) {
            return auto ? mn().texto("admin.moeda-nenhuma") : mn().texto("admin.moeda-indisponivel", "{moeda}", m.moeda);
        }
        return auto ? mn().texto("admin.moeda-auto", "{moeda}", p.id()) : Compat.cor("&f" + p.id());
    }

    private String precoTexto(Mina m, double preco) {
        Provedor p = plugin.economias().get(m.moeda);
        if (p != null) {
            try {
                return p.formatar(preco);
            } catch (Throwable ignored) {
                // cai para o número simples
            }
        }
        return Compat.numero(preco);
    }

    private String precoExtraTexto(String id, double preco) {
        Provedor p = plugin.economias().get(id);
        if (p != null) {
            try {
                return p.formatar(preco);
            } catch (Throwable ignored) {
                // cai para o número simples
            }
        }
        return Compat.numero(preco) + " " + id;
    }

    private String chaveBloco(Mina.Bloco b) {
        return b.material.name() + ":" + b.data;
    }

    /** Impede mexer na região ou nos blocos enquanto o reset está rodando (ele lê esses dados a cada tick). */
    private boolean resetando(Player p, Mina m) {
        if (m.resetando) {
            ms().enviar(p, "mina-resetando", "{mina}", m.nome);
            return true;
        }
        return false;
    }

    private void salvar(Player p, Mina m) {
        if (!plugin.minas().tentarSalvar(m)) {
            ms().enviar(p, "erro-salvar");
        }
    }

    // ------------------------------------------------------------------ entradas usadas pelo comando

    /** Abre a lista de minas. */
    void abrir(Player p) {
        abrirLista(p, 0);
    }

    /** Abre direto o menu de uma mina. */
    void abrirDaMina(Player p, String nome) {
        abrirMina(p, nome, Selecao.NENHUMA);
    }

    // ------------------------------------------------------------------ lista de minas

    void abrirLista(Player p, int pagina) {
        List<Mina> todas = new ArrayList<Mina>(plugin.minas().todas());
        Collections.sort(todas, new Comparator<Mina>() {
            @Override
            public int compare(Mina a, Mina b) {
                return a.nome.compareToIgnoreCase(b.nome);
            }
        });
        int porPagina = 45;
        int paginas = Math.max(1, (todas.size() + porPagina - 1) / porPagina);
        final int atual = Math.max(0, Math.min(pagina, paginas - 1));
        Holder h = novo("lista", "", "", atual, Selecao.NENHUMA, 54, mn().texto("admin.lista.titulo"));

        for (int i = 0; i < porPagina && atual * porPagina + i < todas.size(); i++) {
            final Mina m = todas.get(atual * porPagina + i);
            ItemStack item = iconeDa(m);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(Compat.cor(bonito(m)));
                meta.setLore(mn().lista("admin.lista.mina.lore",
                        "{mina}", m.nome,
                        "{status}", mn().texto(m.pronta() ? "admin.pronta" : "admin.nao-pronta"),
                        "{volume}", String.valueOf(m.volume()),
                        "{blocos}", String.valueOf(m.blocos.size()),
                        "{moeda}", moedaTexto(m),
                        "{mundo}", m.mundo == null ? "-" : m.mundo));
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                item.setItemMeta(meta);
            }
            colocar(h, i, item, new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirMina(pl, m.nome, Selecao.NENHUMA);
                }
            });
        }

        colocar(h, 49, botao(Compat.material("EMERALD"), "admin.lista.criar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                perguntar(pl, new Pergunta(Tipo.CRIAR, "", ""), "pergunta-criar");
            }
        });
        colocar(h, 48, botao(Compat.material("GOLD_INGOT"), "admin.lista.economias",
                "{lista}", economiasResumo()), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                plugin.economias().rescan();
                abrirLista(pl, atual);
            }
        });
        if (atual > 0) {
            colocar(h, 45, botao(Compat.material("ARROW"), "admin.anterior"), new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirLista(pl, atual - 1);
                }
            });
        }
        if (atual < paginas - 1) {
            colocar(h, 53, botao(Compat.material("ARROW"), "admin.proxima"), new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirLista(pl, atual + 1);
                }
            });
        }
        p.openInventory(h.inv);
    }

    private String economiasResumo() {
        List<Provedor> todas = plugin.economias().todas();
        if (todas.isEmpty()) {
            return mn().texto("admin.moeda-nenhuma");
        }
        StringBuilder sb = new StringBuilder();
        for (Provedor e : todas) {
            if (sb.length() > 0) {
                sb.append("&7, ");
            }
            sb.append("&f").append(e.id());
        }
        return Compat.cor(sb.toString());
    }

    // ------------------------------------------------------------------ menu da mina

    void abrirMina(Player p, String nome, Selecao selecao) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        Holder h = novo("mina", n, "", 0, selecao, 45, mn().texto("admin.mina.titulo", "{mina}", n));

        // informações
        ItemStack info = iconeDa(m);
        ItemMeta im = info.getItemMeta();
        if (im != null) {
            im.setDisplayName(Compat.cor(bonito(m)));
            im.setLore(mn().lista("admin.mina.info.lore",
                    "{mina}", n,
                    "{status}", mn().texto(m.pronta() ? "admin.pronta" : "admin.nao-pronta"),
                    "{pct}", String.format(Locale.ROOT, "%.1f", m.pct()),
                    "{reset}", Compat.tempo(Math.max(0L, (m.proximoReset - System.currentTimeMillis()) / 1000L))));
            im.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            info.setItemMeta(im);
        }
        colocar(h, 4, info, null);

        // machado (pos1 e pos2)
        colocar(h, 10, botao(MachadoListener.tipo(plugin), "admin.mina.machado",
                "{pos1}", Mina.posTexto(m.pos1), "{pos2}", Mina.posTexto(m.pos2),
                "{volume}", String.valueOf(m.volume()), "{mundo}", m.mundo == null ? "-" : m.mundo),
                new Clique() {
                    @Override
                    public void rodar(Player pl, ClickType tipo) {
                        if (tipo.isRightClick()) {
                            if (resetando(pl, m)) {
                                return;
                            }
                            m.pos1 = null;
                            m.pos2 = null;
                            salvar(pl, m);
                            ms().enviar(pl, "posicoes-limpas", "{mina}", n);
                            abrirMina(pl, n, Selecao.NENHUMA);
                            return;
                        }
                        plugin.machado().armar(pl, m.nome);
                        Map<Integer, ItemStack> sobra = pl.getInventory().addItem(plugin.machado().criar(m));
                        for (ItemStack it : sobra.values()) {
                            pl.getWorld().dropItemNaturally(pl.getLocation(), it);
                        }
                        ms().enviar(pl, "machado-entregue", "{mina}", n);
                        pl.closeInventory();
                    }
                });

        // spawn
        colocar(h, 11, botao(Compat.material("ENDER_PEARL"), "admin.mina.spawn",
                "{spawn}", mn().texto(m.temSpawn ? "admin.definido" : "admin.nao-definido")),
                new Clique() {
                    @Override
                    public void rodar(Player pl, ClickType tipo) {
                        if (tipo.isRightClick()) {
                            plugin.catalogo().teleportar(pl, m);
                            return;
                        }
                        if (m.mundo != null && !m.mundo.equals(pl.getWorld().getName())) {
                            ms().enviar(pl, "spawn-mundo-diferente", "{mundo}", m.mundo);
                            return;
                        }
                        org.bukkit.Location l = pl.getLocation();
                        m.temSpawn = true;
                        m.sx = l.getX();
                        m.sy = l.getY();
                        m.sz = l.getZ();
                        m.yaw = l.getYaw();
                        m.pitch = l.getPitch();
                        if (m.mundo == null) {
                            m.mundo = l.getWorld().getName();
                        }
                        salvar(pl, m);
                        ms().enviar(pl, "spawn-definido", "{mina}", n);
                        abrirMina(pl, n, Selecao.NENHUMA);
                    }
                });

        // blocos
        colocar(h, 12, botao(Compat.material("DIAMOND_ORE"), "admin.mina.blocos",
                "{blocos}", String.valueOf(m.blocos.size())), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirBlocos(pl, n, 0, Selecao.NENHUMA);
            }
        });

        // resetar agora
        colocar(h, 13, botao(Compat.material("TNT"), "admin.mina.resetar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                if (!m.pronta()) {
                    ms().enviar(pl, "mina-nao-pronta", "{mina}", n);
                    return;
                }
                if (resetando(pl, m)) {
                    return;
                }
                ms().enviar(pl, "resetando", "{mina}", n);
                plugin.minas().resetar(m);
                pl.closeInventory();
            }
        });

        // moeda
        colocar(h, 14, botao(Compat.material("GOLD_INGOT"), "admin.mina.moeda", "{moeda}", moedaTexto(m)),
                new Clique() {
                    @Override
                    public void rodar(Player pl, ClickType tipo) {
                        abrirMoeda(pl, n);
                    }
                });

        // venda automática
        colocar(h, 15, botao(Compat.material(m.vendaAutomatica ? "EMERALD_BLOCK" : "REDSTONE_BLOCK"),
                "admin.mina.venda", "{estado}", Compat.cor(ligado(m.vendaAutomatica))), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                m.vendaAutomatica = !m.vendaAutomatica;
                salvar(pl, m);
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });

        // manutenção
        colocar(h, 16, botao(Compat.material(m.manutencao ? "REDSTONE_BLOCK" : "EMERALD_BLOCK"),
                "admin.mina.manutencao", "{estado}", Compat.cor(ligado(m.manutencao))), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                m.manutencao = !m.manutencao;
                salvar(pl, m);
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });

        // nome de exibição
        colocar(h, 19, botao(Compat.material("OAK_SIGN", "SIGN"), "admin.mina.display",
                "{display}", Compat.cor(bonito(m))), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                perguntar(pl, new Pergunta(Tipo.DISPLAY, n, ""), "pergunta-display");
            }
        });

        // ícone (clica na opção e depois no item do inventário)
        boolean escolhendo = selecao == Selecao.ICONE;
        ItemStack icone = botao(iconeDa(m).getType(), m.iconeData, 1,
                escolhendo ? "admin.mina.icone-escolhendo" : "admin.mina.icone");
        colocar(h, 20, icone, new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                boolean ligar = selecao != Selecao.ICONE;
                if (ligar) {
                    ms().enviar(pl, "selecione-icone");
                }
                abrirMina(pl, n, ligar ? Selecao.ICONE : Selecao.NENHUMA);
            }
        });

        // permissão
        colocar(h, 21, botao(Compat.material("PAPER"), "admin.mina.permissao",
                "{permissao}", m.permissao.isEmpty() ? "-" : m.permissao), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                if (tipo.isRightClick()) {
                    m.permissao = "";
                    salvar(pl, m);
                    abrirMina(pl, n, Selecao.NENHUMA);
                    return;
                }
                perguntar(pl, new Pergunta(Tipo.PERMISSAO, n, ""), "pergunta-permissao");
            }
        });

        // tempo de reset
        colocar(h, 22, botao(Compat.material("CLOCK", "WATCH"), "admin.mina.tempo",
                "{tempo}", Compat.tempo(m.tempoReset), "{segundos}", String.valueOf(m.tempoReset)),
                new Clique() {
                    @Override
                    public void rodar(Player pl, ClickType tipo) {
                        int passo = tipo.isShiftClick() ? 300 : 30;
                        int novo = m.tempoReset + (tipo.isRightClick() ? -passo : passo);
                        m.tempoReset = Math.max(30, Math.min(86400, novo));
                        m.proximoReset = System.currentTimeMillis() + m.tempoReset * 1000L;
                        salvar(pl, m);
                        abrirMina(pl, n, Selecao.NENHUMA);
                    }
                });

        // porcentagem de reset
        colocar(h, 23, botao(Compat.material("HOPPER"), "admin.mina.porcentagem",
                "{pct}", String.valueOf(m.porcentagemReset)), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                int passo = tipo.isShiftClick() ? 1 : 5;
                int novo = m.porcentagemReset + (tipo.isRightClick() ? -passo : passo);
                m.porcentagemReset = Math.max(1, Math.min(100, novo));
                salvar(pl, m);
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });

        // prioridade (ordem no menu de minas)
        colocar(h, 24, botao(Compat.material("NAME_TAG"), "admin.mina.prioridade",
                "{prioridade}", String.valueOf(m.prioridade)), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                m.prioridade = Math.max(0, Math.min(999, m.prioridade + (tipo.isRightClick() ? -1 : 1)));
                salvar(pl, m);
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });

        // nível
        colocar(h, 25, botao(Compat.material("EXPERIENCE_BOTTLE", "EXP_BOTTLE"), "admin.mina.nivel",
                "{nivel}", String.valueOf(m.nivel)), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                m.nivel = Math.max(0, Math.min(9999, m.nivel + (tipo.isRightClick() ? -1 : 1)));
                salvar(pl, m);
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });

        // recompensas
        colocar(h, 29, botao(Compat.material("CHEST"), "admin.mina.recompensas",
                "{recompensas}", String.valueOf(m.recompensas.size())), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirRecompensas(pl, n, 0);
            }
        });

        // remover
        colocar(h, 31, botao(Compat.material("BARRIER"), "admin.mina.remover"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirRemover(pl, n);
            }
        });

        colocar(h, 36, botao(Compat.material("ARROW"), "admin.voltar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirLista(pl, 0);
            }
        });
        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ blocos da mina

    void abrirBlocos(Player p, String nome, int pagina, Selecao selecao) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        int porPagina = 45;
        int paginas = Math.max(1, (m.blocos.size() + porPagina - 1) / porPagina);
        final int atual = Math.max(0, Math.min(pagina, paginas - 1));
        Holder h = novo("blocos", n, "", atual, selecao, 54, mn().texto("admin.blocos.titulo", "{mina}", n));

        double chanceTotal = Math.max(0.0001D, m.chanceTotal());
        for (int i = 0; i < porPagina && atual * porPagina + i < m.blocos.size(); i++) {
            final Mina.Bloco b = m.blocos.get(atual * porPagina + i);
            ItemStack item = Compat.item(b.material, b.data);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(Compat.cor("&f" + Compat.nomeBonito(b.material)
                        + (Compat.legado() && b.data != 0 ? ":" + b.data : "")));
                meta.setLore(mn().lista("admin.blocos.item.lore",
                        "{chance}", Compat.numero(b.chance),
                        "{real}", Compat.numero(b.chance * 100.0 / chanceTotal),
                        "{preco}", precoTexto(m, b.preco)));
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                item.setItemMeta(meta);
            }
            colocar(h, i, item, new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirBloco(pl, n, chaveBloco(b));
                }
            });
        }

        boolean escolhendo = selecao == Selecao.BLOCO;
        colocar(h, 49, botao(Compat.material(escolhendo ? "EMERALD_BLOCK" : "EMERALD"),
                escolhendo ? "admin.blocos.adicionar-escolhendo" : "admin.blocos.adicionar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                boolean ligar = Selecao.BLOCO != selecao;
                if (ligar) {
                    ms().enviar(pl, "selecione-bloco");
                }
                abrirBlocos(pl, n, atual, ligar ? Selecao.BLOCO : Selecao.NENHUMA);
            }
        });
        colocar(h, 47, botao(Compat.material("ARROW"), "admin.voltar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });
        if (atual > 0) {
            colocar(h, 45, botao(Compat.material("ARROW"), "admin.anterior"), new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirBlocos(pl, n, atual - 1, Selecao.NENHUMA);
                }
            });
        }
        if (atual < paginas - 1) {
            colocar(h, 53, botao(Compat.material("ARROW"), "admin.proxima"), new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirBlocos(pl, n, atual + 1, Selecao.NENHUMA);
                }
            });
        }
        p.openInventory(h.inv);
    }

    /** Edição de um bloco: chance, preço e remoção. A chave é "MATERIAL:data". */
    void abrirBloco(Player p, String nome, final String chave) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        Compat.MatData md = Compat.parse(chave);
        final int indice = md == null ? -1 : m.indiceDe(md.material, md.data);
        if (indice < 0) {
            ms().enviar(p, "bloco-nao-existe");
            abrirBlocos(p, n, 0, Selecao.NENHUMA);
            return;
        }
        final Mina.Bloco b = m.blocos.get(indice);
        double chanceTotal = Math.max(0.0001D, m.chanceTotal());
        Holder h = novo("bloco", n, chave, 0, Selecao.NENHUMA, 27,
                mn().texto("admin.bloco.titulo", "{bloco}", Compat.nomeBonito(b.material)));

        ItemStack item = Compat.item(b.material, b.data);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Compat.cor("&f" + Compat.nomeBonito(b.material)));
            List<String> info = new ArrayList<String>(mn().lista("admin.bloco.info.lore",
                    "{chance}", Compat.numero(b.chance),
                    "{real}", Compat.numero(b.chance * 100.0 / chanceTotal),
                    "{soma}", Compat.numero(m.chanceTotal()),
                    "{preco}", precoTexto(m, b.preco),
                    "{moeda}", moedaTexto(m)));
            for (Map.Entry<String, Double> x : b.extras.entrySet()) {
                info.add(mn().texto("admin.bloco.extra-linha", "{id}", x.getKey(),
                        "{preco}", precoExtraTexto(x.getKey(), x.getValue())));
            }
            meta.setLore(info);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        colocar(h, 4, item, null);

        Material menos = Compat.material("REDSTONE");
        Material mais = Compat.material("EMERALD");
        colocar(h, 10, botao(menos, 0, 1, "admin.bloco.menos1"), ajusteChance(n, chave, -1D));
        colocar(h, 11, botao(menos, 0, 1, "admin.bloco.menos01"), ajusteChance(n, chave, -0.1D));
        colocar(h, 15, botao(mais, 0, 1, "admin.bloco.mais01"), ajusteChance(n, chave, 0.1D));
        colocar(h, 16, botao(mais, 0, 1, "admin.bloco.mais1"), ajusteChance(n, chave, 1D));
        colocar(h, 12, botao(Compat.material("NAME_TAG"), "admin.bloco.chance",
                "{chance}", Compat.numero(b.chance)), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                perguntar(pl, new Pergunta(Tipo.CHANCE, n, chave), "pergunta-chance");
            }
        });

        colocar(h, 13, botao(Compat.material("GOLD_INGOT"), "admin.bloco.preco",
                "{preco}", precoTexto(m, b.preco), "{moeda}", moedaTexto(m)), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                perguntar(pl, new Pergunta(Tipo.PRECO, n, chave), "pergunta-preco");
            }
        });
        colocar(h, 14, botao(Compat.material("EMERALD"), "admin.bloco.economias",
                "{qtd}", String.valueOf(b.extras.size())), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirBlocoMoedas(pl, n, chave);
            }
        });
        colocar(h, 22, botao(Compat.material("BARRIER"), "admin.bloco.remover"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                if (resetando(pl, m)) {
                    return;
                }
                Compat.MatData alvo = Compat.parse(chave);
                int i = alvo == null ? -1 : m.indiceDe(alvo.material, alvo.data);
                if (i >= 0) {
                    m.blocos.remove(i);
                    salvar(pl, m);
                    ms().enviar(pl, "bloco-removido", "{bloco}", chave, "{mina}", n);
                }
                abrirBlocos(pl, n, 0, Selecao.NENHUMA);
            }
        });
        colocar(h, 18, botao(Compat.material("ARROW"), "admin.voltar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirBlocos(pl, n, 0, Selecao.NENHUMA);
            }
        });
        p.openInventory(h.inv);
    }

    /**
     * Economias extras de um bloco: cada bloco quebrado também paga nestas economias, além da moeda da mina.
     * Esquerdo = definir o preço (digitado no chat); direito = remover.
     */
    void abrirBlocoMoedas(Player p, String nome, final String chave) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        Compat.MatData md = Compat.parse(chave);
        final int indice = md == null ? -1 : m.indiceDe(md.material, md.data);
        if (indice < 0) {
            ms().enviar(p, "bloco-nao-existe");
            abrirBlocos(p, n, 0, Selecao.NENHUMA);
            return;
        }
        final Mina.Bloco b = m.blocos.get(indice);
        plugin.economias().rescan();
        Provedor principal = plugin.economias().get(m.moeda);
        Holder h = novo("bloco-moedas", n, chave, 0, Selecao.NENHUMA, 54,
                mn().texto("admin.bloco-moedas.titulo", "{bloco}", Compat.nomeBonito(b.material)));
        int slot = 0;
        for (final Provedor e : plugin.economias().todas()) {
            if (slot >= 45) {
                break;
            }
            final boolean ehPrincipal = e == principal;
            Double atual = b.extras.get(e.id());
            String estado = ehPrincipal ? mn().texto("admin.bloco-moedas.estado-principal")
                    : atual == null ? mn().texto("admin.bloco-moedas.estado-nao-paga")
                    : mn().texto("admin.bloco-moedas.estado-paga", "{preco}", e.formatar(atual));
            String material = e.origem().startsWith("coreEconomias") ? "GOLD_INGOT"
                    : e.id().equals("playerpoints") ? "NETHER_STAR" : "EMERALD";
            colocar(h, slot, botao(Compat.material(material), "admin.bloco-moedas.item",
                    "{id}", e.id(), "{origem}", e.origem(), "{nome}", e.nomeMoeda(), "{estado}", estado), new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    if (ehPrincipal) {
                        ms().enviar(pl, "moeda-principal-bloco");
                        return;
                    }
                    if (tipo == ClickType.RIGHT || tipo == ClickType.SHIFT_RIGHT) {
                        Mina mm = plugin.minas().get(n);
                        Compat.MatData alvo = Compat.parse(chave);
                        int i = mm == null || alvo == null ? -1 : mm.indiceDe(alvo.material, alvo.data);
                        if (i >= 0 && !resetando(pl, mm)) {
                            mm.blocos.set(i, mm.blocos.get(i).comExtra(e.id(), 0D));
                            salvar(pl, mm);
                        }
                        abrirBlocoMoedas(pl, n, chave);
                        return;
                    }
                    perguntar(pl, new Pergunta(Tipo.PRECO_EXTRA, n, chave + "|" + e.id()), "pergunta-preco-extra");
                }
            });
            slot++;
        }
        colocar(h, 49, botao(Compat.material("ARROW"), "admin.voltar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirBloco(pl, n, chave);
            }
        });
        p.openInventory(h.inv);
    }

    /** O "MATERIAL:data" de uma chave "MATERIAL:data|economia". */
    private static String semEconomia(String extra) {
        int barra = extra.lastIndexOf('|');
        return barra < 0 ? extra : extra.substring(0, barra);
    }

    private Clique ajusteChance(final String nome, final String chave, final double delta) {
        return new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                Mina m = plugin.minas().get(nome);
                Compat.MatData md = Compat.parse(chave);
                int i = m == null || md == null ? -1 : m.indiceDe(md.material, md.data);
                if (i < 0) {
                    abrirBlocos(pl, nome, 0, Selecao.NENHUMA);
                    return;
                }
                if (resetando(pl, m)) {
                    return;
                }
                Mina.Bloco b = m.blocos.get(i);
                double chance = Math.round((b.chance + delta) * 100D) / 100D;
                chance = Math.max(CHANCE_MINIMA, Math.min(CHANCE_MAXIMA, chance));
                m.blocos.set(i, b.comChance(chance));
                salvar(pl, m);
                abrirBloco(pl, nome, chave);
            }
        };
    }

    // ------------------------------------------------------------------ recompensas da mina

    private String statusRec(String nomeRec) {
        return mn().texto(plugin.recompensas().get(nomeRec) != null ? "admin.rec-ok" : "admin.rec-faltando");
    }

    private String tipoRec(String nomeRec) {
        Recompensa r = plugin.recompensas().get(nomeRec);
        return r == null ? "-" : r.tipoNome();
    }

    private String chaveRec(double chance) {
        return String.format(Locale.ROOT, "%.2f", chance);
    }

    /** Recompensas já ligadas à mina (nome + chance). As recompensas em si são criadas no recompensas.yml. */
    void abrirRecompensas(Player p, String nome, int pagina) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        int porPagina = 45;
        int paginas = Math.max(1, (m.recompensas.size() + porPagina - 1) / porPagina);
        final int atual = Math.max(0, Math.min(pagina, paginas - 1));
        Holder h = novo("recompensas", n, "", atual, Selecao.NENHUMA, 54,
                mn().texto("admin.recompensas.titulo", "{mina}", n));
        for (int i = 0; i < porPagina && atual * porPagina + i < m.recompensas.size(); i++) {
            final Mina.Rec ref = m.recompensas.get(atual * porPagina + i);
            Recompensa def = plugin.recompensas().get(ref.nome);
            ItemStack item = def == null ? Compat.item(Material.STONE, 0) : def.icone();
            item.setAmount(1);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(Compat.cor("&f" + ref.nome));
                meta.setLore(mn().lista("admin.recompensas.item.lore",
                        "{tipo}", tipoRec(ref.nome), "{chance}", chaveRec(ref.chance),
                        "{status}", statusRec(ref.nome)));
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                item.setItemMeta(meta);
            }
            colocar(h, i, item, new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirRecompensa(pl, n, ref.nome);
                }
            });
        }
        colocar(h, 49, botao(Compat.material("EMERALD"), "admin.recompensas.adicionar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirEscolherRecompensa(pl, n);
            }
        });
        colocar(h, 50, botao(Compat.material("BOOK"), "admin.recompensas.recarregar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                plugin.recompensas().carregar();
                abrirRecompensas(pl, n, atual);
            }
        });
        colocar(h, 47, botao(Compat.material("ARROW"), "admin.voltar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });
        if (atual > 0) {
            colocar(h, 45, botao(Compat.material("ARROW"), "admin.anterior"), new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirRecompensas(pl, n, atual - 1);
                }
            });
        }
        if (atual < paginas - 1) {
            colocar(h, 53, botao(Compat.material("ARROW"), "admin.proxima"), new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    abrirRecompensas(pl, n, atual + 1);
                }
            });
        }
        p.openInventory(h.inv);
    }

    /** Lista as recompensas do recompensas.yml que a mina ainda não usa. */
    void abrirEscolherRecompensa(Player p, String nome) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        Holder h = novo("escolher", n, "", 0, Selecao.NENHUMA, 54, mn().texto("admin.escolher.titulo"));
        int slot = 0;
        for (final Recompensa r : plugin.recompensas().todas()) {
            if (m.indiceRec(r.nome) >= 0) {
                continue;
            }
            if (slot >= 45) {
                break;
            }
            ItemStack item = r.icone();
            item.setAmount(1);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(Compat.cor("&f" + r.nome));
                meta.setLore(mn().lista("admin.escolher.item.lore", "{tipo}", r.tipoNome()));
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                item.setItemMeta(meta);
            }
            colocar(h, slot, item, new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    if (m.indiceRec(r.nome) >= 0) {
                        ms().enviar(pl, "recompensa-ja-existe", "{recompensa}", r.nome);
                        return;
                    }
                    m.recompensas.add(new Mina.Rec(r.nome, 1D));
                    salvar(pl, m);
                    ms().enviar(pl, "recompensa-adicionada", "{recompensa}", r.nome, "{mina}", n);
                    abrirRecompensa(pl, n, r.nome);
                }
            });
            slot++;
        }
        if (slot == 0) {
            colocar(h, 22, botao(Compat.material("BARRIER"), "admin.escolher.vazio"), null);
        }
        colocar(h, 49, botao(Compat.material("ARROW"), "admin.voltar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirRecompensas(pl, n, 0);
            }
        });
        p.openInventory(h.inv);
    }

    /** Edição da chance de uma recompensa da mina e remoção. */
    void abrirRecompensa(Player p, String nome, final String nomeRec) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        int i = m.indiceRec(nomeRec);
        if (i < 0) {
            ms().enviar(p, "recompensa-nao-existe", "{recompensa}", nomeRec);
            abrirRecompensas(p, n, 0);
            return;
        }
        Mina.Rec ref = m.recompensas.get(i);
        Holder h = novo("recompensa", n, nomeRec, 0, Selecao.NENHUMA, 27,
                mn().texto("admin.recompensa.titulo", "{recompensa}", ref.nome));
        Recompensa def = plugin.recompensas().get(ref.nome);
        ItemStack item = def == null ? Compat.item(Material.STONE, 0) : def.icone();
            item.setAmount(1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Compat.cor("&f" + ref.nome));
            meta.setLore(mn().lista("admin.recompensa.info.lore", "{tipo}", tipoRec(ref.nome),
                    "{chance}", chaveRec(ref.chance), "{status}", statusRec(ref.nome)));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        colocar(h, 4, item, null);
        Material menos = Compat.material("REDSTONE");
        Material mais = Compat.material("EMERALD");
        colocar(h, 10, botao(menos, 0, 10, "admin.recompensa.menos1"), ajusteChanceRec(n, ref.nome, -1D));
        colocar(h, 11, botao(menos, 0, 1, "admin.recompensa.menos01"), ajusteChanceRec(n, ref.nome, -0.1D));
        colocar(h, 15, botao(mais, 0, 1, "admin.recompensa.mais01"), ajusteChanceRec(n, ref.nome, 0.1D));
        colocar(h, 16, botao(mais, 0, 10, "admin.recompensa.mais1"), ajusteChanceRec(n, ref.nome, 1D));
        colocar(h, 22, botao(Compat.material("BARRIER"), "admin.recompensa.remover"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                int idx = m.indiceRec(nomeRec);
                if (idx >= 0) {
                    m.recompensas.remove(idx);
                    salvar(pl, m);
                    ms().enviar(pl, "recompensa-removida", "{recompensa}", nomeRec, "{mina}", n);
                }
                abrirRecompensas(pl, n, 0);
            }
        });
        colocar(h, 18, botao(Compat.material("ARROW"), "admin.voltar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirRecompensas(pl, n, 0);
            }
        });
        p.openInventory(h.inv);
    }

    private Clique ajusteChanceRec(final String nome, final String nomeRec, final double delta) {
        return new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                Mina m = plugin.minas().get(nome);
                int i = m == null ? -1 : m.indiceRec(nomeRec);
                if (i < 0) {
                    abrirRecompensas(pl, nome, 0);
                    return;
                }
                Mina.Rec r = m.recompensas.get(i);
                double chance = Math.round((r.chance + delta) * 100D) / 100D;
                chance = Math.max(0.01D, Math.min(100D, chance));
                m.recompensas.set(i, new Mina.Rec(r.nome, chance));
                salvar(pl, m);
                abrirRecompensa(pl, nome, nomeRec);
            }
        };
    }

    // ------------------------------------------------------------------ moeda

    void abrirMoeda(Player p, String nome) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        plugin.economias().rescan();
        Holder h = novo("moeda", n, "", 0, Selecao.NENHUMA, 54, mn().texto("admin.moeda.titulo", "{mina}", n));

        boolean auto = m.moeda == null || m.moeda.isEmpty() || m.moeda.equalsIgnoreCase("auto");
        Provedor padrao = plugin.economias().padrao();
        colocar(h, 0, botao(Compat.material("COMPASS"), "admin.moeda.auto",
                "{moeda}", padrao == null ? mn().texto("admin.moeda-nenhuma") : Compat.cor("&f" + padrao.id()),
                "{marca}", Compat.cor(auto ? "&a✔ selecionada" : "&7clique para usar")), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                escolherMoeda(pl, n, "auto");
            }
        });

        int slot = 1;
        for (final Provedor e : plugin.economias().todas()) {
            if (slot >= 45) {
                break;
            }
            boolean escolhida = !auto && e.id().equalsIgnoreCase(m.moeda);
            String material = e.origem().startsWith("coreEconomias") ? "GOLD_INGOT"
                    : e.id().equals("playerpoints") ? "NETHER_STAR" : "EMERALD";
            colocar(h, slot, botao(Compat.material(material), "admin.moeda.item",
                    "{id}", e.id(), "{origem}", e.origem(), "{nome}", e.nomeMoeda(),
                    "{marca}", Compat.cor(escolhida ? "&a✔ selecionada" : "&7clique para usar")), new Clique() {
                @Override
                public void rodar(Player pl, ClickType tipo) {
                    escolherMoeda(pl, n, e.id());
                }
            });
            slot++;
        }
        colocar(h, 49, botao(Compat.material("ARROW"), "admin.voltar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });
        p.openInventory(h.inv);
    }

    private void escolherMoeda(Player p, String nome, String id) {
        Mina m = plugin.minas().get(nome);
        if (m == null) {
            p.closeInventory();
            return;
        }
        m.moeda = id;
        salvar(p, m);
        ms().enviar(p, "moeda-alterada", "{mina}", m.nome, "{moeda}", id);
        abrirMina(p, nome, Selecao.NENHUMA);
    }

    // ------------------------------------------------------------------ remover

    void abrirRemover(Player p, String nome) {
        final Mina m = mina(p, nome);
        if (m == null) {
            return;
        }
        final String n = m.nome;
        Holder h = novo("remover", n, "", 0, Selecao.NENHUMA, 27, mn().texto("admin.remover.titulo", "{mina}", n));
        colocar(h, 11, botao(Compat.material("EMERALD_BLOCK"), "admin.remover.confirmar", "{mina}", n),
                new Clique() {
                    @Override
                    public void rodar(Player pl, ClickType tipo) {
                        if (resetando(pl, m)) {
                            return;
                        }
                        plugin.minas().remover(m);
                        plugin.catalogo().removerLinha(m.nome);
                        ms().enviar(pl, "mina-removida", "{mina}", m.nome);
                        abrirLista(pl, 0);
                    }
                });
        colocar(h, 15, botao(Compat.material("REDSTONE_BLOCK"), "admin.remover.cancelar"), new Clique() {
            @Override
            public void rodar(Player pl, ClickType tipo) {
                abrirMina(pl, n, Selecao.NENHUMA);
            }
        });
        p.openInventory(h.inv);
    }

    // ------------------------------------------------------------------ seleção pelo inventário

    @SuppressWarnings("deprecation")
    private void selecionar(Player p, Holder h, ItemStack item) {
        Mina m = plugin.minas().get(h.mina);
        if (m == null) {
            p.closeInventory();
            return;
        }
        if (item == null || item.getType() == Material.AIR) {
            return;
        }
        Material material = item.getType();
        int data = Compat.legado() ? Math.max(0, item.getDurability()) : 0;

        if (h.selecao == Selecao.ICONE) {
            m.icone = material.name();
            m.iconeData = data;
            salvar(p, m);
            ms().enviar(p, "alterado", "{mina}", m.nome);
            abrirMina(p, m.nome, Selecao.NENHUMA);
            return;
        }
        // Selecao.BLOCO
        if (!material.isBlock()) {
            ms().enviar(p, "bloco-invalido-item", "{bloco}", Compat.nomeBonito(material));
            return;
        }
        if (resetando(p, m)) {
            return;
        }
        String nomeBloco = material.name() + ":" + data;
        if (m.indiceDe(material, data) >= 0) {
            ms().enviar(p, "bloco-ja-existe", "{bloco}", nomeBloco);
            abrirBlocos(p, m.nome, h.pagina, Selecao.NENHUMA);
            return;
        }
        m.blocos.add(new Mina.Bloco(material, data, CHANCE_PADRAO, 0D));
        salvar(p, m);
        ms().enviar(p, "bloco-adicionado", "{bloco}", nomeBloco, "{mina}", m.nome);
        // abre direto a edição do bloco novo para ajustar chance e preço
        abrirBloco(p, m.nome, nomeBloco);
    }

    // ------------------------------------------------------------------ perguntas no chat

    private void perguntar(Player p, Pergunta pergunta, String mensagem) {
        perguntas.put(p.getUniqueId(), pergunta);
        p.closeInventory();
        ms().enviar(p, mensagem);
        ms().enviar(p, "pergunta-cancelar");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void conversar(AsyncPlayerChatEvent e) {
        final Pergunta q = perguntas.remove(e.getPlayer().getUniqueId());
        if (q == null) {
            return;
        }
        e.setCancelled(true);
        final Player p = e.getPlayer();
        final String texto = e.getMessage().trim();
        Bukkit.getScheduler().runTask(plugin.getLoader(), new Runnable() {
            @Override
            public void run() {
                if (p.isOnline()) {
                    responder(p, q, texto);
                }
            }
        });
    }

    private void responder(Player p, Pergunta q, String texto) {
        if (!p.hasPermission("coreminas.admin")) {
            ms().enviar(p, "sem-permissao");
            return;
        }
        boolean cancelar = texto.equalsIgnoreCase("cancelar");
        if (q.tipo == Tipo.CRIAR) {
            if (cancelar) {
                ms().enviar(p, "cancelado");
                abrirLista(p, 0);
                return;
            }
            criar(p, texto);
            return;
        }
        Mina m = plugin.minas().get(q.mina);
        if (m == null) {
            ms().enviar(p, "mina-nao-existe", "{mina}", q.mina);
            return;
        }
        if (cancelar) {
            ms().enviar(p, "cancelado");
        } else if (q.tipo == Tipo.DISPLAY) {
            m.display = texto.length() > 100 ? texto.substring(0, 100) : texto;
            salvar(p, m);
            ms().enviar(p, "alterado", "{mina}", m.nome);
        } else if (q.tipo == Tipo.PERMISSAO) {
            boolean limpar = texto.equals("-") || texto.equalsIgnoreCase("nenhuma");
            if (!limpar && (texto.length() > 128 || texto.contains(" "))) {
                ms().enviar(p, "valor-invalido");
            } else {
                m.permissao = limpar ? "" : texto;
                salvar(p, m);
                ms().enviar(p, "alterado", "{mina}", m.nome);
            }
        } else if (q.tipo == Tipo.PRECO) {
            double preco;
            try {
                preco = Double.parseDouble(texto.replace(',', '.'));
            } catch (NumberFormatException ex) {
                preco = -1D;
            }
            Compat.MatData md = Compat.parse(q.extra);
            int i = md == null ? -1 : m.indiceDe(md.material, md.data);
            if (preco < 0D || preco > PRECO_MAXIMO || Double.isNaN(preco) || Double.isInfinite(preco)) {
                ms().enviar(p, "valor-invalido");
            } else if (i >= 0 && !resetando(p, m)) {
                Mina.Bloco b = m.blocos.get(i);
                m.blocos.set(i, b.comPreco(preco));
                salvar(p, m);
                ms().enviar(p, "alterado", "{mina}", m.nome);
            }
        } else if (q.tipo == Tipo.PRECO_EXTRA) {
            int barra = q.extra.lastIndexOf('|');
            String id = barra < 0 ? "" : q.extra.substring(barra + 1);
            double preco;
            try {
                preco = Double.parseDouble(texto.replace(',', '.'));
            } catch (NumberFormatException ex) {
                preco = -1D;
            }
            Compat.MatData md = Compat.parse(semEconomia(q.extra));
            int i = md == null ? -1 : m.indiceDe(md.material, md.data);
            if (id.isEmpty() || preco < 0D || preco > PRECO_MAXIMO || Double.isNaN(preco) || Double.isInfinite(preco)) {
                ms().enviar(p, "valor-invalido");
            } else if (i >= 0 && !resetando(p, m)) {
                m.blocos.set(i, m.blocos.get(i).comExtra(id, preco));
                salvar(p, m);
                ms().enviar(p, "alterado", "{mina}", m.nome);
            }
        } else if (q.tipo == Tipo.CHANCE) {
            double chance;
            try {
                chance = Double.parseDouble(texto.replace("%", "").trim().replace(',', '.'));
            } catch (NumberFormatException ex) {
                chance = -1D;
            }
            Compat.MatData md = Compat.parse(q.extra);
            int i = md == null ? -1 : m.indiceDe(md.material, md.data);
            if (!(chance >= CHANCE_MINIMA) || chance > CHANCE_MAXIMA || Double.isNaN(chance)) {
                ms().enviar(p, "valor-invalido");
            } else if (i >= 0 && !resetando(p, m)) {
                Mina.Bloco b = m.blocos.get(i);
                m.blocos.set(i, b.comChance(chance));
                salvar(p, m);
                ms().enviar(p, "alterado", "{mina}", m.nome);
            }
        }
        // volta para o menu de onde a pergunta saiu
        if (q.tipo == Tipo.PRECO_EXTRA) {
            abrirBlocoMoedas(p, m.nome, semEconomia(q.extra));
        } else if (q.tipo == Tipo.PRECO || q.tipo == Tipo.CHANCE) {
            abrirBloco(p, m.nome, q.extra);
        } else {
            abrirMina(p, m.nome, Selecao.NENHUMA);
        }
    }

    private void criar(Player p, String nome) {
        if (!MinaManager.nomeValido(nome)) {
            ms().enviar(p, "nome-invalido");
            abrirLista(p, 0);
            return;
        }
        Catalogo.Entrada existente = plugin.catalogo().get(nome);
        boolean emOutroServidor = existente != null && !existente.servidor.equalsIgnoreCase(plugin.servidor());
        if (plugin.minas().get(nome) != null || emOutroServidor) {
            ms().enviar(p, "mina-ja-existe", "{mina}", nome);
            abrirLista(p, 0);
            return;
        }
        Mina m = new Mina(nome);
        plugin.minas().adicionar(m);
        salvar(p, m);
        ms().enviar(p, "mina-criada", "{mina}", m.nome);
        abrirMina(p, m.nome, Selecao.NENHUMA);
    }

    // ------------------------------------------------------------------ eventos do menu

    @EventHandler(priority = EventPriority.HIGH)
    public void clicar(InventoryClickEvent e) {
        Inventory topo = e.getInventory();
        if (topo == null || !(topo.getHolder() instanceof Holder)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player)) {
            return;
        }
        Player p = (Player) e.getWhoClicked();
        int bruto = e.getRawSlot();
        if (bruto < 0) {
            return;
        }
        if (!p.hasPermission("coreminas.admin")) {
            p.closeInventory();
            return;
        }
        ClickType tipo = e.getClick();
        if (tipo != ClickType.LEFT && tipo != ClickType.RIGHT
                && tipo != ClickType.SHIFT_LEFT && tipo != ClickType.SHIFT_RIGHT) {
            return;
        }
        Holder h = (Holder) topo.getHolder();
        if (bruto >= topo.getSize()) {
            // clique no inventário do próprio jogador: só vale quando o menu está esperando uma seleção
            if (h.selecao != Selecao.NENHUMA) {
                selecionar(p, h, e.getCurrentItem());
            }
            return;
        }
        Clique acao = h.acoes.get(bruto);
        if (acao != null) {
            acao.rodar(p, tipo);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void arrastar(InventoryDragEvent e) {
        Inventory topo = e.getInventory();
        if (topo != null && topo.getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void sair(PlayerQuitEvent e) {
        perguntas.remove(e.getPlayer().getUniqueId());
    }
}
