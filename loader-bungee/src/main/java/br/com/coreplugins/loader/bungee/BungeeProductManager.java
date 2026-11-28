package br.com.coreplugins.loader.bungee;

import br.com.coreplugins.api.bungee.BungeeProductPlugin;
import br.com.coreplugins.loader.product.AbstractProductManager;
import br.com.coreplugins.loader.product.ProductClassLoader;
import br.com.coreplugins.loader.product.ProductJar;
import br.com.coreplugins.protocol.Protocol;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.plugin.PluginDescription;
import org.yaml.snakeyaml.Yaml;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Carrega os produtos de BungeeCord (jar com {@code bungee.yml} e classe principal que estende BungeeProductPlugin). */
final class BungeeProductManager extends AbstractProductManager {

    /** Tipos que a API do BungeeCord expõe: precisam ser os mesmos do proxy (Guava, Gson, Netty, SnakeYAML). */
    private static final String[] PARENT_ONLY = {
            "com.google.common.", "com.google.gson.", "io.netty.", "org.yaml.snakeyaml."
    };

    private final Plugin loader;

    BungeeProductManager(LoaderBungee loader, File pluginsDir) {
        super(loader, pluginsDir);
        this.loader = loader;
    }

    @Override
    protected Loaded enable(Protocol.Grant grant, byte[] jarBytes) throws Exception {
        ProductClassLoader cl = null;
        BungeeProductPlugin plugin = null;
        try {
            ProductJar jar = ProductJar.parse(jarBytes);
            byte[] yml = jar.get("bungee.yml");
            if (yml == null) {
                throw new IllegalStateException("jar sem bungee.yml");
            }
            PluginDescription desc = parseDescription(yml);

            for (String dep : desc.getDepends()) {
                if (loader.getProxy().getPluginManager().getPlugin(dep) == null) {
                    throw new IllegalStateException("depende do plugin '" + dep + "', que não está instalado");
                }
            }

            cl = new ProductClassLoader(loader.getClass().getClassLoader(), jar, desc.getName(), PARENT_ONLY);
            Class<?> main = Class.forName(desc.getMain(), true, cl);
            if (!BungeeProductPlugin.class.isAssignableFrom(main)) {
                throw new IllegalStateException(desc.getMain() + " precisa estender BungeeProductPlugin");
            }
            plugin = (BungeeProductPlugin) main.getDeclaredConstructor().newInstance();

            File dataFolder = prepareDataFolder(jar, desc.getName());
            plugin.attach(loader, desc, dataFolder);

            ClassLoader previous = Thread.currentThread().getContextClassLoader();
            Thread.currentThread().setContextClassLoader(cl);
            try {
                plugin.onLoad();
                plugin.onEnable();
            } finally {
                Thread.currentThread().setContextClassLoader(previous);
            }
            plugin.markEnabled(true);
            return new Loaded(grant.getId(), desc.getName(), desc.getVersion(), grant.getSha256(), cl, plugin);
        } catch (Throwable t) {
            try {
                if (plugin != null && plugin.getLoader() != null) {
                    plugin.markEnabled(false);
                    plugin.releaseResources();
                }
            } catch (Throwable ignored) {
                // limpeza de melhor esforço
            }
            if (cl != null) {
                cl.close();
            }
            if (t instanceof Exception) {
                throw (Exception) t;
            }
            throw new RuntimeException(t);
        }
    }

    @Override
    protected void disable(Loaded product) {
        BungeeProductPlugin plugin = (BungeeProductPlugin) product.state;
        try {
            plugin.onDisable();
        } finally {
            plugin.markEnabled(false);
            plugin.releaseResources();
        }
    }

    // ------------------------------------------------------------------ bungee.yml

    private static PluginDescription parseDescription(byte[] yml) {
        Object raw = new Yaml().load(new ByteArrayInputStream(yml));
        if (!(raw instanceof Map)) {
            throw new IllegalStateException("bungee.yml inválido");
        }
        Map<?, ?> map = (Map<?, ?>) raw;
        String name = string(map, "name");
        String main = string(map, "main");
        if (name == null || main == null) {
            throw new IllegalStateException("bungee.yml precisa de 'name' e 'main'");
        }
        PluginDescription d = new PluginDescription();
        d.setName(name);
        d.setMain(main);
        d.setVersion(string(map, "version") == null ? "1.0" : string(map, "version"));
        d.setAuthor(string(map, "author"));
        d.setDescription(string(map, "description"));
        d.setDepends(set(map.get("depends")));
        d.setSoftDepends(set(map.get("softDepends")));
        return d;
    }

    private static String string(Map<?, ?> map, String key) {
        Object v = map.get(key);
        return v == null ? null : v.toString();
    }

    private static Set<String> set(Object raw) {
        Set<String> out = new HashSet<String>();
        if (raw instanceof Collection) {
            for (Object o : (Collection<?>) raw) {
                out.add(String.valueOf(o));
            }
        }
        return out;
    }
}
