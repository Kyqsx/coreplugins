package br.com.coreplugins.loader.product;

import br.com.coreplugins.loader.LoaderPlatform;
import br.com.coreplugins.loader.ProductRuntime;
import br.com.coreplugins.protocol.Protocol;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Parte comum do gerenciador de produtos dos loaders de proxy: quais produtos estão rodando, o que mudou depois de
 * uma autenticação e a pasta de dados. O que depende da plataforma (descritor, classe principal, comandos, eventos)
 * fica nas subclasses.
 *
 * <p>Chamado sempre de dentro do {@code LoaderCore}, que serializa as chamadas de {@link #reconcile}.</p>
 */
public abstract class AbstractProductManager implements ProductRuntime {

    /** Um produto carregado e em execução. {@code state} é do que a plataforma precisa para desligá-lo. */
    protected static final class Loaded {
        public final String id;
        public final String name;
        public final String version;
        public final String sha256;
        public final ProductClassLoader classLoader;
        public final Object state;

        public Loaded(String id, String name, String version, String sha256, ProductClassLoader classLoader,
                      Object state) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.sha256 = sha256;
            this.classLoader = classLoader;
            this.state = state;
        }
    }

    protected final LoaderPlatform platform;
    protected final File pluginsDir;
    private final InstalledProducts installed;
    // ConcurrentHashMap: a thread de rede consulta isLoaded/isSameVersion enquanto outra altera
    private final Map<String, Loaded> loaded = new ConcurrentHashMap<String, Loaded>();
    /** Versões pendentes já avisadas (evita repetir o aviso a cada verificação). */
    private final Set<String> notified = new HashSet<String>();

    protected AbstractProductManager(LoaderPlatform platform, File pluginsDir) {
        this.platform = platform;
        this.pluginsDir = pluginsDir;
        this.installed = new InstalledProducts(platform.stateDir(), pluginsDir);
    }

    /**
     * Habilita o produto e devolve o que ficou carregado. Se lançar exceção, a própria subclasse já tem que ter
     * desfeito o que registrou (comandos, listeners) e fechado o {@link ProductClassLoader}.
     */
    protected abstract Loaded enable(Protocol.Grant grant, byte[] jarBytes) throws Exception;

    /** Chama o onDisable do produto e solta comandos, listeners e tasks dele. Não precisa tratar o classloader. */
    protected abstract void disable(Loaded product) throws Exception;

    /** {@code plugins/<Nome>/} já com os arquivos padrão do jar (sem sobrescrever os que existem). */
    protected final File prepareDataFolder(ProductJar jar, String name) {
        File dataFolder = new File(pluginsDir, name);
        if (!dataFolder.exists() && !dataFolder.mkdirs()) {
            throw new IllegalStateException("não foi possível criar " + dataFolder);
        }
        DataFolderSeeder.seed(jar, dataFolder, new DataFolderSeeder.Warn() {
            @Override
            public void warn(String message) {
                platform.warn(message);
            }
        });
        installed.add(name);
        return dataFolder;
    }

    @Override
    public boolean hasGeneratedFolders() {
        return installed.anyFolderExists();
    }

    @Override
    public void reconcile(List<Protocol.Grant> grants, Map<String, byte[]> jars) {
        Set<String> granted = new HashSet<String>();
        for (Protocol.Grant g : grants) {
            granted.add(g.getId());
        }
        // revogados / expirados
        for (String id : new ArrayList<String>(loaded.keySet())) {
            if (!granted.contains(id)) {
                disableById(id, "licença revogada ou expirada");
            }
        }
        // liberados
        for (Protocol.Grant g : grants) {
            Loaded current = loaded.get(g.getId());
            if (current != null) {
                if (!current.sha256.equalsIgnoreCase(g.getSha256())) {
                    byte[] newJar = jars.get(g.getId());
                    if (newJar != null) {
                        platform.info("Trocando " + g.getId() + " " + current.version + " -> " + g.getVersion()
                                + " sem reiniciar o servidor.");
                        disableById(g.getId(), "troca de versão");
                        enableSafely(g, newJar);
                    } else if (notified.add(g.getId() + ":" + g.getSha256())) {
                        platform.info("Versão escolhida para " + g.getId() + ": " + g.getVersion()
                                + " (rodando " + current.version + "). Aplique com /coreplugins reload ou reinicie o servidor.");
                    }
                }
                continue;
            }
            byte[] jar = jars.get(g.getId());
            if (jar == null) {
                platform.warn("Jar de " + g.getId() + " não foi baixado; tentarei de novo na próxima verificação.");
                continue;
            }
            enableSafely(g, jar);
        }
    }

    private void enableSafely(Protocol.Grant grant, byte[] jar) {
        try {
            Loaded p = enable(grant, jar);
            loaded.put(grant.getId(), p);
            platform.info("Produto habilitado: " + p.name + " v" + p.version);
        } catch (Throwable t) {
            platform.severe("Falha ao habilitar o produto '" + grant.getId() + "': " + describeError(t));
            t.printStackTrace();
        }
    }

    private void disableById(String id, String reason) {
        Loaded p = loaded.remove(id);
        if (p == null) {
            return;
        }
        platform.warn("Desabilitando " + p.name + ": " + reason);
        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(p.classLoader);
        try {
            disable(p);
        } catch (Throwable t) {
            platform.severe("Erro ao desabilitar " + p.name + ": " + describeError(t));
            t.printStackTrace();
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
            p.classLoader.close();
        }
    }

    @Override
    public boolean isLoaded(String id) {
        return loaded.containsKey(id);
    }

    @Override
    public boolean isSameVersion(Protocol.Grant g) {
        Loaded p = loaded.get(g.getId());
        return p != null && p.sha256.equalsIgnoreCase(g.getSha256());
    }

    @Override
    public Collection<String> describe() {
        List<String> out = new ArrayList<String>();
        for (Loaded p : loaded.values()) {
            out.add(p.name + " v" + p.version);
        }
        return out;
    }

    @Override
    public void disableAll(String reason) {
        for (String id : new ArrayList<String>(loaded.keySet())) {
            disableById(id, reason);
        }
    }

    private static String describeError(Throwable t) {
        return t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
    }
}
