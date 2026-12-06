package br.com.coreplugins.plots;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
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
    private PlotGrid grid;
    private WorldSpec spec;
    private World world;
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
        if (!isEnabled()) return;
        msg = new Msg(this);
        PlotCommand cmd = new PlotCommand(this);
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

        // o mundo só existe depois que um admin o cria pelo menu; depois disso ele é recarregado a cada partida
        try {
            WorldSpec saved = WorldSpec.load(worldCfg(), db);
            if (saved != null) {
                spec = saved;
                grid = new PlotGrid(spec);
                createWorld();
                if (world == null) {
                    getLogger().severe("O mundo de terrenos está registrado no banco mas não pôde ser carregado.");
                    grid = null;
                    spec = null;
                } else {
                    getLogger().info("corePlots ligado. Mundo '" + world.getName() + "', terreno "
                        + grid.size + "x" + grid.size + ", rua " + grid.road + ".");
                }
            } else {
                getLogger().info("corePlots ligado, mas o mundo de terrenos ainda NÃO foi criado. "
                    + "Um admin deve usar /plot > Administração > Criar mundo.");
            }
        } catch (Throwable t) {
            getLogger().severe("Falha ao ler a configuração do mundo no banco: " + t);
        }
    }

    /** Chamado pelo menu de administração: grava todos os atributos no banco e cria o mundo. */
    public void criarMundo(Player p, WorldSpec wanted) {
        if (!dbOk || world != null) {
            msg.send(p, "mundo-ja-criado");
            return;
        }
        if (!p.hasPermission("coreplots.admin.criarmundo")) {
            msg.send(p, "sem-permissao", "permissao", "coreplots.admin.criarmundo");
            return;
        }
        spec = wanted.copy().normalize();
        PlotGrid g = new PlotGrid(spec);
        grid = g;
        moveOldWorldFolder();
        createWorld();
        if (world == null) {
            grid = null;
            spec = null;
            msg.send(p, "mundo-falhou");
            return;
        }
        try {
            spec.save(db);
        } catch (Throwable t) {
            getLogger().severe("Mundo criado, mas não foi possível registrar no banco: " + t);
        }
        msg.send(p, "mundo-criado", "nome", world.getName(), "tamanho", g.size, "rua", g.road);
        p.teleport(world.getSpawnLocation());
    }

    /**
     * Aplica ao mundo já criado os valores editados no menu. Chunks novos usam os valores na hora;
     * regen = true reescreve também o que já foi gerado (terrenos com dono são preservados).
     * Mudar a grade (tamanho/rua/deslocamento) só é permitido sem terrenos e sempre regenera.
     */
    public void aplicarMundo(Player p, WorldSpec wanted, boolean regen) {
        if (!worldReady()) {
            msg.send(p, "mundo-nao-criado");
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
        boolean geo = !spec.sameGeometry(n);
        if (geo && !plots.all().isEmpty()) {
            msg.send(p, "geometria-travada");
            return;
        }
        if (geo) regen = true;
        spec.assign(n);
        grid = new PlotGrid(spec);
        if (world.getGenerator() instanceof PlotGenerator) ((PlotGenerator) world.getGenerator()).refresh();
        world.setSpawnLocation(grid.spawnX(), spec.roadY + 1, grid.spawnZ());
        try {
            spec.save(db);
        } catch (Throwable t) {
            getLogger().severe("Valores aplicados, mas não foi possível gravar no banco (voltam ao antigo no reinício): " + t);
        }
        if (regen) {
            WorldRegenerator.start(this, p);
        } else {
            msg.send(p, "mundo-atualizado");
        }
    }

    public boolean regenerating() { return regenerating; }
    void setRegenerating(boolean v) { regenerating = v; }

    /**
     * O banco diz que o mundo ainda não existe, então uma pasta com o nome dele é sobra de um teste anterior.
     * O Bukkit reaproveitaria os chunks salvos nela (gerados com outras configurações) e os primeiros terrenos
     * ignorariam o que o admin escolheu. A pasta é renomeada (não apagada) para o mundo nascer limpo.
     */
    private void moveOldWorldFolder() {
        String name = worldCfg().getString("nome", "plots");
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

    private void createWorld() {
        String name = worldCfg().getString("nome", "plots");
        World w = Bukkit.getWorld(name);
        if (w == null) {
            PlotGenerator gen = new PlotGenerator(grid, spec);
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
        world = w;
        if (w == null) return;
        w.setSpawnLocation(grid.spawnX(), spec.roadY + 1, grid.spawnZ());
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
    public boolean worldReady() { return dbOk && world != null && grid != null && spec != null; }
    public PlotGrid grid() { return grid; }
    public WorldSpec spec() { return spec; }
    public World world() { return world; }
    public PlotManager plots() { return plots; }
    public PlotActions actions() { return actions; }
    public EconomyLink economy() { return economy; }
    public Msg msg() { return msg; }
    public Menus menus() { return menus; }
}
