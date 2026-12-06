package br.com.coreplugins.plots;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Repinta ruas, muros e áreas mescladas de uma região, em fatias por tick. Cada coluna (x,z) fora do interior de um
 * terreno é classificada pelo estado ATUAL das mesclagens:
 *  - interior  : pertence a um terreno (inclui a rua entre terrenos mesclados) -> blocos do interior do terreno;
 *  - muro      : fora de qualquer terreno, mas encostada (8 vizinhos) num interior -> muro com borda e parede do terreno;
 *  - rua       : o resto.
 * Por isso mesclar, separar, trocar borda e trocar parede usam o mesmo código e sempre ficam consistentes.
 */
public final class PlotPainter {
    private static final int INTERIOR = 0;
    private static final int WALL = 1;
    private static final int ROAD = 2;

    private PlotPainter() {}

    /** Ids de terrenos que ficam "ocupados" (bloqueados para claim/limpar/etc.) enquanto a pintura roda. */
    public static boolean paint(final CorePlots pl, Collection<PlotId> lock, int minX, int minZ, int maxX, int maxZ,
                                int yLoReq, int yHiReq, final Runnable done) {
        final World w = pl.world();
        final PlotGrid g = pl.grid();
        final PlotManager mgr = pl.plots();
        final WorldSpec spec = pl.spec();
        final List<PlotId> ids = new ArrayList<PlotId>(lock);
        for (PlotId id : ids) if (mgr.busy().contains(id)) return false;
        mgr.busy().addAll(ids);

        final int yLo = Math.max(w.getMinHeight(), yLoReq);
        final int yHi = Math.min(w.getMaxHeight() - 1, yHiReq);

        // classificação de todas as colunas, uma vez, no início (o estado das mesclagens já foi atualizado)
        final List<int[]> cols = new ArrayList<int[]>();      // {x, z, tipo}
        final List<Plot> owners = new ArrayList<Plot>();     // terreno de referência (pode ser null)
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (g.plotAt(x, z) != null) continue;        // interior original: nunca muda
                PlotId own = mgr.idAt(x, z);
                if (own != null) {
                    cols.add(new int[] {x, z, INTERIOR});
                    owners.add(mgr.get(own));
                    continue;
                }
                PlotId near = null;
                for (int dx = -1; dx <= 1 && near == null; dx++) {
                    for (int dz = -1; dz <= 1 && near == null; dz++) {
                        if (dx != 0 || dz != 0) near = mgr.idAt(x + dx, z + dz);
                    }
                }
                cols.add(new int[] {x, z, near != null ? WALL : ROAD});
                owners.add(near != null ? mgr.get(near) : null);
            }
        }

        final int budget = Math.max(5000, pl.getConfig().getInt("limpeza.blocos-por-tick", 60000));
        final int perCol = Math.max(1, yHi - yLo + 1);
        final Map<Plot, Material> paredes = new HashMap<Plot, Material>();
        final int total = cols.size();

        final Runnable finish = new Runnable() {
            @Override public void run() {
                mgr.busy().removeAll(ids);
                if (done != null) done.run();
            }
        };

        // primeira fatia na hora (pinturas pequenas, como trocar a borda, terminam sem esperar um tick)
        final int[] idx = {0};
        final boolean[] finished = {false};
        class Slice {
            void run() {
                int used = 0;
                while (idx[0] < total && used < budget) {
                    int[] c = cols.get(idx[0]);
                    Plot p = owners.get(idx[0]);
                    idx[0]++;
                    for (int y = yHi; y >= yLo; y--) {
                        Material target = desired(pl, spec, paredes, c[2], p, c[0], y, c[1]);
                        Block b = w.getBlockAt(c[0], y, c[1]);
                        if (b.getType() != target) b.setType(target, false);
                    }
                    used += perCol;
                }
                if (idx[0] >= total) finished[0] = true;
            }
        }
        final Slice slice = new Slice();
        try {
            slice.run();
        } catch (Throwable t) {
            mgr.busy().removeAll(ids);
            pl.getLogger().severe("Falha ao pintar região: " + t);
            return true;
        }
        if (finished[0]) {
            finish.run();
            return true;
        }
        pl.track(new BukkitRunnable() {
            @Override public void run() {
                try {
                    slice.run();
                    if (finished[0]) {
                        cancel();
                        finish.run();
                    }
                } catch (Throwable t) {
                    cancel();
                    mgr.busy().removeAll(ids);
                    pl.getLogger().severe("Falha ao pintar região: " + t);
                }
            }
        }.runTaskTimer(pl.getLoader(), 1L, 1L));
        return true;
    }

    private static Material desired(CorePlots pl, WorldSpec spec, Map<Plot, Material> paredes, int kind, Plot p,
                                    int x, int y, int z) {
        if (kind == INTERIOR) return spec.interiorBlock(x, y, z);
        if (kind == ROAD) return spec.roadBlockAt(x, y, z);
        Material base = spec.ringBlock(x, y, z);
        if (p == null) return base;                                   // terreno livre: muro de terreno livre
        if (y == spec.wallTopY()) return pl.actions().wallOf(p).pick(x, y, z);
        if (p.parede() != null && y <= spec.wallY && y >= Math.min(spec.roadY, spec.plotY)
            && base != Material.AIR && base != Material.BEDROCK) {
            Material m = paredes.get(p);
            if (m == null) {
                m = Material.matchMaterial(p.parede());
                if (m == null) m = Material.STONE;
                paredes.put(p, m);
            }
            return m;
        }
        return base;
    }
}
