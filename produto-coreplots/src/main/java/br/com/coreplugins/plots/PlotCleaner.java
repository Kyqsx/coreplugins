package br.com.coreplugins.plots;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

/** Devolve o terreno ao estado original, em fatias por tick (não trava o servidor). */
public final class PlotCleaner {
    private PlotCleaner() {}

    public static void clear(final CorePlots pl, final PlotId id, final Runnable done) {
        final World w = pl.world();
        final PlotGrid g = pl.grid();
        final PlotManager mgr = pl.plots();
        if (!mgr.busy().add(id)) return;

        final int x0 = g.minX(id.x());
        final int z0 = g.minZ(id.z());
        final int size = g.size;
        final int minY = w.getMinHeight();
        final int maxY = w.getMaxHeight();
        final WorldSpec spec = pl.spec();
        final int budget = Math.max(5000, pl.getConfig().getInt("limpeza.blocos-por-tick", 60000));
        final int total = size * size;

        // geradores do coreSpawners (registro + mob + holograma) saem ANTES de apagar os blocos
        SpawnersBridge.purge(pl, w, x0, z0, x0 + size - 1, z0 + size - 1);

        BukkitTask task = new BukkitRunnable() {
            int idx = 0;

            @Override public void run() {
                try {
                    int used = 0;
                    while (idx < total && used < budget) {
                        int x = x0 + idx / size;
                        int z = z0 + idx % size;
                        idx++;
                        for (int y = maxY - 1; y >= minY; y--) {
                            Material target = spec.interiorBlock(x, y, z);
                            Block b = w.getBlockAt(x, y, z);
                            if (b.getType() != target) b.setType(target, false);
                        }
                        used += maxY - minY;
                    }
                    if (idx >= total) {
                        cancel();
                        SpawnersBridge.purge(pl, w, x0, z0, x0 + size - 1, z0 + size - 1);
                        removeEntities(w, g, id);
                        mgr.busy().remove(id);
                        if (done != null) done.run();
                    }
                } catch (Throwable t) {
                    cancel();
                    mgr.busy().remove(id);
                    pl.getLogger().severe("Falha ao limpar terreno " + id + ": " + t);
                }
            }
        }.runTaskTimer(pl.getLoader(), 1L, 1L);
        pl.track(task);
    }

    private static void removeEntities(World w, PlotGrid g, PlotId id) {
        double cx = g.centerX(id.x()) + 0.5;
        double cz = g.centerZ(id.z()) + 0.5;
        double half = g.size / 2.0 + 1;
        double cy = (w.getMinHeight() + w.getMaxHeight()) / 2.0;
        double hy = (w.getMaxHeight() - w.getMinHeight()) / 2.0;
        for (Entity e : w.getNearbyEntities(new org.bukkit.Location(w, cx, cy, cz), half, hy, half)) {
            if (e instanceof Player) continue;
            if (g.plotAt(e.getLocation().getBlockX(), e.getLocation().getBlockZ()) != null
                && id.equals(g.plotAt(e.getLocation().getBlockX(), e.getLocation().getBlockZ()))) {
                e.remove();
            }
        }
    }
}
