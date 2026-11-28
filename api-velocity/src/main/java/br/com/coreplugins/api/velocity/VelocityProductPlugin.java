package br.com.coreplugins.api.velocity;

import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.Command;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Classe principal de todo produto para <b>Velocity</b>. Substitui a classe anotada com {@code @Plugin}.
 *
 * <p>O plugin registrado no proxy é o <b>loader</b> ({@link #getLoader()}). A classe principal do produto <b>não</b>
 * recebe injeção do Guice: tem que ter um construtor sem argumentos e usar {@link #getServer()},
 * {@link #getLogger()} e {@link #getDataFolder()}. Sempre que a API do Velocity pedir "o plugin" (eventos,
 * comandos, scheduler), os métodos desta classe já passam o loader e guardam a referência para desfazer tudo se a
 * licença for revogada em tempo de execução.</p>
 *
 * <p>O jar do produto precisa de um {@code velocity-plugin.json} na raiz com {@code id}, {@code name},
 * {@code version}, {@code main} e, se houver, {@code dependencies}. (O processador de anotações do Velocity gera
 * esse arquivo a partir de {@code @Plugin}; como a classe principal aqui não é um plugin do Velocity, escreva-o
 * à mão em {@code src/main/resources}.)</p>
 */
public abstract class VelocityProductPlugin {

    private static final Map<Class<?>, VelocityProductPlugin> INSTANCES = new ConcurrentHashMap<Class<?>, VelocityProductPlugin>();

    private Object loader;
    private ProxyServer server;
    private String id;
    private String name;
    private String version;
    private File dataFolder;
    private Logger logger;

    private final List<Object> listeners = new CopyOnWriteArrayList<Object>();
    private final List<CommandMeta> commands = new CopyOnWriteArrayList<CommandMeta>();
    private final List<ScheduledTask> tasks = new CopyOnWriteArrayList<ScheduledTask>();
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
    public final void attach(Object loader, ProxyServer server, String id, String name, String version, File dataFolder) {
        if (this.loader != null) {
            throw new IllegalStateException("Produto já anexado ao loader");
        }
        this.loader = loader;
        this.server = server;
        this.id = id;
        this.name = name;
        this.version = version;
        this.dataFolder = dataFolder;
        this.logger = LoggerFactory.getLogger(name);
        INSTANCES.put(getClass(), this);
    }

    /** INTERNO: marca o estado habilitado. */
    public final void markEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /**
     * INTERNO: remove listeners, comandos e tasks registrados por este produto e solta a instância estática.
     * Chamado pelo loader depois de {@link #onDisable()}.
     */
    public final void releaseResources() {
        for (ScheduledTask t : new ArrayList<ScheduledTask>(tasks)) {
            t.cancel();
        }
        tasks.clear();
        CommandManager cm = server.getCommandManager();
        for (CommandMeta meta : commands) {
            cm.unregister(meta);
        }
        commands.clear();
        for (Object l : listeners) {
            server.getEventManager().unregisterListener(loader, l);
        }
        listeners.clear();
        INSTANCES.remove(getClass());
    }

    // ------------------------------------------------------------------ informações

    /** A instância do loader. É o "plugin" que a API do Velocity pede em eventos, comandos e scheduler. */
    public final Object getLoader() {
        return loader;
    }

    public final ProxyServer getServer() {
        return server;
    }

    public final Logger getLogger() {
        return logger;
    }

    /** {@code plugins/<Nome>/}. */
    public final File getDataFolder() {
        return dataFolder;
    }

    public final Path getDataDirectory() {
        return dataFolder.toPath();
    }

    public final String getId() {
        return id;
    }

    public final String getName() {
        return name;
    }

    public final String getVersion() {
        return version;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    @SuppressWarnings("unchecked")
    public static <T extends VelocityProductPlugin> T getPlugin(Class<T> type) {
        VelocityProductPlugin p = INSTANCES.get(type);
        if (p == null) {
            throw new IllegalStateException(type.getName() + " não está carregado");
        }
        return (T) p;
    }

    // ------------------------------------------------------------------ eventos, comandos e tasks

    /** Registra uma classe com métodos {@code @Subscribe}; é removida se a licença for revogada. */
    public final void registerListener(Object listener) {
        server.getEventManager().register(loader, listener);
        listeners.add(listener);
    }

    /** Registra um comando ({@code SimpleCommand}, {@code RawCommand} ou {@code Command}). */
    public final CommandMeta registerCommand(String name, Command command, String... aliases) {
        CommandMeta meta = server.getCommandManager().metaBuilder(name).aliases(aliases).plugin(loader).build();
        server.getCommandManager().register(meta, command);
        commands.add(meta);
        return meta;
    }

    /** Registra um comando Brigadier. */
    public final CommandMeta registerCommand(BrigadierCommand command) {
        CommandMeta meta = server.getCommandManager().metaBuilder(command).plugin(loader).build();
        server.getCommandManager().register(meta, command);
        commands.add(meta);
        return meta;
    }

    /** Executa assim que possível numa thread do scheduler do Velocity. */
    public final ScheduledTask runAsync(Runnable task) {
        return track(task, 0, 0, null, false);
    }

    /** Executa uma vez depois do atraso. */
    public final ScheduledTask schedule(Runnable task, long delay, TimeUnit unit) {
        return track(task, delay, 0, unit, false);
    }

    /** Executa repetidamente; é cancelada se a licença for revogada. */
    public final ScheduledTask scheduleRepeating(Runnable task, long delay, long period, TimeUnit unit) {
        return track(task, delay, period, unit, true);
    }

    /** Cancela uma task criada por {@code runAsync}/{@code schedule}/{@code scheduleRepeating}. */
    public final void cancel(ScheduledTask task) {
        task.cancel();
        tasks.remove(task);
    }

    private ScheduledTask track(final Runnable task, long delay, long period, TimeUnit unit, boolean repeating) {
        final AtomicReference<ScheduledTask> self = new AtomicReference<ScheduledTask>();
        Runnable body = repeating ? task : new Runnable() {
            @Override
            public void run() {
                try {
                    task.run();
                } finally {
                    // depois de rodar, a task de execução única sai da lista (não acumula referências)
                    ScheduledTask me = self.get();
                    if (me != null) {
                        tasks.remove(me);
                    }
                }
            }
        };
        com.velocitypowered.api.scheduler.Scheduler.TaskBuilder b = server.getScheduler().buildTask(loader, body);
        if (unit != null) {
            b.delay(delay, unit);
            if (repeating) {
                b.repeat(period, unit);
            }
        }
        ScheduledTask t = b.schedule();
        self.set(t);
        tasks.add(t);
        return t;
    }

    // ------------------------------------------------------------------ resources

    /** Resource dentro do jar do produto (o loader serve o jar da memória). */
    public InputStream getResource(String path) {
        return getClass().getClassLoader().getResourceAsStream(path);
    }

    /** Copia um resource do jar para {@code plugins/<Nome>/} (não sobrescreve, a menos que {@code replace}). */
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
        try (InputStream in = getResource(path)) {
            if (in == null) {
                throw new IllegalArgumentException("Resource '" + path + "' não existe no jar do produto");
            }
            Files.createDirectories(out.toPath().getParent());
            Files.copy(in, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.error("Não foi possível salvar {}", out, e);
        }
    }
}
