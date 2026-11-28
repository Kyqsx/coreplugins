package br.com.coreplugins.api.bungee;

import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.plugin.PluginDescription;
import net.md_5.bungee.api.scheduler.ScheduledTask;
import net.md_5.bungee.config.Configuration;
import net.md_5.bungee.config.ConfigurationProvider;
import net.md_5.bungee.config.YamlConfiguration;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Classe principal de todo produto para <b>BungeeCord</b> (e forks, como o Waterfall). Substitui o {@code Plugin}.
 *
 * <p>O plugin registrado no proxy é o <b>loader</b> ({@link #getLoader()}). A classe principal do produto <b>não</b>
 * é um {@code Plugin}: sempre que a API do BungeeCord pedir um {@code Plugin} (comandos, listeners, scheduler), use os
 * métodos desta classe, que registram com o loader como dono e guardam a referência para desfazer tudo se a
 * licença for revogada em tempo de execução.</p>
 *
 * <p>O jar do produto precisa de um {@code bungee.yml} na raiz ({@code name}, {@code main}, {@code version},
 * {@code author}, {@code depends}, {@code softDepends}).</p>
 */
public abstract class BungeeProductPlugin {

    private static final Map<Class<?>, BungeeProductPlugin> INSTANCES = new ConcurrentHashMap<Class<?>, BungeeProductPlugin>();

    private Plugin loader;
    private PluginDescription description;
    private File dataFolder;
    private Logger logger;

    private final List<Command> commands = new CopyOnWriteArrayList<Command>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<Listener>();
    private final List<ScheduledTask> tasks = new CopyOnWriteArrayList<ScheduledTask>();

    private File configFile;
    private Configuration config;
    private volatile boolean enabled;

    // ------------------------------------------------------------------ ciclo de vida

    public void onLoad() {
    }

    public void onEnable() {
    }

    public void onDisable() {
    }

    // ------------------------------------------------------------------ uso interno do loader

    /** INTERNO: chamado pelo loader antes de {@link #onLoad()}. Não chame no produto. */
    public final void attach(Plugin loader, PluginDescription description, File dataFolder) {
        if (this.loader != null) {
            throw new IllegalStateException("Produto já anexado ao loader");
        }
        this.loader = loader;
        this.description = description;
        this.dataFolder = dataFolder;
        this.logger = new ProductLogger(description.getName(), loader.getLogger());
        INSTANCES.put(getClass(), this);
    }

    /** INTERNO: marca o estado habilitado. */
    public final void markEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * INTERNO: remove comandos, listeners e tasks registrados por este produto e solta a instância estática.
     * Chamado pelo loader depois de {@link #onDisable()}.
     */
    public final void releaseResources() {
        ProxyServer proxy = ProxyServer.getInstance();
        for (ScheduledTask t : new ArrayList<ScheduledTask>(tasks)) {
            t.cancel();
        }
        tasks.clear();
        for (Command c : commands) {
            proxy.getPluginManager().unregisterCommand(c);
        }
        commands.clear();
        for (Listener l : listeners) {
            proxy.getPluginManager().unregisterListener(l);
        }
        listeners.clear();
        INSTANCES.remove(getClass());
    }

    // ------------------------------------------------------------------ API parecida com Plugin

    /** O {@code Plugin} real (o loader). */
    public final Plugin getLoader() {
        return loader;
    }

    public final ProxyServer getProxy() {
        return ProxyServer.getInstance();
    }

    public final File getDataFolder() {
        return dataFolder;
    }

    public final Logger getLogger() {
        return logger;
    }

    public final PluginDescription getDescription() {
        return description;
    }

    public final String getName() {
        return description.getName();
    }

    public final String getVersion() {
        return description.getVersion();
    }

    public final boolean isEnabled() {
        return enabled;
    }

    @SuppressWarnings("unchecked")
    public static <T extends BungeeProductPlugin> T getPlugin(Class<T> type) {
        BungeeProductPlugin p = INSTANCES.get(type);
        if (p == null) {
            throw new IllegalStateException(type.getName() + " não está carregado");
        }
        return (T) p;
    }

    // ------------------------------------------------------------------ comandos, listeners e tasks

    /** Registra o comando com o loader como dono; é removido se a licença for revogada. */
    public final void registerCommand(Command command) {
        getProxy().getPluginManager().registerCommand(loader, command);
        commands.add(command);
    }

    /** Registra o listener com o loader como dono; é removido se a licença for revogada. */
    public final void registerListener(Listener listener) {
        getProxy().getPluginManager().registerListener(loader, listener);
        listeners.add(listener);
    }

    /** Executa assim que possível numa thread do scheduler do BungeeCord. */
    public final ScheduledTask runAsync(final Runnable task) {
        final AtomicReference<ScheduledTask> self = new AtomicReference<ScheduledTask>();
        ScheduledTask t = getProxy().getScheduler().runAsync(loader, oneShot(task, self));
        self.set(t);
        tasks.add(t);
        return t;
    }

    /** Executa uma vez depois do atraso. */
    public final ScheduledTask schedule(final Runnable task, long delay, TimeUnit unit) {
        final AtomicReference<ScheduledTask> self = new AtomicReference<ScheduledTask>();
        ScheduledTask t = getProxy().getScheduler().schedule(loader, oneShot(task, self), delay, unit);
        self.set(t);
        tasks.add(t);
        return t;
    }

    /** Executa repetidamente; é cancelada se a licença for revogada. Cancele você mesmo no {@link #onDisable()} se quiser. */
    public final ScheduledTask schedule(Runnable task, long delay, long period, TimeUnit unit) {
        ScheduledTask t = getProxy().getScheduler().schedule(loader, task, delay, period, unit);
        tasks.add(t);
        return t;
    }

    /** Cancela uma task criada por {@code runAsync}/{@code schedule}. */
    public final void cancel(ScheduledTask task) {
        task.cancel();
        tasks.remove(task);
    }

    /** Depois de rodar, a task de execução única sai da lista (para não acumular referências). */
    private Runnable oneShot(final Runnable task, final AtomicReference<ScheduledTask> self) {
        return new Runnable() {
            @Override
            public void run() {
                try {
                    task.run();
                } finally {
                    ScheduledTask me = self.get();
                    if (me != null) {
                        tasks.remove(me);
                    }
                }
            }
        };
    }

    // ------------------------------------------------------------------ config.yml e resources

    /** {@code config.yml} da pasta de dados, com o {@code config.yml} do jar como padrão. */
    public Configuration getConfig() {
        if (config == null) {
            reloadConfig();
        }
        return config;
    }

    public void reloadConfig() {
        configFile = new File(dataFolder, "config.yml");
        ConfigurationProvider provider = ConfigurationProvider.getProvider(YamlConfiguration.class);
        try {
            Configuration defaults = null;
            InputStream def = getResource("config.yml");
            if (def != null) {
                try {
                    defaults = provider.load(def);
                } finally {
                    def.close();
                }
            }
            if (configFile.isFile()) {
                config = defaults == null ? provider.load(configFile) : provider.load(configFile, defaults);
            } else {
                config = defaults != null ? defaults : new Configuration();
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Não foi possível ler " + configFile, e);
            config = new Configuration();
        }
    }

    public void saveConfig() {
        try {
            ConfigurationProvider.getProvider(YamlConfiguration.class).save(getConfig(), configFile);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Não foi possível salvar " + configFile, e);
        }
    }

    public void saveDefaultConfig() {
        if (!new File(dataFolder, "config.yml").exists()) {
            saveResource("config.yml", false);
        }
    }

    /** Resource dentro do jar do produto (o loader serve o jar da memória). */
    public InputStream getResource(String path) {
        return getClass().getClassLoader().getResourceAsStream(path);
    }

    public void saveResource(String path, boolean replace) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("path vazio");
        }
        path = path.replace('\\', '/');
        File out = new File(dataFolder, path);
        // evita sair da pasta de dados com "../"
        try {
            if (!out.getCanonicalPath().startsWith(dataFolder.getCanonicalPath() + File.separator)) {
                throw new IllegalArgumentException("path fora da pasta de dados: " + path);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException(e);
        }
        if (out.exists() && !replace) {
            return;
        }
        InputStream in = getResource(path);
        if (in == null) {
            throw new IllegalArgumentException("Resource '" + path + "' não existe no jar do produto");
        }
        File parent = out.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Não foi possível criar " + parent);
        }
        try {
            OutputStream os = new FileOutputStream(out);
            try {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    os.write(buf, 0, n);
                }
            } finally {
                os.close();
                in.close();
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Não foi possível salvar " + out, e);
        }
    }

    // ------------------------------------------------------------------ logger

    /** O proxy já mostra o nome do logger como prefixo, então não se soma outro. */
    private static final class ProductLogger extends Logger {
        ProductLogger(String name, Logger parent) {
            super(name, null);
            setParent(parent);
            setLevel(Level.ALL);
        }
    }
}
