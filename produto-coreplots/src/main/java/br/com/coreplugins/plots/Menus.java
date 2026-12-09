package br.com.coreplugins.plots;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Biome;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import br.com.coreplugins.plots.Plot.Role;

/**
 * Todos os menus. Textos, materiais, posições (slot) e cabeças personalizadas (textura) ficam em menus.yml.
 * Tudo o que dá para fazer por comando também dá para fazer aqui.
 */
public final class Menus implements Listener {

    /** Inventário próprio: o holder identifica que o clique é de um menu do corePlots. */
    static final class Menu implements InventoryHolder {
        final Inventory inv;
        final java.util.Map<Integer, Consumer<InventoryClickEvent>> acts = new java.util.HashMap<Integer, Consumer<InventoryClickEvent>>();

        Menu(String title, int rows) {
            this.inv = Bukkit.createInventory(this, rows * 9, title);
        }

        @Override public Inventory getInventory() { return inv; }

        void set(int slot, ItemStack it, Consumer<InventoryClickEvent> action) {
            if (slot < 0 || slot >= inv.getSize()) return;
            inv.setItem(slot, it);
            if (action != null) acts.put(slot, action);
        }
    }

    private final CorePlots pl;
    private YamlConfiguration cfg;

    public Menus(CorePlots pl) {
        this.pl = pl;
        reload();
    }

    public void reload() {
        cfg = YamlConfiguration.loadConfiguration(new File(pl.getDataFolder(), "menus.yml"));
        InputStream in = pl.getResource("menus.yml");
        if (in != null) cfg.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
    }

    // ---------------------------------------------------------------- infra

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu)) return;
        e.setCancelled(true);
        Menu m = (Menu) e.getInventory().getHolder();
        if (e.getClickedInventory() == null || e.getClickedInventory() != m.inv) return;
        Consumer<InventoryClickEvent> a = m.acts.get(e.getSlot());
        if (a != null) a.accept(e);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    private int rows(String menu, int def) {
        return Math.max(1, Math.min(6, cfg.getInt("menus." + menu + ".linhas", def)));
    }

    private Menu create(String menu, int defRows, Object... kv) {
        String title = Msg.color(Msg.fill(cfg.getString("menus." + menu + ".titulo", menu), kv));
        return new Menu(title, rows(menu, defRows));
    }

    private int slot(String menu, String key, int def) {
        return cfg.getInt("menus." + menu + ".itens." + key + ".slot", def);
    }

    /** Monta um item a partir de menus.<menu>.itens.<key>. kv = chave1, valor1, ... (placeholders). */
    private ItemStack build(String menu, String key, Object... kv) {
        String base = "menus." + menu + ".itens." + key;
        String mat = Msg.fill(cfg.getString(base + ".material", "STONE"), kv);
        String tex = cfg.getString(base + ".textura");
        // compatibilidade: "material: PLAYER_HEAD" + "textura: <url|hash>"
        if (tex != null && !tex.isEmpty() && mat.equalsIgnoreCase("PLAYER_HEAD")) mat = "texture:" + tex;
        ItemStack it = icon(mat);
        ItemMeta meta = it.getItemMeta();
        if (meta == null) return it;
        meta.setDisplayName(Msg.color(Msg.fill(cfg.getString(base + ".nome", key), kv)));
        List<String> lore = new ArrayList<String>();
        for (String l : cfg.getStringList(base + ".lore")) lore.add(Msg.color(Msg.fill(l, kv)));
        if (!lore.isEmpty()) meta.setLore(lore);
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }

    /**
     * Ícone a partir do texto de "material" (mesma sintaxe do coreSpawners):
     * NOME_DO_MATERIAL | texture:&lt;url|hash|base64&gt; | head:&lt;jogador&gt; | head:&lt;url&gt; | url direto do textures.minecraft.net.
     * Textura inválida ou versão sem suporte: cabeça padrão.
     */
    private ItemStack icon(String raw) {
        String s = raw == null ? "" : raw.trim();
        String low = s.toLowerCase(java.util.Locale.ROOT);
        String rest = null;
        boolean tex = false;
        if (low.startsWith("texture:") || low.startsWith("textura:")) { rest = s.substring(s.indexOf(':') + 1).trim(); tex = true; }
        else if (low.startsWith("head:")) rest = s.substring(5).trim();
        else if (low.startsWith("http://") || low.startsWith("https://")) { rest = s; tex = true; }
        if (rest != null) {
            ItemStack h = Heads.fromTexture(rest);
            if (h != null) return h;
            ItemStack ph = new ItemStack(Material.PLAYER_HEAD);
            if (!tex && !rest.isEmpty() && !rest.startsWith("http")) {
                ItemMeta m = ph.getItemMeta();
                if (m instanceof SkullMeta) {
                    ((SkullMeta) m).setOwningPlayer(Bukkit.getOfflinePlayer(rest));
                    ph.setItemMeta(m);
                }
            }
            return ph;
        }
        Material m = Material.matchMaterial(s);
        return new ItemStack(m == null ? Material.STONE : m);
    }

    private ItemStack head(String menu, String key, OfflinePlayer owner, Object... kv) {
        ItemStack it = build(menu, key, kv);
        ItemMeta meta = it.getItemMeta();
        if (meta instanceof SkullMeta) {
            ((SkullMeta) meta).setOwningPlayer(owner);
            it.setItemMeta(meta);
        }
        return it;
    }

    private ItemStack nav(String key) {
        return build("geral", key);
    }

    private void open(Player p, Menu m) {
        p.openInventory(m.inv);
    }

    private void back(Menu m, Consumer<InventoryClickEvent> to) {
        m.set(m.inv.getSize() - 5, nav("voltar"), to);
    }

    public String flagName(String flag) {
        return ChatColor.stripColor(Msg.color(cfg.getString("menus.flags.itens." + flag + ".nome", flag)));
    }

    private String fmt(double v) { return pl.economy().fmt(v); }
    private String fmtSale(Plot x) { return pl.economy().fmt(x.sale(), x.saleCurrency()); }

    private PlotActions act() { return pl.actions(); }

    // ---------------------------------------------------------------- principal

    public void principal(final Player p) {
        final PlotActions a = act();
        if (!pl.worldReady()) {
            if (!a.isAdmin(p)) {
                pl.msg().send(p, "mundo-nao-criado");
                return;
            }
            Menu w = create("principal", 3);
            w.set(13, build("principal", "criar-mundo"), e -> mundos(p));
            open(p, w);
            return;
        }
        Menu m = create("principal", 3);
        m.set(slot("principal", "novo", 10), build("principal", "novo"), e -> { p.closeInventory(); a.claimAuto(p); });
        m.set(slot("principal", "adquirir", 11), build("principal", "adquirir"), e -> { p.closeInventory(); a.claimHere(p); });
        m.set(slot("principal", "casa", 13), build("principal", "casa"), e -> { p.closeInventory(); a.home(p, 0); });
        m.set(slot("principal", "meus", 14), build("principal", "meus"), e -> meus(p, 0));
        m.set(slot("principal", "este", 15), build("principal", "este"), e -> {
            if (!a.inWorld(p)) return;
            Plot plot = a.plotAt(p.getLocation());
            if (plot == null) pl.msg().send(p, "terreno-sem-dono");
            else gerenciar(p, plot);
        });
        m.set(slot("principal", "mercado", 16), build("principal", "mercado"), e -> mercado(p, 0));
        if (a.isAdmin(p)) m.set(slot("principal", "admin", 22), build("principal", "admin"), e -> admin(p));
        open(p, m);
    }

    // ---------------------------------------------------------------- listas (meus terrenos, mercado, pessoas)

    /** Entradas por página: linhas 2 a 5, da coluna 2 à penúltima (7 por linha). A última linha fica para a navegação. */
    private static final int LIST_PER_PAGE = 28;

    /** Slot da i-ésima entrada de uma lista: começa na linha 2, coluna 2 (slot 10), vai até a penúltima coluna (slot 16) e segue na linha de baixo, coluna 2. */
    private static int listSlot(int i) {
        return 10 + (i / 7) * 9 + (i % 7);
    }

    // ---------------------------------------------------------------- meus terrenos

    public void meus(final Player p, final int page) {
        final List<Plot> list = pl.plots().ownedBy(p.getUniqueId());
        Menu m = create("meus", 6);
        int per = LIST_PER_PAGE;
        int pages = Math.max(1, (list.size() + per - 1) / per);
        int pg = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < per && pg * per + i < list.size(); i++) {
            final Plot plot = list.get(pg * per + i);
            m.set(listSlot(i), build("meus", "terreno", "id", plot.id(), "n", pg * per + i + 1,
                    "membros", plot.trusted().size() + plot.members().size(),
                    "venda", plot.forSale() ? fmtSale(plot) : pl.msg().get("nao")),
                e -> {
                    if (e.getClick() == ClickType.RIGHT || e.getClick() == ClickType.SHIFT_LEFT) {
                        gerenciar(p, plot);
                    } else {
                        p.closeInventory();
                        act().teleport(p, plot, false);
                    }
                });
        }
        final int fpg = pg;
        if (pg > 0) m.set(48, nav("anterior"), e -> meus(p, fpg - 1));
        if (pg < pages - 1) m.set(50, nav("proximo"), e -> meus(p, fpg + 1));
        back(m, e -> principal(p));
        open(p, m);
    }

    // ---------------------------------------------------------------- mercado

    public void mercado(final Player p, final int page) {
        final List<Plot> list = pl.plots().forSale();
        Menu m = create("mercado", 6);
        int per = LIST_PER_PAGE;
        int pages = Math.max(1, (list.size() + per - 1) / per);
        int pg = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < per && pg * per + i < list.size(); i++) {
            final Plot plot = list.get(pg * per + i);
            m.set(listSlot(i), build("mercado", "terreno", "id", plot.id(), "dono", act().name(plot.owner()), "preco", fmtSale(plot),
                    "moeda", pl.economy().rotulo(plot.saleCurrency())),
                e -> {
                    if (e.getClick() == ClickType.RIGHT || e.getClick() == ClickType.SHIFT_RIGHT) {
                        confirm(p, "comprar", () -> act().buy(p, plot));
                    } else {
                        p.closeInventory();
                        act().teleport(p, plot, true);
                    }
                });
        }
        final int fpg = pg;
        if (pg > 0) m.set(48, nav("anterior"), e -> mercado(p, fpg - 1));
        if (pg < pages - 1) m.set(50, nav("proximo"), e -> mercado(p, fpg + 1));
        back(m, e -> principal(p));
        open(p, m);
    }

    // ---------------------------------------------------------------- gerenciar

    public void gerenciar(final Player p, final Plot plot) {
        final PlotActions a = act();
        final boolean boss = a.manages(p, plot);
        Menu m = create("gerenciar", 4, "id", plot.id());
        m.set(slot("gerenciar", "info", 10), build("gerenciar", "info", "id", plot.id(), "dono", a.name(plot.owner()),
            "venda", plot.forSale() ? fmtSale(plot) : pl.msg().get("nao")), null);
        m.set(slot("gerenciar", "teleportar", 11), build("gerenciar", "teleportar"), e -> { p.closeInventory(); a.teleport(p, plot, true); });
        if (boss) {
            m.set(slot("gerenciar", "casa", 12), build("gerenciar", "casa"), e -> { p.closeInventory(); a.setHome(p); });
            m.set(slot("gerenciar", "membros", 13), build("gerenciar", "membros"), e -> membros(p, plot));
            m.set(slot("gerenciar", "flags", 14), build("gerenciar", "flags"), e -> flags(p, plot));
            m.set(slot("gerenciar", "bioma", 15), build("gerenciar", "bioma"), e -> bioma(p, plot));
            if (a.recurso("borda")) m.set(slot("gerenciar", "borda", 16), build("gerenciar", "borda"), e -> borda(p, plot));
            if (a.recurso("parede")) m.set(slot("gerenciar", "parede", 17), build("gerenciar", "parede"), e -> parede(p, plot));
            if (a.recurso("mesclar")) m.set(slot("gerenciar", "mesclar", 19), build("gerenciar", "mesclar", "grupo", a.group(plot).size()), e -> mesclar(p, plot));
            if (plot.merged() != 0) {
                m.set(slot("gerenciar", "separar", 21), build("gerenciar", "separar"), e -> { p.closeInventory(); a.unmerge(p, plot, 0); });
            }
            if (plot.forSale()) {
                m.set(slot("gerenciar", "cancelar-venda", 20), build("gerenciar", "cancelar-venda", "preco", fmtSale(plot)),
                    e -> { a.cancelSale(p, plot); gerenciar(p, plot); });
            } else {
                m.set(slot("gerenciar", "vender", 20), build("gerenciar", "vender"), e -> venda(p, plot, 0));
            }
            // slots que ficaram vagos (borda/parede desligadas) são ocupados por limpar e abandonar, nessa ordem;
            // o que não ganhar slot vago fica onde está
            List<Integer> vagos = new ArrayList<Integer>();
            if (!a.recurso("borda")) vagos.add(slot("gerenciar", "borda", 16));
            if (!a.recurso("parede")) vagos.add(slot("gerenciar", "parede", 17));
            int slotLimpar = vagos.size() > 0 ? vagos.get(0) : slot("gerenciar", "limpar", 24);
            int slotAbandonar = vagos.size() > 1 ? vagos.get(1) : slot("gerenciar", "abandonar", 25);
            m.set(slotLimpar, build("gerenciar", "limpar"),
                e -> confirm(p, "limpar", () -> a.clear(p, plot)));
            m.set(slotAbandonar, build("gerenciar", "abandonar"),
                e -> confirm(p, "abandonar", () -> a.abandon(p, plot)));
        } else if (plot.forSale()) {
            m.set(slot("gerenciar", "comprar", 22), build("gerenciar", "comprar", "preco", fmtSale(plot)),
                e -> confirm(p, "comprar", () -> a.buy(p, plot)));
        }
        back(m, e -> principal(p));
        open(p, m);
    }

    // ---------------------------------------------------------------- membros

    public void membros(final Player p, final Plot plot) {
        Menu m = create("membros", 6, "id", plot.id());
        List<UUID> all = new ArrayList<UUID>();
        all.addAll(plot.trusted());
        all.addAll(plot.members());
        all.addAll(plot.denied());
        for (int i = 0; i < Math.min(LIST_PER_PAGE, all.size()); i++) {
            final UUID u = all.get(i);
            final OfflinePlayer op = Bukkit.getOfflinePlayer(u);
            m.set(listSlot(i), head("membros", "jogador", op, "jogador", act().name(u), "papel", act().roleName(plot.roleOf(u))),
                e -> acaoJogador(p, plot, op));
        }
        m.set(slot("membros", "adicionar", 49), build("membros", "adicionar"), e -> escolher(p, plot, 0));
        m.set(45, nav("voltar"), e -> gerenciar(p, plot));
        open(p, m);
    }

    private void escolher(final Player p, final Plot plot, final int page) {
        final List<Player> online = new ArrayList<Player>();
        for (Player o : Bukkit.getOnlinePlayers()) if (!o.getUniqueId().equals(plot.owner())) online.add(o);
        Menu m = create("escolher", 6);
        int per = LIST_PER_PAGE;
        int pages = Math.max(1, (online.size() + per - 1) / per);
        int pg = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < per && pg * per + i < online.size(); i++) {
            final Player o = online.get(pg * per + i);
            m.set(listSlot(i), head("membros", "jogador", o, "jogador", o.getName(), "papel", act().roleName(plot.roleOf(o.getUniqueId()))),
                e -> acaoJogador(p, plot, o));
        }
        final int fpg = pg;
        if (pg > 0) m.set(48, nav("anterior"), e -> escolher(p, plot, fpg - 1));
        if (pg < pages - 1) m.set(50, nav("proximo"), e -> escolher(p, plot, fpg + 1));
        back(m, e -> membros(p, plot));
        open(p, m);
    }

    private void acaoJogador(final Player p, final Plot plot, final OfflinePlayer t) {
        final PlotActions a = act();
        final String nome = t.getName() == null ? "?" : t.getName();
        Menu m = create("acao-jogador", 3, "jogador", nome);
        m.set(4, head("acao-jogador", "jogador", t, "jogador", nome, "papel", a.roleName(plot.roleOf(t.getUniqueId()))), null);
        m.set(slot("acao-jogador", "confiar", 10), build("acao-jogador", "confiar"), e -> { a.setRole(p, plot, t, Role.CONFIAVEL); acaoJogador(p, plot, t); });
        m.set(slot("acao-jogador", "membro", 11), build("acao-jogador", "membro"), e -> { a.setRole(p, plot, t, Role.MEMBRO); acaoJogador(p, plot, t); });
        m.set(slot("acao-jogador", "negar", 12), build("acao-jogador", "negar"), e -> { a.setRole(p, plot, t, Role.NEGADO); acaoJogador(p, plot, t); });
        m.set(slot("acao-jogador", "remover", 14), build("acao-jogador", "remover"), e -> { a.setRole(p, plot, t, Role.VISITANTE); acaoJogador(p, plot, t); });
        m.set(slot("acao-jogador", "expulsar", 15), build("acao-jogador", "expulsar"), e -> {
            Player online = t.getPlayer();
            if (online == null) pl.msg().send(p, "jogador-offline", "jogador", nome);
            else a.kick(p, plot, online);
        });
        back(m, e -> membros(p, plot));
        open(p, m);
    }

    // ---------------------------------------------------------------- flags

    /** Troca só o ícone de um item já montado (nome e lore ficam). Texto vazio = mantém o ícone original. */
    private ItemStack swapIcon(ItemStack base, String raw) {
        if (raw == null || raw.trim().isEmpty()) return base;
        ItemStack n = icon(raw);
        ItemMeta bm = base.getItemMeta();
        ItemMeta nm = n.getItemMeta();
        if (bm == null || nm == null) return base;
        nm.setDisplayName(bm.getDisplayName());
        nm.setLore(bm.getLore());
        nm.addItemFlags(ItemFlag.values());
        n.setItemMeta(nm);
        return n;
    }

    /** Ícone da cabeça de estado (ligado/desligado/livre) de um menu de regras. */
    private String stateIcon(String menu, String state) {
        return cfg.getString("menus." + menu + ".estado-icone." + state, "");
    }

    public void flags(final Player p, final Plot plot) {
        int n = PlotManager.FLAGS.length;
        Menu m = create("flags", Math.min(6, 3 + (n + 6) / 7), "id", plot.id());
        int i = 0;
        for (final String f : PlotManager.FLAGS) {
            final boolean on = pl.plots().flag(plot.id(), f);
            final boolean locked = pl.plots().worldFlag(f) != null;
            ItemStack it = build("flags", f, "estado", pl.msg().get(on ? "ligado" : "desligado"));
            if (locked) {
                ItemMeta meta = it.getItemMeta();
                if (meta != null) {
                    List<String> lore = new ArrayList<String>();
                    for (String l : cfg.getStringList("menus.flags.travado-lore")) lore.add(Msg.color(l));
                    meta.setLore(lore.isEmpty() ? meta.getLore() : lore);
                    it.setItemMeta(meta);
                }
            }
            it = swapIcon(it, stateIcon("flags", on ? "ligado" : "desligado"));
            m.set(slot("flags", f, listSlot(i)), it,
                e -> { act().setFlag(p, plot, f, !on); flags(p, plot); });
            i++;
        }
        back(m, e -> gerenciar(p, plot));
        open(p, m);
    }

    // ---------------------------------------------------------------- regras do mundo inteiro (só admin)
    //
    // Cada regra tem 3 estados: livre (cada dono decide), ligada para todos ou desligada para todos.
    // Clique esquerdo alterna entre ligada/desligada para todos; clique direito volta para livre.

    public void flagsMundo(final Player p) {
        if (!act().isAdmin(p)) {
            pl.msg().send(p, "sem-permissao");
            return;
        }
        int n = PlotManager.FLAGS.length;
        Menu m = create("flags-mundo", Math.min(6, 3 + (n + 6) / 7));
        int i = 0;
        for (final String f : PlotManager.FLAGS) {
            final Boolean forced = pl.plots().worldFlag(f);
            String key = forced == null ? "livre" : (forced ? "ligado" : "desligado");
            String label = forced == null ? pl.msg().get("livre") : pl.msg().get(forced ? "ligado" : "desligado");
            ItemStack it = build("flags", f, "estado", label);
            ItemMeta meta = it.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<String>();
                lore.add(Msg.color(Msg.fill(cfg.getString("menus.flags-mundo.estado-linha", " &8• &7Para o mundo todo: {estado}"), "estado", label)));
                for (String l : cfg.getStringList("menus.flags-mundo.lore")) lore.add(Msg.color(l));
                meta.setLore(lore);
                it.setItemMeta(meta);
            }
            it = swapIcon(it, stateIcon("flags-mundo", key));
            m.set(slot("flags", f, listSlot(i)), it, e -> {
                if (e.getClick() == ClickType.RIGHT || e.getClick() == ClickType.SHIFT_RIGHT) {
                    act().setWorldFlag(p, f, null);
                } else {
                    act().setWorldFlag(p, f, forced == null ? Boolean.TRUE : !forced);
                }
                flagsMundo(p);
            });
            i++;
        }
        back(m, e -> admin(p));
        open(p, m);
    }

    // ---------------------------------------------------------------- bioma / borda

    public void bioma(final Player p, final Plot plot) {
        Menu m = create("bioma", 4, "id", plot.id());
        fillBiomes(m, b -> act().setBiome(p, plot, b));
        back(m, e -> gerenciar(p, plot));
        open(p, m);
    }

    /** Preenche o menu com os biomas de menus.yml > bioma.opcoes; pick é chamado com o bioma clicado. */
    private void fillBiomes(Menu m, final Consumer<Biome> pick) {
        ConfigurationSection s = cfg.getConfigurationSection("menus.bioma.opcoes");
        int slot = 10;
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            final Biome b;
            try {
                b = Biome.valueOf(key.toUpperCase());
            } catch (IllegalArgumentException ex) {
                continue;
            }
            ItemStack it = new ItemStack(opt(s.getString(key + ".material"), Material.GRASS_BLOCK));
            ItemMeta meta = it.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(Msg.color(s.getString(key + ".nome", key)));
                meta.addItemFlags(ItemFlag.values());
                it.setItemMeta(meta);
            }
            m.set(slot, it, e -> pick.accept(b));
            slot++;
            if (slot % 9 == 8) slot += 2;
        }
    }

    public void borda(final Player p, final Plot plot) {
        Menu m = create("borda", 4, "id", plot.id());
        int slot = 10;
        for (String name : cfg.getStringList("menus.borda.opcoes")) {
            final Material mat = Material.matchMaterial(name);
            if (mat == null) continue;
            ItemStack it = build("borda", "opcao", "material", mat.name().toLowerCase().replace('_', ' '));
            it.setType(mat);
            m.set(slot, it, e -> act().setWall(p, plot, mat));
            slot++;
            if (slot % 9 == 8) slot += 2;
        }
        back(m, e -> gerenciar(p, plot));
        open(p, m);
    }

    /** Parede = enchimento do muro. */
    public void parede(final Player p, final Plot plot) {
        Menu m = create("parede", 4, "id", plot.id());
        int slot = 10;
        for (String name : cfg.getStringList("menus.parede.opcoes")) {
            final Material mat = Material.matchMaterial(name);
            if (mat == null || !PlotActions.validWallBlock(mat)) continue;
            ItemStack it = build("parede", "opcao", "material", mat.name().toLowerCase().replace('_', ' '));
            it.setType(mat);
            m.set(slot, it, e -> act().setParede(p, plot, mat));
            slot++;
            if (slot % 9 == 8) slot += 2;
            if (slot >= 31) break;
        }
        m.set(slot("parede", "padrao", 35), build("parede", "padrao"), e -> act().setParede(p, plot, null));
        back(m, e -> gerenciar(p, plot));
        open(p, m);
    }

    private static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    /** Mesclar: uma seta por direção (norte em cima, sul embaixo, oeste à esquerda, leste à direita). */
    public void mesclar(final Player p, final Plot plot) {
        final PlotActions a = act();
        Menu m = create("mesclar", 4, "id", plot.id());
        m.set(slot("mesclar", "info", 13), build("mesclar", "info", "id", plot.id(), "grupo", a.group(plot).size(),
            "preco", fmt(p.hasPermission("coreplots.gratis") ? 0 : pl.getConfig().getDouble("economia.precos.mesclar", 0))), null);
        int[] slots = {4, 14, 22, 12}; // norte, leste, sul, oeste (mesma ordem de Plot.DIRS)
        for (int k = 0; k < 4; k++) {
            final int dir = Plot.DIRS[k];
            String nome = cap(a.dirName(dir));
            String problem = a.mergeProblem(plot, dir);
            if (plot.isMerged(dir)) {
                m.set(slots[k], build("mesclar", "mesclado", "direcao", nome),
                    e -> { p.closeInventory(); a.unmerge(p, plot, dir); });
            } else if (problem == null) {
                m.set(slots[k], build("mesclar", "disponivel", "direcao", nome),
                    e -> { p.closeInventory(); a.merge(p, plot, dir); });
            } else {
                m.set(slots[k], build("mesclar", "indisponivel", "direcao", nome,
                    "motivo", pl.msg().get(problem, "direcao", a.dirName(dir), "limite", pl.getConfig().getInt("mesclar.max-terrenos", 0))), null);
            }
        }
        back(m, e -> gerenciar(p, plot));
        open(p, m);
    }

    private Material opt(String name, Material def) {
        Material m = name == null ? null : Material.matchMaterial(name);
        return m == null ? def : m;
    }

    // ---------------------------------------------------------------- venda

    public void venda(final Player p, final Plot plot, final double start) { venda(p, plot, start, null); }

    /**
     * Menu de venda: economia (abre uma lista), valor (digitado no chat), confirmar e voltar.
     * O valor só guarda o preço; o terreno só entra à venda no botão de confirmar.
     */
    public void venda(final Player p, final Plot plot, final double start, final String currency) {
        final PlotActions a = act();
        final double price = Math.max(0, start);
        final List<String> opts = pl.economy().opcoes();
        final String cur = currency != null && opts.contains(currency) ? currency
            : opts.contains(pl.economy().padrao()) ? pl.economy().padrao() : opts.isEmpty() ? "" : opts.get(0);
        final String moedaTxt = pl.economy().rotulo(cur);
        final String precoTxt = price > 0 ? pl.economy().fmt(price, cur) : "-";
        Menu m = create("venda", 3, "id", plot.id());

        m.set(slot("venda", "moeda", 11), build("venda", "moeda", "moeda", moedaTxt),
            e -> economias(p, plot, price, cur, 0));

        m.set(slot("venda", "preco", 15), build("venda", "preco", "moeda", moedaTxt, "preco", precoTxt),
            e -> ask(p, "digite-preco", new Object[] {"moeda", moedaTxt}, txt -> {
                double v;
                try {
                    v = Double.parseDouble(txt.trim().replace(",", "."));
                } catch (NumberFormatException ex) {
                    v = -1;
                }
                if (v <= 0 || Double.isNaN(v) || Double.isInfinite(v)) {
                    pl.msg().send(p, "preco-invalido");
                    venda(p, plot, price, cur);
                    return;
                }
                venda(p, plot, v, cur);
            }, () -> venda(p, plot, price, cur)));

        m.set(slot("venda", "confirmar", 13), build("venda", "confirmar", "preco", precoTxt, "moeda", moedaTxt), e -> {
            if (price <= 0) {
                pl.msg().send(p, "preco-invalido");
                return;
            }
            p.closeInventory();
            a.sell(p, plot, price, cur);
        });

        back(m, e -> gerenciar(p, plot));
        open(p, m);
    }

    /** Lista das economias detectadas (mesmo posicionamento das outras listas). Clicar escolhe e volta ao menu de venda. */
    public void economias(final Player p, final Plot plot, final double price, final String atual, final int page) {
        final List<String> opts = pl.economy().opcoes();
        Menu m = create("economias", 6, "id", plot.id());
        int per = LIST_PER_PAGE;
        int pages = Math.max(1, (opts.size() + per - 1) / per);
        int pg = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < per && pg * per + i < opts.size(); i++) {
            final String o = opts.get(pg * per + i);
            String key = o.equals(atual) ? "economia-ativa" : "economia";
            m.set(listSlot(i), build("economias", key, "moeda", pl.economy().rotulo(o), "exemplo", pl.economy().fmt(1000, o)),
                e -> venda(p, plot, price, o));
        }
        final int fpg = pg;
        if (pg > 0) m.set(48, nav("anterior"), e -> economias(p, plot, price, atual, fpg - 1));
        if (pg < pages - 1) m.set(50, nav("proximo"), e -> economias(p, plot, price, atual, fpg + 1));
        back(m, e -> venda(p, plot, price, atual));
        open(p, m);
    }

    // ---------------------------------------------------------------- confirmar

    public void confirm(final Player p, String key, final Runnable action) {
        String title = Msg.color(cfg.getString("menus.confirmar.titulos." + key, "&8Confirmar"));
        Menu m = new Menu(title, rows("confirmar", 3));
        m.set(slot("confirmar", "sim", 11), build("confirmar", "sim", "acao", ChatColor.stripColor(title)), e -> { p.closeInventory(); action.run(); });
        m.set(slot("confirmar", "nao", 15), build("confirmar", "nao"), e -> p.closeInventory());
        open(p, m);
    }

    // ---------------------------------------------------------------- criar mundo (só admin, nunca automático)
    //
    // Fluxo: hub -> geometria | alturas | blocos (-> escolher bloco) | opções | bioma -> confirmar.
    // O admin edita um rascunho (WorldSpec) guardado em memória; só "Criar mundo" grava no banco e gera.

    private final java.util.Map<UUID, WorldSpec> drafts = new java.util.HashMap<UUID, WorldSpec>();
    /** Nome do mundo em que o admin está trabalhando (existente = editar; ainda não existe = criar). */
    private final java.util.Map<UUID, String> targets = new java.util.HashMap<UUID, String>();

    private WorldSpec draft(Player p) {
        WorldSpec d = drafts.get(p.getUniqueId());
        if (d == null) {
            String n = targets.get(p.getUniqueId());
            WorldEntry e = n == null ? null : pl.worldEntry(n);
            d = e != null ? e.spec.copy() : WorldSpec.fromConfig(pl.worldCfg());
            d.name = n;
            drafts.put(p.getUniqueId(), d);
        }
        return d;
    }

    /** A grade (tamanho/rua/deslocamento) do mundo ativo não muda enquanto houver terrenos. */
    private boolean geoLocked(WorldSpec d) {
        WorldEntry e = pl.worldEntry(d.name);
        return e != null && e == pl.activeEntry() && !pl.plots().all().isEmpty();
    }

    /** Vale para criar e para editar o mundo: só admin, e não durante uma regeneração. */
    private boolean canCreate(Player p) {
        if (!p.hasPermission("coreplots.admin.criarmundo")) {
            pl.msg().send(p, "sem-permissao", "permissao", "coreplots.admin.criarmundo");
            return false;
        }
        if (pl.regenerating()) {
            pl.msg().send(p, "regenerando-em-andamento");
            return false;
        }
        return true;
    }

    private String yn(boolean v) { return pl.msg().get(v ? "ligado" : "desligado"); }

    private static String mixText(BlockMix m, String none) { return m == null ? none : m.pretty(); }

    /** Todos os placeholders de um rascunho / mundo, para qualquer item dos menus de criação. */
    private Object[] values(WorldSpec s) {
        String none = ChatColor.stripColor(pl.msg().get("nenhuma"));
        return new Object[] {
            "nome", s.name == null ? "?" : s.name,
            "tamanho", s.size, "largura-rua", s.road, "offx", s.offX, "offz", s.offZ,
            "altura-plot", s.plotY, "altura-rua", s.roadY, "altura-muro", s.wallY,
            "gen-min", s.genMin, "gen-max", s.genMax,
            "b-enchimento", mixText(s.filling, none), "b-camada", mixText(s.layer, none), "b-piso", mixText(s.floor, none),
            "b-rua", mixText(s.roadBlock, none), "b-muro-enchimento", mixText(s.wallFilling, none),
            "b-muro-livre", mixText(s.wallFree, none), "b-muro-ocupado", mixText(s.wallClaimed, none),
            "bedrock", yn(s.bedrock), "topo", yn(s.placeTopBlock), "bioma", s.biome.name().toLowerCase().replace('_', ' ')
        };
    }

    private static Object[] join(Object[] a, Object... b) {
        Object[] r = new Object[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    // ---------------------------------------------------------------- mundos (só admin)
    //
    // Pode haver vários mundos (nomeados), mas só um é o ativo: o que os jogadores usam.

    private Object[] worldValues(WorldEntry e) {
        boolean on = e == pl.activeEntry();
        return join(values(e.spec), "terrenos", on ? pl.plotCount() : 0,
            "status", pl.msg().get(on ? "mundo-status-ativo" : "mundo-status-inativo"));
    }

    /** Lista dos mundos, com o botão para criar um novo. */
    public void mundos(final Player p) {
        if (!act().isAdmin(p)) {
            pl.msg().send(p, "sem-permissao");
            return;
        }
        List<WorldEntry> list = pl.worldList();
        Menu m = create("mundos", 5, "total", list.size(), "max", CorePlots.MAX_WORLDS);
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21};
        for (int i = 0; i < Math.min(slots.length, list.size()); i++) {
            final WorldEntry e = list.get(i);
            String key = e == pl.activeEntry() ? "ativo" : "inativo";
            m.set(slots[i], build("mundos", key, worldValues(e)), ev -> mundo(p, e));
        }
        m.set(slot("mundos", "novo", 4), build("mundos", "novo", "total", list.size(), "max", CorePlots.MAX_WORLDS), ev -> novoMundo(p));
        back(m, ev -> admin(p));
        open(p, m);
    }

    /** Ações de um mundo: ir até ele, ativar, editar e deletar. */
    public void mundo(final Player p, final WorldEntry e) {
        if (!act().isAdmin(p)) {
            pl.msg().send(p, "sem-permissao");
            return;
        }
        final boolean on = e == pl.activeEntry();
        Object[] kv = worldValues(e);
        Menu m = create("mundo", 3, kv);
        m.set(slot("mundo", "info", 4), build("mundo", "info", kv), null);
        m.set(slot("mundo", "teleportar", 10), build("mundo", "teleportar", kv), ev -> { p.closeInventory(); pl.irMundo(p, e.name); });
        if (on) {
            m.set(slot("mundo", "ativar", 12), build("mundo", "ja-ativo", kv), null);
        } else {
            m.set(slot("mundo", "ativar", 12), build("mundo", "ativar", kv), ev -> {
                pl.ativarMundo(p, e.name);
                mundo(p, e);
            });
        }
        m.set(slot("mundo", "editar", 14), build("mundo", "editar", kv), ev -> editarMundo(p, e));
        m.set(slot("mundo", "deletar", 16), build("mundo", "deletar", kv), ev -> {
            if (on && pl.plotCount() > 0) pl.msg().send(p, "mundo-delete-aviso", "nome", e.name, "total", pl.plotCount());
            confirm(p, "deletar", () -> {
                pl.deletarMundo(p, e.name);
                Bukkit.getScheduler().runTask(pl.getLoader(), new Runnable() {
                    @Override public void run() { if (p.isOnline()) mundos(p); }
                });
            });
        });
        back(m, ev -> mundos(p));
        open(p, m);
    }

    /** Pergunta o nome no chat e abre o editor de um mundo novo (com os valores iniciais do mundo.yml). */
    private void novoMundo(final Player p) {
        if (!canCreate(p)) return;
        if (pl.worldList().size() >= CorePlots.MAX_WORLDS) {
            pl.msg().send(p, "mundo-limite", "max", CorePlots.MAX_WORLDS);
            return;
        }
        ask(p, "digite-nome-mundo", new Object[0], txt -> {
            String n = txt.trim().toLowerCase(java.util.Locale.ROOT);
            if (!CorePlots.validWorldName(n)) {
                pl.msg().send(p, "mundo-nome-invalido", "nome", txt);
                mundos(p);
                return;
            }
            if (pl.worldEntry(n) != null || Bukkit.getWorld(n) != null) {
                pl.msg().send(p, "mundo-existe", "nome", n);
                mundos(p);
                return;
            }
            drafts.remove(p.getUniqueId());
            targets.put(p.getUniqueId(), n);
            criarMundo(p);
        }, () -> mundos(p));
    }

    /** Abre o editor com os valores atuais de um mundo existente. */
    private void editarMundo(final Player p, WorldEntry e) {
        if (!canCreate(p)) return;
        drafts.remove(p.getUniqueId());
        targets.put(p.getUniqueId(), e.name);
        criarMundo(p);
    }

    /** Hub de criação (mundo ainda não existe) ou de edição (mundo já criado). */
    public void criarMundo(final Player p) {
        if (!canCreate(p)) return;
        if (targets.get(p.getUniqueId()) == null) {
            mundos(p);
            return;
        }
        final WorldSpec d = draft(p);
        final WorldEntry target = pl.worldEntry(d.name);
        final boolean edit = target != null;
        Object[] kv = values(d);
        Menu m = create(edit ? "editar-mundo" : "criar-mundo", 4, kv);
        m.set(slot("criar-mundo", "geometria", 10), build("criar-mundo", "geometria", kv), e -> {
            if (geoLocked(d)) {
                pl.msg().send(p, "geometria-travada");
                return;
            }
            criarGeometria(p);
        });
        m.set(slot("criar-mundo", "alturas", 11), build("criar-mundo", "alturas", kv), e -> criarAlturas(p));
        m.set(slot("criar-mundo", "blocos", 12), build("criar-mundo", "blocos", kv), e -> criarBlocos(p));
        m.set(slot("criar-mundo", "opcoes", 13), build("criar-mundo", "opcoes", kv), e -> criarOpcoes(p));
        m.set(slot("criar-mundo", "bioma", 14), build("criar-mundo", "bioma", kv), e -> criarBioma(p));
        if (edit) {
            m.set(slot("editar-mundo", "descartar", 16), build("editar-mundo", "descartar", kv), e -> {
                drafts.remove(p.getUniqueId());
                criarMundo(p);
            });
            m.set(slot("editar-mundo", "aplicar", 20), build("editar-mundo", "aplicar", kv), e -> {
                if (!canCreate(p)) return;
                p.closeInventory();
                drafts.remove(p.getUniqueId());
                targets.remove(p.getUniqueId());
                pl.aplicarMundo(p, d.name, d, false);
            });
            m.set(slot("editar-mundo", "aplicar-regenerar", 24), build("editar-mundo", "aplicar-regenerar", kv),
                e -> confirm(p, "regenerar", () -> {
                    if (!canCreate(p)) return;
                    drafts.remove(p.getUniqueId());
                    targets.remove(p.getUniqueId());
                    pl.aplicarMundo(p, d.name, d, true);
                }));
            back(m, e -> { drafts.remove(p.getUniqueId()); targets.remove(p.getUniqueId()); mundo(p, target); });
        } else {
            m.set(slot("criar-mundo", "padroes", 16), build("criar-mundo", "padroes", kv), e -> {
                drafts.remove(p.getUniqueId());
                criarMundo(p);
            });
            m.set(slot("criar-mundo", "confirmar", 22), build("criar-mundo", "confirmar", kv), e -> {
                if (!canCreate(p)) return;
                if (pl.worldEntry(d.name) != null) {
                    pl.msg().send(p, "mundo-existe", "nome", d.name);
                    return;
                }
                p.closeInventory();
                drafts.remove(p.getUniqueId());
                targets.remove(p.getUniqueId());
                pl.criarMundo(p, d.name, d);
            });
            back(m, e -> { drafts.remove(p.getUniqueId()); targets.remove(p.getUniqueId()); mundos(p); });
        }
        open(p, m);
    }

    /** Abre o hub já a partir de uma tela de criação (voltar). */
    private Consumer<InventoryClickEvent> toHub(final Player p) {
        return e -> criarMundo(p);
    }

    // ---- entrada por chat: o item é clicado, o menu fecha e a próxima mensagem do admin vira o valor

    private final java.util.Map<UUID, Runnable[]> awaiting = new java.util.concurrent.ConcurrentHashMap<UUID, Runnable[]>();
    private final java.util.Map<UUID, Consumer<String>> awaitingText = new java.util.concurrent.ConcurrentHashMap<UUID, Consumer<String>>();

    /** Fecha o menu, mostra a pergunta e entrega a próxima mensagem do chat a onText. "cancelar" chama reopen. */
    private void ask(Player p, String prompt, Object[] kv, Consumer<String> onText, Runnable reopen) {
        p.closeInventory();
        awaitingText.put(p.getUniqueId(), onText);
        awaiting.put(p.getUniqueId(), new Runnable[] {reopen});
        pl.msg().send(p, prompt, kv);
        pl.msg().send(p, "digite-cancelar");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(final AsyncPlayerChatEvent e) {
        final UUID id = e.getPlayer().getUniqueId();
        final Consumer<String> h = awaitingText.remove(id);
        if (h == null) return;
        final Runnable[] re = awaiting.remove(id);
        e.setCancelled(true);
        final String text = e.getMessage().trim();
        final Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(pl.getLoader(), new Runnable() {
            @Override public void run() {
                if (!p.isOnline()) return;
                if (text.equalsIgnoreCase("cancelar")) {
                    pl.msg().send(p, "cancelado");
                    if (re != null && re[0] != null) re[0].run();
                    return;
                }
                h.accept(text);
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        awaitingText.remove(e.getPlayer().getUniqueId());
        awaiting.remove(e.getPlayer().getUniqueId());
        drafts.remove(e.getPlayer().getUniqueId());
        targets.remove(e.getPlayer().getUniqueId());
    }

    /** Item de número do rascunho: clique, digite no chat. min/max só orientam (o valor é ajustado ao limite válido). */
    private void num(final Player p, Menu m, final String menu, String key, int slot, final WorldSpec d,
                     final java.util.function.IntSupplier get, final java.util.function.IntConsumer set,
                     int min, int max, final Runnable reopen) {
        final Object[] kv = join(values(d), "valor", get.getAsInt(), "min", min, "max", max,
            "rotulo", cfg.getString("menus." + menu + ".itens." + key + ".rotulo", key));
        m.set(slot, build(menu, key, kv), e -> ask(p, "digite-numero", kv, txt -> {
            int v;
            try {
                v = Integer.parseInt(txt.trim());
            } catch (NumberFormatException ex) {
                pl.msg().send(p, "numero-invalido", "texto", txt);
                reopen.run();
                return;
            }
            set.accept(v);
            d.normalize();
            pl.msg().send(p, "valor-ajustado", "rotulo", kv[kv.length - 1], "valor", get.getAsInt());
            reopen.run();
        }, reopen));
    }

    // ---- geometria: plot.size, road.width, road.offset.x / road.offset.z

    private void criarGeometria(final Player p) {
        if (!canCreate(p)) return;
        final WorldSpec d = draft(p);
        if (geoLocked(d)) {
            pl.msg().send(p, "geometria-travada");
            return;
        }
        Menu m = create("criar-geometria", 3, values(d));
        Runnable again = () -> criarGeometria(p);
        num(p, m, "criar-geometria", "tamanho", slot("criar-geometria", "tamanho", 10), d, () -> d.size, v -> d.size = v,
            WorldSpec.SIZE_MIN, WorldSpec.SIZE_MAX, again);
        num(p, m, "criar-geometria", "rua", slot("criar-geometria", "rua", 12), d, () -> d.road, v -> d.road = v,
            WorldSpec.ROAD_MIN, WorldSpec.ROAD_MAX, again);
        num(p, m, "criar-geometria", "offx", slot("criar-geometria", "offx", 14), d, () -> d.offX, v -> d.offX = v,
            WorldSpec.OFFSET_MIN, WorldSpec.OFFSET_MAX, again);
        num(p, m, "criar-geometria", "offz", slot("criar-geometria", "offz", 16), d, () -> d.offZ, v -> d.offZ = v,
            WorldSpec.OFFSET_MIN, WorldSpec.OFFSET_MAX, again);
        back(m, toHub(p));
        open(p, m);
    }

    // ---- alturas: plot.height, road.height, wall.height, world.min_gen_height, world.max_gen_height

    private void criarAlturas(final Player p) {
        if (!canCreate(p)) return;
        final WorldSpec d = draft(p);
        Menu m = create("criar-alturas", 3, values(d));
        Runnable again = () -> criarAlturas(p);
        int lo = d.genMin + 2;
        int hi = d.genMax - 2;
        num(p, m, "criar-alturas", "plot", slot("criar-alturas", "plot", 10), d, () -> d.plotY, v -> d.plotY = v, lo, hi, again);
        num(p, m, "criar-alturas", "rua", slot("criar-alturas", "rua", 11), d, () -> d.roadY, v -> d.roadY = v, lo, hi, again);
        num(p, m, "criar-alturas", "muro", slot("criar-alturas", "muro", 12), d, () -> d.wallY, v -> d.wallY = v, lo, hi, again);
        num(p, m, "criar-alturas", "genmin", slot("criar-alturas", "genmin", 14), d, () -> d.genMin, v -> d.genMin = v,
            WorldSpec.WORLD_MIN, WorldSpec.WORLD_MAX - 32, again);
        num(p, m, "criar-alturas", "genmax", slot("criar-alturas", "genmax", 15), d, () -> d.genMax, v -> d.genMax = v,
            d.genMin + 32, WorldSpec.WORLD_MAX, again);
        back(m, toHub(p));
        open(p, m);
    }

    // ---- blocos: plot.filling, plot.floor, camada, road.block, wall.filling, wall.block, wall.block_claimed

    private enum BlockAttr {
        ENCHIMENTO("enchimento"), CAMADA("camada"), PISO("piso"), RUA("rua"),
        MURO_ENCHIMENTO("muro-enchimento"), MURO_LIVRE("muro-livre"), MURO_OCUPADO("muro-ocupado");

        final String key;
        BlockAttr(String key) { this.key = key; }

        BlockMix get(WorldSpec s) {
            switch (this) {
                case ENCHIMENTO: return s.filling;
                case CAMADA: return s.layer;
                case PISO: return s.floor;
                case RUA: return s.roadBlock;
                case MURO_ENCHIMENTO: return s.wallFilling;
                case MURO_LIVRE: return s.wallFree;
                default: return s.wallClaimed;
            }
        }

        void set(WorldSpec s, BlockMix v) {
            switch (this) {
                case ENCHIMENTO: s.filling = v; break;
                case CAMADA: s.layer = v; break;
                case PISO: s.floor = v; break;
                case RUA: s.roadBlock = v; break;
                case MURO_ENCHIMENTO: s.wallFilling = v; break;
                case MURO_LIVRE: s.wallFree = v; break;
                default: s.wallClaimed = v; break;
            }
        }
    }

    private void criarBlocos(final Player p) {
        if (!canCreate(p)) return;
        final WorldSpec d = draft(p);
        final Object[] kv = values(d);
        Menu m = create("criar-blocos", 4, kv);
        int def = 10;
        for (final BlockAttr a : BlockAttr.values()) {
            ItemStack it = build("criar-blocos", a.key, kv);
            BlockMix cur = a.get(d);
            if (cur != null) it.setType(cur.first());
            final String rotulo = cfg.getString("menus.criar-blocos.itens." + a.key + ".rotulo", a.key);
            m.set(slot("criar-blocos", a.key, def++), it, e -> ask(p,
                a == BlockAttr.CAMADA ? "digite-bloco-camada" : "digite-bloco",
                join(kv, "rotulo", rotulo, "atual", mixText(a.get(d), "nenhuma")),
                txt -> {
                    String t = txt.trim();
                    if (a == BlockAttr.CAMADA && (t.equalsIgnoreCase("nenhuma") || t.equalsIgnoreCase("nenhum"))) {
                        d.layer = null;
                        pl.msg().send(p, "valor-ajustado", "rotulo", rotulo, "valor", "nenhuma");
                        criarBlocos(p);
                        return;
                    }
                    // "stone brick slab" vira STONE_BRICK_SLAB; vírgulas separam os itens da mistura
                    t = t.replaceAll("\\s*,\\s*", ",").replaceAll("\\s*:\\s*", ":").replace(' ', '_');
                    BlockMix mix = BlockMix.parse(t, null);
                    if (mix == null) {
                        pl.msg().send(p, "bloco-invalido", "texto", txt);
                    } else {
                        a.set(d, mix);
                        pl.msg().send(p, "valor-ajustado", "rotulo", rotulo, "valor", mix.pretty());
                    }
                    criarBlocos(p);
                }, () -> criarBlocos(p)));
        }
        back(m, toHub(p));
        open(p, m);
    }

    // ---- opções: plot.bedrock, wall.place_top_block

    private void criarOpcoes(final Player p) {
        if (!canCreate(p)) return;
        final WorldSpec d = draft(p);
        Object[] kv = values(d);
        Menu m = create("criar-opcoes", 3, kv);
        m.set(slot("criar-opcoes", "bedrock", 11), build("criar-opcoes", "bedrock", kv), e -> { d.bedrock = !d.bedrock; criarOpcoes(p); });
        m.set(slot("criar-opcoes", "topo", 15), build("criar-opcoes", "topo", kv), e -> { d.placeTopBlock = !d.placeTopBlock; criarOpcoes(p); });
        back(m, toHub(p));
        open(p, m);
    }

    // ---- bioma do mundo: plot.biome

    private void criarBioma(final Player p) {
        if (!canCreate(p)) return;
        final WorldSpec d = draft(p);
        Menu m = create("criar-bioma", 4, values(d));
        fillBiomes(m, b -> { d.biome = b; criarMundo(p); });
        back(m, toHub(p));
        open(p, m);
    }

    // ---------------------------------------------------------------- admin / economia

    public void admin(final Player p) {
        if (!act().isAdmin(p)) {
            pl.msg().send(p, "sem-permissao");
            return;
        }
        final EconomyLink eco = pl.economy();
        Menu m = new Menu(Msg.color(cfg.getString("menus.admin.titulo", "admin")), Math.max(5, rows("admin", 6)));
        m.set(slot("admin", "fonte", 4), build("admin", "fonte", "fonte", eco.fonte(), "moeda", eco.moeda().isEmpty() ? "-" : eco.moeda()), null);
        List<String> moedas = eco.moedas();
        List<Integer> ms = cfg.getIntegerList("menus.admin.moedas-slots");
        if (ms.isEmpty()) for (int i = 9; i < 27; i++) ms.add(i);
        for (int i = 0; i < Math.min(ms.size(), moedas.size()); i++) {
            final String c = moedas.get(i);
            boolean sel = c.equalsIgnoreCase(eco.moeda());
            m.set(ms.get(i), build("admin", "moeda", "moeda", c, "selecionada", pl.msg().get(sel ? "sim" : "nao")),
                e -> { if (!act().perm(p, "coreplots.admin.economia")) return; eco.setMoeda(c); admin(p); });
        }
        String[] recursos = {"mesclar", "borda", "parede"};
        int[] recSlots = {29, 31, 33};
        for (int i = 0; i < recursos.length; i++) {
            final String r = recursos[i];
            m.set(slot("admin", "recurso-" + r, recSlots[i]), build("admin", "recurso-" + r, "estado", yn(act().recurso(r))),
                e -> { if (!act().perm(p, "coreplots.admin.recursos")) return; act().setRecurso(r, !act().recurso(r)); admin(p); });
        }
        m.set(slot("admin", "mundos", 37), build("admin", "mundos", "total", pl.worldList().size(), "max", CorePlots.MAX_WORLDS,
            "ativo", pl.activeEntry() == null ? ChatColor.stripColor(pl.msg().get("nenhuma")) : pl.activeEntry().name), e -> mundos(p));
        if (pl.worldReady()) m.set(slot("admin", "mundo-info", 39), build("admin", "mundo-info", values(pl.spec())), null);
        if (pl.worldReady()) m.set(slot("admin", "flags-mundo", 47), build("admin", "flags-mundo"), e -> flagsMundo(p));
        m.set(slot("admin", "recarregar", 41), build("admin", "recarregar"), e -> { if (!act().perm(p, "coreplots.admin.reload")) return; pl.reloadAll(); admin(p); });
        m.set(slot("admin", "debug", 43), build("admin", "debug"), e -> { p.closeInventory(); p.performCommand("plot admin economia debug"); });
        back(m, e -> principal(p));
        open(p, m);
    }
}
