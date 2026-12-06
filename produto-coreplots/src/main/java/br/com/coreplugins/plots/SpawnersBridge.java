package br.com.coreplugins.plots;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;

import org.bukkit.World;

import br.com.coreplugins.api.ProductPlugin;

/**
 * Ponte por reflexão com o produto coreSpawners (mesmo padrão do coreEconomias: o registro INSTANCES do loader).
 * Antes de apagar blocos de um terreno, os geradores dali são removidos do coreSpawners (registro, mob e holograma);
 * sem isso o gerador continuava existindo sem bloco: o holograma voltava e os mobs continuavam sendo gerados.
 */
public final class SpawnersBridge {
    private static boolean warned;

    private SpawnersBridge() {}

    /** Remove os geradores do retângulo (coordenadas de bloco, inclusivas). Devolve quantos foram removidos. */
    public static int purge(CorePlots pl, World w, int x0, int z0, int x1, int z1) {
        try {
            Object product = find("coreSpawners");
            if (product == null) return 0;
            Object manager = product.getClass().getMethod("spawners").invoke(product);
            Method m = manager.getClass().getMethod("removeInArea", String.class, int.class, int.class, int.class, int.class);
            Object r = m.invoke(manager, w.getName(), x0, z0, x1, z1);
            return r instanceof Number ? ((Number) r).intValue() : 0;
        } catch (NoSuchMethodException e) {
            if (!warned) {
                warned = true;
                pl.getLogger().warning("O coreSpawners instalado é antigo (sem removeInArea): atualize-o para os geradores "
                    + "serem removidos ao limpar/abandonar terrenos.");
            }
        } catch (Throwable t) {
            pl.getLogger().warning("Falha ao remover geradores do coreSpawners: " + t);
        }
        return 0;
    }

    private static Object find(String name) {
        try {
            Field f = ProductPlugin.class.getDeclaredField("INSTANCES");
            f.setAccessible(true);
            Object v = f.get(null);
            if (!(v instanceof Map)) return null;
            for (Object o : new ArrayList<Object>(((Map<?, ?>) v).values())) {
                if (o instanceof ProductPlugin) {
                    ProductPlugin pp = (ProductPlugin) o;
                    if (pp.getName().equalsIgnoreCase(name) && pp.isEnabled()) return pp;
                }
            }
        } catch (Throwable ignored) {
            // registro indisponível: sem coreSpawners
        }
        return null;
    }
}
