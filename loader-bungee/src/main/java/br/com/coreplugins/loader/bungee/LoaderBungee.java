package br.com.coreplugins.loader.bungee;

import br.com.coreplugins.loader.Cancellable;
import br.com.coreplugins.loader.LoaderCore;
import br.com.coreplugins.loader.LoaderPlatform;
import net.md_5.bungee.api.config.ListenerInfo;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.scheduler.ScheduledTask;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.TimeUnit;

/**
 * O plugin que o BungeeCord enxerga. Autentica o IP:porta do proxy no license-server e carrega os produtos liberados
 * (que estendem {@code BungeeProductPlugin}) a partir da memória.
 */
public final class LoaderBungee extends Plugin implements LoaderPlatform {

    /** Porta usada se nenhum listener tiver endereço IP (ex.: socket Unix). */
    private static final int FALLBACK_PORT = 25577;

    private LoaderCore core;

    @Override
    public void onEnable() {
        BungeeProductManager products = new BungeeProductManager(this, getDataFolder().getParentFile());
        core = new LoaderCore(this, products);
        if (!core.init()) {
            core = null; // o motivo já está no console; o loader fica parado
            return;
        }
        getProxy().getPluginManager().registerCommand(this, new LoaderCommand(core));
        core.start();
    }

    @Override
    public void onDisable() {
        if (core != null) {
            core.stop();
        }
    }

    // ------------------------------------------------------------------ LoaderPlatform

    @Override
    public String id() {
        return "bungee";
    }

    @Override
    public String loaderVersion() {
        return getDescription().getVersion();
    }

    /** Porta do primeiro listener do proxy (a que os jogadores usam). */
    @Override
    public int port() {
        for (ListenerInfo l : getProxy().getConfig().getListeners()) {
            SocketAddress a = l.getSocketAddress();
            if (a instanceof InetSocketAddress) {
                return ((InetSocketAddress) a).getPort();
            }
        }
        return FALLBACK_PORT;
    }

    @Override
    public File stateDir() {
        return getDataFolder();
    }

    @Override
    public void info(String message) {
        getLogger().info(message);
    }

    @Override
    public void warn(String message) {
        getLogger().warning(message);
    }

    @Override
    public void severe(String message) {
        getLogger().severe(message);
    }

    @Override
    public void runAsync(Runnable task) {
        getProxy().getScheduler().runAsync(this, task);
    }

    @Override
    public Cancellable runLater(Runnable task, long delaySeconds) {
        return wrap(getProxy().getScheduler().schedule(this, task, delaySeconds, TimeUnit.SECONDS));
    }

    @Override
    public Cancellable runRepeatingAsync(Runnable task, long periodSeconds) {
        return wrap(getProxy().getScheduler().schedule(this, task, periodSeconds, periodSeconds, TimeUnit.SECONDS));
    }

    @Override
    public void shutdown() {
        getProxy().stop();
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
