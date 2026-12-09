package br.com.coreplugins.plots;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import br.com.coreplugins.api.ProductPlugin;

/**
 * corePlots - terrenos para Rankup (produto CorePlugins).
 * Mundo infinito próprio, menus para tudo e economia detectada automaticamente.
 */
public final class CorePlots extends ProductPlugin {
    /** Todos os mundos registrados (criados pelo admin). Só {@link #active} é usado pelos jogadores. */
    private final Map<String, WorldEntry> worlds = new LinkedHashMap<String, WorldEntry>();
    private WorldEntry active;
    private PlotManager plots;
    private PlotActions actions;
    private EconomyLink economy;
    private Msg msg;
    private Menus menus;
    private Database db;
    private FileConfiguration worldCfg;
    private boolean dbOk;
    private volatile boolean regenerating;
    private final List<BukkitTask> tasks = new ArrayList<BukkitTask>();

    public static CorePlots get() { return getPlugin(CorePlots.class); }

    private Perms perms;
    private Aliases aliases;
    private PlotCommand plotCmd;

    public Aliases aliases() { return aliases; }

    public Perms perms() { return perms; }

    @Override
    public void onEnable() {
        if (!isLoadedByLoader()) {
            getLogger().severe("O corePlots precisa do corePlugins (loader).");
            return;
        }
        perms = new Perms(this);
        perms.register();
        saveDefaultConfig();
        loadWorldCfg();
        // inicialização pesada 1 tick depois: os outros plugins (Vault etc.) já terminaram de carregar
        track(Bukkit.getScheduler().runTaskLater(getLoader(), new Runnable() {
            @Override public void run() { start(); }
        }, 1L));
    }

    private void start() {
        // reaplica os padrões 1 tick depois: se o loader registrou as permissões depois do onEnable, os padrões do plugin.yml prevalecem
        perms.register();
        for (String n : perms.nodes()) {
            org.bukkit.permissions.Permission pp = Bukkit.getPluginManager().getPermission(n);
            getLogger().info("permissão " + n + " padrão=" + (pp == null ? "NÃO REGISTRADA" : pp.getDefault().name()));
        }
        if (!isEnabled()) return;
        msg = new Msg(this);
        PlotCommand cmd = new PlotCommand(this);
        plotCmd = cmd;
        aliases = new Aliases(this);
        aliases.load();
        aliases.registerCommands(cmd);
        PluginCommand pc = getCommand("plot");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
        // banco de dados (sqlite ou mysql) é obrigatório: sem ele o plugin não funciona
        db = new Database(this);
        try {
            db.connect();
        } catch (Throwable t) {
            getLogger().severe("BANCO DE DADOS INDISPONÍVEL (obrigatório): " + t.getMessage()
                + " - confira a seção 'banco' do config.yml (tipo: sqlite ou mysql) e reinicie. O corePlots ficará parado.");
            return;
        }
        plots = new PlotManager(this);
        try {
            plots.load();
            dbOk = true;
        } catch (Throwable t) {
            getLogger().severe("Falha ao ler os terrenos do banco: " + t);
            return;
        }
        economy = new EconomyLink(this);
        economy.refresh();
        actions = new PlotActions(this);
        menus = new Menus(this);
        registerEvents(new PlotListener(this));
        registerEvents(menus);
        track(Bukkit.getScheduler().runTaskTimer(getLoader(), new Runnable() {
            @Override public void run() { economy.refresh(); }
        }, 20L, 100L));

        // os mundos só existem depois que um admin os cria pelo menu; depois disso são recarregados a cada partida
        try {
            loadWorlds();
        } catch (Throwable t) {
            getLogger().severe("Falha ao ler a configuração dos mundos no banco: " + t);
        }
    }

    // ---------------------------------------------------------------- mundos
    //
    // O admin pode criar vários mundos (com nome), para testar, mas só UM é o ativo: é nele que os jogadores
    // adquirem terrenos. Os dados de cada mundo ficam no banco (tabela meta, prefixo "mundo.<nome>.");
    // "mundos" guarda a lista de nomes e "mundo-ativo" o nome do ativo ("" = nenhum).

    public static final int MAX_WORLDS = 10;

    /** Nome de mundo novo: minúsculas, números, '_' e '-', de 2 a 24 caracteres (vira o nome da pasta). */
    public static boolean validWorldName(String n) {
        return n != null && n.matches("[a-z0-9_-]{2,24}");
    }

    public List<WorldEntry> worldList() { return new ArrayList<WorldEntry>(worlds.values()); }

    public WorldEntry worldEntry(String name) {
        return name == null ? null : worlds.get(name.toLowerCase(Locale.ROOT));
    }

    public WorldEntry activeEntry() { return active; }

    /** O mundo é um dos mundos de terrenos (ativo ou não)? */
    public boolean isPlotWorld(World w) {
        if (w == null) return false;
        for (WorldEntry e : worlds.values()) if (w.equals(e.world)) return true;
        return false;
    }

    public int plotCount() { return plots == null ? 0 : plots.all().size(); }

    private void saveWorldList() {
        try {
            StringBuilder sb = new StringBuilder();
            for (String n : worlds.keySet()) {
                if (sb.length() > 0) sb.append(',');
                sb.append(n);
            }
            db.setMeta("mundos", sb.toString());
        } catch (Throwable t) {
            getLogger().severe("Não foi possível gravar a lista de mundos no banco: " + t);
        }
    }

    private void setActive(WorldEntry e) {
        active = e;
        try {
            db.setMeta("mundo-ativo", e == null ? "" : e.name);
        } catch (Throwable t) {
            getLogger().severe("Não foi possível gravar o mundo ativo no banco: " + t);
        }
    }

    /** Lê os mundos gravados no banco, carrega todos no servidor e define o ativo. */
    private void loadWorlds() throws java.sql.SQLException {
        worlds.clear();
        active = null;
        String list = db.meta("mundos");
        if (list == null) {
            // versão antiga: um mundo só, gravado com o prefixo "mundo." e nomeado no mundo.yml
            WorldSpec legacy = WorldSpec.load(worldCfg(), db, WorldSpec.LEGACY_PREFIX);
            if (legacy != null) {
                String n = worldCfg().getString("nome", "plots");
                if (n == null || !n.matches("[A-Za-z0-9_.-]{1,24}")) n = "plots";
                legacy.save(db, WorldSpec.prefix(n));
                db.setMeta("mundos", n);
                db.setMeta("mundo-ativo", n);
                list = n;
                getLogger().info("Mundo antigo '" + n + "' migrado para o formato de vários mundos.");
            }
        }
        if (list == null || list.trim().isEmpty()) {
            getLogger().info("corePlots ligado, mas nenhum mundo de terrenos foi criado ainda. "
                + "Um admin deve usar /plot > Administração > Mundos.");
            return;
        }
        for (String raw : list.split(",")) {
            String n = raw.trim();
            if (n.isEmpty()) continue;
            WorldSpec sp = WorldSpec.load(worldCfg(), db, WorldSpec.prefix(n));
            if (sp == null) {
                getLogger().warning("Mundo '" + n + "' está na lista mas sem valores no banco: ignorado.");
                continue;
            }
            WorldEntry e = new WorldEntry(n, sp);
            createWorld(e);
            if (e.world == null) {
                getLogger().severe("O mundo '" + n + "' está registrado no banco mas não pôde ser carregado.");
                continue;
            }
            worlds.put(n, e);
        }
        String act = db.meta("mundo-ativo");
        WorldEntry chosen = act == null ? null : worlds.get(act);
        if (chosen == null && act == null && !worlds.isEmpty()) chosen = worlds.values().iterator().next();
        if (chosen != null) {
            active = chosen;
            if (act == null) setActive(chosen);
            getLogger().info("corePlots ligado. " + worlds.size() + " mundo(s); ativo: '" + chosen.name + "', terreno "
                + chosen.grid.size + "x" + chosen.grid.size + ", rua " + chosen.grid.road + ".");
        } else {
            getLogger().info("corePlots ligado, mas nenhum mundo está ATIVO. Um admin deve ativar um em /plot > Administração > Mundos.");
        }
    }

    /** Cria um mundo novo com o nome e os valores escolhidos. O primeiro mundo criado já fica ativo. */
    public void criarMundo(Player p, String name, WorldSpec wanted) {
        if (!dbOk) {
            msg.send(p, "mundo-falhou");
            return;
        }
        if (!p.hasPermission("coreplots.admin.criarmundo")) {
            msg.send(p, "sem-permissao", "permissao", "coreplots.admin.criarmundo");
            return;
        }
        String n = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (!validWorldName(n)) {
            msg.send(p, "mundo-nome-invalido", "nome", name == null ? "" : name);
            return;
        }
        if (worlds.containsKey(n) || Bukkit.getWorld(n) != null) {
            msg.send(p, "mundo-existe", "nome", n);
            return;
        }
        if (worlds.size() >= MAX_WORLDS) {
            msg.send(p, "mundo-limite", "max", MAX_WORLDS);
            return;
        }
        java.io.File folder = new java.io.File(Bukkit.getWorldContainer(), n);
        if (folder.exists() && !looksLikeWorld(folder)) {
            // ex.: "plugins" ou "logs": nunca mexer em pasta que não é de mundo
            msg.send(p, "mundo-pasta-conflito", "nome", n);
            return;
        }
        WorldSpec s = wanted.copy().normalize();
        WorldEntry e = new WorldEntry(n, s);
        moveOldWorldFolder(n);
        createWorld(e);
        if (e.world == null) {
            msg.send(p, "mundo-falhou");
            return;
        }
        worlds.put(n, e);
        try {
            s.save(db, WorldSpec.prefix(n));
        } catch (Throwable t) {
            getLogger().severe("Mundo criado, mas não foi possível registrar os valores no banco: " + t);
        }
        saveWorldList();
        boolean first = active == null;
        if (first) setActive(e);
        msg.send(p, "mundo-criado", "nome", n, "tamanho", e.grid.size, "rua", e.grid.road);
        if (first) msg.send(p, "mundo-ativado", "nome", n);
        p.teleport(spawnOf(e));
    }

    /**
     * Aplica ao mundo escolhido os valores editados no menu. Chunks novos usam os valores na hora;
     * regen = true reescreve também o que já foi gerado (no mundo ativo, terrenos com dono são preservados).
     * Mudar a grade (tamanho/rua/deslocamento) do mundo ativo só é permitido sem terrenos e sempre regenera.
     */
    public void aplicarMundo(Player p, String name, WorldSpec wanted, boolean regen) {
        WorldEntry e = worldEntry(name);
        if (e == null) {
            msg.send(p, "mundo-inexistente", "nome", name == null ? "" : name);
            return;
        }
        if (!p.hasPermission("coreplots.admin.criarmundo")) {
            msg.send(p, "sem-permissao", "permissao", "coreplots.admin.criarmundo");
            return;
        }
        if (regenerating) {
            msg.send(p, "regenerando-em-andamento");
            return;
        }
        WorldSpec n = wanted.copy().normalize();
        boolean geo = !e.spec.sameGeometry(n);
        if (geo && e == active && !plots.all().isEmpty()) {
            msg.send(p, "geometria-travada");
            return;
        }
        if (geo) regen = true;
        e.spec.assign(n);
        e.grid = new PlotGrid(e.spec);
        if (e.world.getGenerator() instanceof PlotGenerator) ((PlotGenerator) e.world.getGenerator()).refresh();
        e.world.setSpawnLocation(e.grid.spawnX(), e.spec.roadY + 1, e.grid.spawnZ());
        try {
            e.spec.save(db, WorldSpec.prefix(e.name));
        } catch (Throwable t) {
            getLogger().severe("Valores aplicados, mas não foi possível gravar no banco (voltam ao antigo no reinício): " + t);
        }
        if (regen) {
            WorldRegenerator.start(this, e, p);
        } else {
            msg.send(p, "mundo-atualizado");
        }
    }

    /** Torna o mundo o ativo (o que os jogadores usam). Só troca se o ativo atual não tiver terrenos. */
    public void ativarMundo(Player p, String name) {
        WorldEntry e = worldEntry(name);
        if (e == null) {
            msg.send(p, "mundo-inexistente", "nome", name == null ? "" : name);
            return;
        }
        if (!p.hasPermission("coreplots.admin.criarmundo")) {
            msg.send(p, "sem-permissao", "permissao", "coreplots.admin.criarmundo");
            return;
        }
        if (regenerating) {
            msg.send(p, "regenerando-em-andamento");
            return;
        }
        if (e == active) {
            msg.send(p, "mundo-ja-ativo", "nome", e.name);
            return;
        }
        if (active != null && plotCount() > 0) {
            msg.send(p, "mundo-ativo-com-terrenos", "mundo", active.name, "total", plotCount());
            return;
        }
        setActive(e);
        msg.send(p, "mundo-ativado", "nome", e.name);
    }

    /**
     * Apaga um mundo: tira os jogadores de dentro, descarrega, remove do banco e apaga a pasta.
     * Se for o mundo ativo, os terrenos dele também são apagados (o menu pede confirmação antes).
     */
    public void deletarMundo(final Player p, String name) {
        final WorldEntry e = worldEntry(name);
        if (e == null) {
            msg.send(p, "mundo-inexistente", "nome", name == null ? "" : name);
            return;
        }
        if (!p.hasPermission("coreplots.admin.criarmundo")) {
            msg.send(p, "sem-permissao", "permissao", "coreplots.admin.criarmundo");
            return;
        }
        if (regenerating) {
            msg.send(p, "regenerando-em-andamento");
            return;
        }
        final boolean wasActive = e == active;
        World main = Bukkit.getWorlds().get(0);
        if (e.world.equals(main)) {
            msg.send(p, "mundo-delete-falhou", "nome", e.name);
            return;
        }
        for (Player x : new ArrayList<Player>(e.world.getPlayers())) x.teleport(main.getSpawnLocation());
        if (!Bukkit.unloadWorld(e.world, false)) {
            msg.send(p, "mundo-delete-falhou", "nome", e.name);
            return;
        }
        if (wasActive) {
            try {
                plots.clearAll();
            } catch (Throwable t) {
                getLogger().severe("Falha ao apagar os terrenos do banco; o mundo '" + e.name + "' foi mantido: " + t);
                createWorld(e);
                msg.send(p, "mundo-delete-falhou", "nome", e.name);
                return;
            }
            setActive(null);
        }
        worlds.remove(e.name);
        saveWorldList();
        try {
            WorldSpec.delete(db, WorldSpec.prefix(e.name));
        } catch (Throwable t) {
            getLogger().warning("Não consegui limpar os valores do mundo '" + e.name + "' no banco: " + t);
        }
        // a pasta pode ser grande: apaga fora da thread principal
        final java.io.File dir = new java.io.File(Bukkit.getWorldContainer(), e.name);
        Bukkit.getScheduler().runTaskAsynchronously(getLoader(), new Runnable() {
            @Override public void run() {
                final boolean ok = deleteFolder(dir);
                Bukkit.getScheduler().runTask(getLoader(), new Runnable() {
                    @Override public void run() {
                        if (!ok) getLogger().warning("Não consegui apagar a pasta '" + dir.getPath() + "' por completo: apague-a manualmente.");
                        if (p.isOnline()) msg.send(p, "mundo-deletado", "nome", e.name);
                    }
                });
            }
        });
    }

    /** Apaga a pasta só se for uma pasta direta do diretório de mundos (nunca sobe nem apaga fora dele). */
    private static boolean deleteFolder(java.io.File dir) {
        try {
            java.io.File root = Bukkit.getWorldContainer().getCanonicalFile();
            java.io.File d = dir.getCanonicalFile();
            if (!d.exists()) return true;
            if (!root.equals(d.getParentFile()) || !looksLikeWorld(d)) return false;
            java.nio.file.Files.walkFileTree(d.toPath(), new java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                @Override public java.nio.file.FileVisitResult visitFile(java.nio.file.Path f, java.nio.file.attribute.BasicFileAttributes a) throws java.io.IOException {
                    java.nio.file.Files.delete(f);
                    return java.nio.file.FileVisitResult.CONTINUE;
                }
                @Override public java.nio.file.FileVisitResult postVisitDirectory(java.nio.file.Path f, java.io.IOException ex) throws java.io.IOException {
                    java.nio.file.Files.delete(f);
                    return java.nio.file.FileVisitResult.CONTINUE;
                }
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Pasta de mundo do Minecraft: tem level.dat ou a pasta region. */
    private static boolean looksLikeWorld(java.io.File dir) {
        return new java.io.File(dir, "level.dat").exists() || new java.io.File(dir, "region").isDirectory();
    }

    /** Teleporta um admin para o ponto inicial (cruzamento central) de um mundo. */
    public void irMundo(Player p, String name) {
        WorldEntry e = worldEntry(name);
        if (e == null) {
            msg.send(p, "mundo-inexistente", "nome", name == null ? "" : name);
            return;
        }
        p.teleport(spawnOf(e));
    }

    private Location spawnOf(WorldEntry e) {
        return new Location(e.world, e.grid.spawnX() + 0.5, e.spec.roadY + 1, e.grid.spawnZ() + 0.5);
    }

    public boolean regenerating() { return regenerating; }
    void setRegenerating(boolean v) { regenerating = v; }

    /**
     * Uma pasta com o nome do mundo novo é sobra de um teste anterior (o mundo ainda não existe no banco).
     * O Bukkit reaproveitaria os chunks salvos nela (gerados com outras configurações) e os primeiros terrenos
     * ignorariam o que o admin escolheu. A pasta é renomeada (não apagada) para o mundo nascer limpo.
     */
    private void moveOldWorldFolder(String name) {
        if (Bukkit.getWorld(name) != null) return;
        java.io.File dir = new java.io.File(Bukkit.getWorldContainer(), name);
        if (!dir.exists()) return;
        java.io.File to = new java.io.File(Bukkit.getWorldContainer(), name + "_antigo_" + System.currentTimeMillis());
        if (dir.renameTo(to)) {
            getLogger().warning("Havia uma pasta '" + name + "' antiga (sobra de teste). Movida para '" + to.getName()
                + "' para o mundo novo ser gerado do zero com as configurações escolhidas.");
        } else {
            getLogger().severe("Não consegui mover a pasta antiga '" + name + "'. Apague-a manualmente, senão os chunks antigos serão reaproveitados.");
        }
    }

    private void createWorld(WorldEntry e) {
        String name = e.name;
        World w = Bukkit.getWorld(name);
        if (w == null) {
            PlotGenerator gen = new PlotGenerator(e.grid, e.spec);
            try {
                w = new WorldCreator(name).environment(World.Environment.NORMAL).generator(gen)
                    .generateStructures(false).createWorld();
            } catch (Throwable t) {
                getLogger().severe("Erro ao criar o mundo '" + name + "': " + t);
                return;
            }
        } else if (!(w.getGenerator() instanceof PlotGenerator)) {
            getLogger().severe("O mundo '" + name + "' já foi carregado por outro plugin (Multiverse?) sem o gerador do corePlots. "
                + "Remova-o do Multiverse/bukkit.yml e apague a pasta do mundo para recriá-lo, senão a grade NÃO será gerada.");
        }
        e.world = w;
        if (w == null) return;
        w.setSpawnLocation(e.grid.spawnX(), e.spec.roadY + 1, e.grid.spawnZ());
        ConfigurationSection rules = worldCfg().getConfigurationSection("regras");
        if (rules != null) {
            for (String k : rules.getKeys(false)) {
                try {
                    w.setGameRuleValue(k, String.valueOf(rules.get(k)));
                } catch (Throwable ignored) {
                    getLogger().warning("Gamerule inválida: " + k);
                }
            }
        }
    }

    @Override
    public void onDisable() {
        if (aliases != null) aliases.unregisterCommands();
        if (perms != null) perms.unregister();
        for (BukkitTask t : tasks) t.cancel();
        tasks.clear();
        if (plots != null && dbOk) plots.saveNow();
        if (db != null) db.close();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menus.Menu) p.closeInventory();
        }
    }

    /** Lê o mundo.yml (gerado pelo loader; os padrões vêm do jar). */
    private void loadWorldCfg() {
        java.io.File f = new java.io.File(getDataFolder(), "mundo.yml");
        if (!f.exists()) {
            try {
                saveResource("mundo.yml", false);
            } catch (Throwable t) {
                getLogger().warning("Não consegui gerar o mundo.yml: " + t.getMessage());
            }
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        java.io.InputStream in = getResource("mundo.yml");
        if (in != null) {
            try (java.io.InputStreamReader r = new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)) {
                y.setDefaults(YamlConfiguration.loadConfiguration(r));
            } catch (java.io.IOException ignored) {
                // sem padrões do jar: vale só o arquivo
            }
        }
        worldCfg = y;
        if (getConfig().isConfigurationSection("mundo")) {
            getLogger().warning("O config.yml ainda tem a seção 'mundo:' (versão antiga). Ela é ignorada: "
                + "passe esses valores para o mundo.yml (sem o 'mundo:' na frente) e apague a seção do config.yml.");
        }
    }

    /** Configurações do mundo (mundo.yml). */
    public FileConfiguration worldCfg() { return worldCfg; }

    /** Recarrega config, mundo.yml, mensagens e menus (mudanças em nome/regras do mundo só valem após reiniciar). */
    public void reloadAll() {
        reloadConfig();
        loadWorldCfg();
        if (aliases != null) {
            aliases.load();
            aliases.registerCommands(plotCmd);
        }
        msg.reload();
        if (menus != null) menus.reload();
        if (economy != null) economy.refresh();
    }

    public void track(BukkitTask t) {
        if (t == null) return;
        // descarta tarefas já terminadas para a lista não crescer
        for (java.util.Iterator<BukkitTask> it = tasks.iterator(); it.hasNext(); ) {
            BukkitTask x = it.next();
            if (!Bukkit.getScheduler().isQueued(x.getTaskId()) && !Bukkit.getScheduler().isCurrentlyRunning(x.getTaskId())) {
                it.remove();
            }
        }
        tasks.add(t);
    }

    public Material mat(String path, Material def) {
        Material m = Material.matchMaterial(getConfig().getString(path, def.name()));
        return m == null ? def : m;
    }

    public Database database() { return db; }
    public boolean dbOk() { return dbOk; }
    /** Há um mundo ativo carregado? (os jogadores só usam o mundo ativo) */
    public boolean worldReady() { return dbOk && active != null && active.world != null; }
    public PlotGrid grid() { return active == null ? null : active.grid; }
    public WorldSpec spec() { return active == null ? null : active.spec; }
    public World world() { return active == null ? null : active.world; }
    public PlotManager plots() { return plots; }
    public PlotActions actions() { return actions; }
    public EconomyLink economy() { return economy; }
    public Msg msg() { return msg; }
    public Menus menus() { return menus; }
}
