package br.com.coreplugins.loader;

import br.com.coreplugins.loader.license.AuthResult;
import br.com.coreplugins.loader.license.LicenseClient;
import br.com.coreplugins.loader.license.SignatureVerifier;
import br.com.coreplugins.protocol.Protocol;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Autenticação, verificação periódica e carência de desligamento, independentes de plataforma. Usado pelos loaders
 * de proxy (BungeeCord e Velocity). Segue as mesmas regras do loader Bukkit:
 * <ul>
 *   <li>só uma negação <b>assinada</b> desliga; falha de rede nunca derruba nada;</li>
 *   <li>instalação nova (nenhuma pasta de produto gerada) só recebe aviso;</li>
 *   <li>negação com o proxy no ar: produtos desabilitados na hora e desligamento depois da carência.</li>
 * </ul>
 */
public final class LoaderCore {

    private static final class Fetched {
        final AuthResult result;
        final Map<String, byte[]> jars;

        Fetched(AuthResult result, Map<String, byte[]> jars) {
            this.result = result;
            this.jars = jars;
        }
    }

    private final LoaderPlatform platform;
    private final ProductRuntime products;
    private final Object applyLock = new Object();
    private final AtomicBoolean refreshing = new AtomicBoolean(false);

    private LoaderConfig cfg;
    private LicenseClient client;
    private int port;
    private Cancellable timer;
    private Cancellable pendingShutdown;

    private volatile String lastAddress = "(ainda não verificado)";
    private volatile String lastStatus = "não verificado";
    private volatile long lastCheckMillis;
    private volatile boolean wasOk;

    public LoaderCore(LoaderPlatform platform, ProductRuntime products) {
        this.platform = platform;
        this.products = products;
    }

    /**
     * Lê o {@code pluginstore.properties} e a chave pública embutidos no jar.
     *
     * @return {@code false} se o jar está mal compilado (o motivo já foi para o console); o loader não deve continuar
     */
    public boolean init() {
        try {
            cfg = LoaderConfig.load();
        } catch (IOException e) {
            platform.severe("Jar do loader corrompido: " + e.getMessage());
            return false;
        }
        if (!cfg.isConfigured()) {
            platform.severe("Este corePlugins.jar foi compilado sem a URL do license-server. "
                    + "Recompile com -Dlicense.api.url=https://sua-api.");
            return false;
        }
        SignatureVerifier verifier;
        try {
            verifier = SignatureVerifier.fromResource();
        } catch (Exception e) {
            platform.severe("Chave pública do license-server inválida: " + e.getMessage());
            return false;
        }
        port = platform.port();
        client = new LicenseClient(cfg.getApiUrl(), verifier, cfg.getTimeoutSeconds() * 1000,
                platform.loaderVersion(), platform.id());
        return true;
    }

    /** Autenticação inicial (síncrona, como no loader Bukkit) e agendamento da verificação periódica. */
    public void start() {
        try {
            final Fetched f = fetch(false);
            // 1 s de folga: os outros plugins (softdepend dos produtos) já terminaram de carregar.
            platform.runLater(new Runnable() {
                @Override
                public void run() {
                    apply(f, true);
                }
            }, 1);
        } catch (IOException e) {
            platform.warn("License-server indisponível (" + e.getMessage() + "). Tentando de novo em "
                    + cfg.getRetryIntervalSeconds() + "s. O servidor continua ligado.");
            scheduleStartupRetry();
        }
        long period = cfg.getCheckIntervalMinutes() * 60L;
        timer = platform.runRepeatingAsync(new Runnable() {
            @Override
            public void run() {
                refreshAsync(false, false);
            }
        }, period);
    }

    public void stop() {
        if (timer != null) {
            timer.cancel();
        }
        if (pendingShutdown != null) {
            pendingShutdown.cancel();
        }
        synchronized (applyLock) {
            products.disableAll("servidor desligando");
        }
    }

    // ------------------------------------------------------------------ autenticação

    /** Rede apenas. Pode rodar em qualquer thread. */
    private Fetched fetch(boolean manual) throws IOException {
        AuthResult r = client.authenticate(port);
        lastAddress = r.getAddress();
        lastStatus = r.getStatus();
        lastCheckMillis = System.currentTimeMillis();

        Map<String, byte[]> jars = new HashMap<String, byte[]>();
        if (r.isOk()) {
            for (Protocol.Grant g : r.getProducts()) {
                boolean needsJar = !products.isLoaded(g.getId()) || (manual && !products.isSameVersion(g));
                if (!needsJar) {
                    continue;
                }
                try {
                    jars.put(g.getId(), client.download(g, port));
                } catch (IOException e) {
                    platform.warn("Não foi possível baixar " + g.getId() + ": " + e.getMessage());
                }
            }
        }
        return new Fetched(r, jars);
    }

    private void apply(Fetched f, boolean startup) {
        synchronized (applyLock) {
            AuthResult r = f.result;
            if (!r.isOk()) {
                boolean fresh = !products.hasGeneratedFolders();
                boolean shutdownNow = startup && cfg.isShutdownOnDenied() && !fresh;
                if (fresh) {
                    platform.warn("Autenticação negada (" + r.getStatus() + ": " + r.getAddress() + "). Nenhum plugin da loja "
                            + "foi instalado neste servidor ainda, então ele continua ligado.");
                } else {
                    platform.severe("Falha na autenticação (" + r.getStatus() + ": " + r.getAddress() + ")"
                            + (shutdownNow ? ", desligando servidor...." : ""));
                }
                String hint = Protocol.STATUS_REVOKED.equals(r.getStatus())
                        ? "A licença deste servidor está suspensa. Fale com o suporte da loja."
                        : "Cadastre " + r.getAddress() + " na Área do Cliente e marque os plugins desse servidor.";
                if (fresh) {
                    platform.warn(hint);
                } else {
                    platform.severe(hint);
                }
                products.disableAll("autenticação negada (" + r.getStatus() + ")");
                wasOk = false;
                if (shutdownNow) {
                    platform.shutdown();
                } else if (!startup && cfg.isShutdownOnDenied() && !fresh) {
                    scheduleGraceShutdown();
                }
                return;
            }
            cancelGraceShutdown();
            if (!wasOk) {
                platform.info("Servidor autenticado: " + r.getAddress() + " (" + r.getProducts().size()
                        + " produto(s) liberado(s))");
                wasOk = true;
            }
            products.reconcile(r.getProducts(), f.jars);
        }
    }

    private void scheduleGraceShutdown() {
        if (pendingShutdown != null) {
            return;
        }
        final int minutes = cfg.getDeniedGraceMinutes();
        if (minutes <= 0) {
            platform.severe("Desligando servidor....");
            platform.shutdown();
            return;
        }
        platform.severe("O servidor será desligado em " + minutes + " minuto(s) se a licença não for regularizada.");
        pendingShutdown = platform.runLater(new Runnable() {
            @Override
            public void run() {
                platform.severe("Carência encerrada, desligando servidor....");
                platform.shutdown();
            }
        }, minutes * 60L);
    }

    private void cancelGraceShutdown() {
        if (pendingShutdown != null) {
            pendingShutdown.cancel();
            pendingShutdown = null;
            platform.info("Licença regularizada. Desligamento cancelado.");
        }
    }

    /** Verificação periódica / manual ({@code /coreplugins reload}). Rede em thread assíncrona. */
    public void refreshAsync(final boolean startup, final boolean manual) {
        if (!refreshing.compareAndSet(false, true)) {
            return;
        }
        platform.runAsync(new Runnable() {
            @Override
            public void run() {
                try {
                    apply(fetch(manual), startup);
                } catch (IOException e) {
                    // Falha de rede ou resposta não verificada NÃO derruba nada.
                    if (cfg.isDebug()) {
                        platform.warn("Verificação falhou: " + e);
                    } else {
                        platform.warn("Não foi possível verificar a licença agora (" + e.getMessage()
                                + "). Mantendo o estado atual.");
                    }
                } finally {
                    refreshing.set(false);
                }
            }
        });
    }

    private void scheduleStartupRetry() {
        platform.runLater(new Runnable() {
            @Override
            public void run() {
                try {
                    apply(fetch(false), true);
                } catch (IOException e) {
                    platform.warn("License-server ainda indisponível (" + e.getMessage() + ").");
                    scheduleStartupRetry();
                }
            }
        }, cfg.getRetryIntervalSeconds());
    }

    // ------------------------------------------------------------------ usado pelo /coreplugins

    public ProductRuntime getProducts() {
        return products;
    }

    public String getLastAddress() {
        return lastAddress;
    }

    public String getLastStatus() {
        return lastStatus;
    }

    public long getLastCheckMillis() {
        return lastCheckMillis;
    }
}
