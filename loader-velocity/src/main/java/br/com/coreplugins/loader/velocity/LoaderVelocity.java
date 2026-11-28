package br.com.coreplugins.loader.velocity;

import br.com.coreplugins.loader.Cancellable;
import br.com.coreplugins.loader.LoaderCore;
import br.com.coreplugins.loader.LoaderPlatform;
import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import org.slf4j.Logger;

import java.io.File;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * O plugin que o Velocity enxerga. Autentica o IP:porta do proxy no license-server e carrega os produtos liberados
 * (que estendem {@code VelocityProductPlugin}) a partir da memória.
 */
@Plugin(
        id = "coreplugins",
        name = "corePlugins",
        // Informativo (vai no User-Agent e no /coreplugins). Mantenha igual à <version> do pom.xml raiz.
        version = "1.0.0",
        description = "Loader da CorePlugins. Autentica o IP:porta e carrega os produtos.",
        authors = {"CorePlugins"}
)
public final class LoaderVelocity implements LoaderPlatform {

    static final String VERSION = "1.0.0";

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;

    private LoaderCore core;

    @Inject
    public LoaderVelocity(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        // plugins/coreplugins/ -> os produtos ficam ao lado, em plugins/<Nome>/
        VelocityProductManager products = new VelocityProductManager(this, server, dataDirectory.getParent().toFile());
        core = new LoaderCore(this, products);
        if (!core.init()) {
            core = null; // o motivo já está no console; o loader fica parado
            return;
        }
        CommandMeta meta = server.getCommandManager().metaBuilder("coreplugins").aliases("cpl").plugin(this).build();
        server.getCommandManager().register(meta, new LoaderCommand(core));
        core.start();
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        if (core != null) {
            core.stop();
        }
    }

    // ------------------------------------------------------------------ LoaderPlatform

    @Override
    public String id() {
        return "velocity";
    }

    @Override
    public String loaderVersion() {
        return VERSION;
    }

    /** Porta em que o Velocity escuta (a que os jogadores usam). */
    @Override
    public int port() {
        return server.getBoundAddress().getPort();
    }

    @Override
    public File stateDir() {
        return dataDirectory.toFile();
    }

    @Override
    public void info(String message) {
        logger.info(message);
    }

    @Override
    public void warn(String message) {
        logger.warn(message);
    }

    @Override
    public void severe(String message) {
        logger.error(message);
    }

    @Override
    public void runAsync(Runnable task) {
        server.getScheduler().buildTask(this, task).schedule();
    }

    @Override
    public Cancellable runLater(Runnable task, long delaySeconds) {
        return wrap(server.getScheduler().buildTask(this, task).delay(delaySeconds, TimeUnit.SECONDS).schedule());
    }

    @Override
    public Cancellable runRepeatingAsync(Runnable task, long periodSeconds) {
        return wrap(server.getScheduler().buildTask(this, task)
                .delay(periodSeconds, TimeUnit.SECONDS)
                .repeat(periodSeconds, TimeUnit.SECONDS)
                .schedule());
    }

    @Override
    public void shutdown() {
        server.shutdown();
    }

    private static Cancellable wrap(final ScheduledTask task) {
        return new Cancellable() {
            @Override
            public void cancel() {
                task.cancel();
            }
        };
    }
}
