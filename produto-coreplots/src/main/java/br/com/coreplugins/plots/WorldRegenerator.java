package br.com.coreplugins.plots;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Reescreve, em fatias por tick, tudo o que já foi gerado no mundo para seguir o WorldSpec atual.
 * Terrenos com dono (e em limpeza) ficam intactos; ruas e terrenos livres são refeitos por completo.
 * Chunks novos não precisam disso: o gerador já usa os valores novos.
 */
public final class WorldRegenerator {
    private WorldRegenerator() {}

    private static long key(int cx, int cz) { return ((long) cx << 32) | (cz & 0xffffffffL); }

    /** Chunks que existem em disco (cabeçalho dos arquivos .mca) + os carregados agora. */
    private static List<Long> chunks(World w) {
        Set<Long> set = new LinkedHashSet<Long>();
        File dir = new File(w.getWorldFolder(), "region");
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                String n = f.getName();
                if (!n.startsWith("r.") || !n.endsWith(".mca")) continue;
                String[] parts = n.split("\\.");
                if (parts.length != 4) continue;
                int rx, rz;
                try {
                    rx = Integer.parseInt(parts[1]);
                    rz = Integer.parseInt(parts[2]);
                } catch (NumberFormatException e) {
                    continue;
                }
                try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
                    if (raf.length() < 4096) continue;
                    byte[] h = new byte[4096];
                    raf.readFully(h);
                    for (int i = 0; i < 1024; i++) {
                        if (h[i * 4] != 0 || h[i * 4 + 1] != 0 || h[i * 4 + 2] != 0 || h[i * 4 + 3] != 0) {
                            set.add(key(rx * 32 + (i & 31), rz * 32 + (i >> 5)));
                        }
                    }
                } catch (Exception ignored) {
                    // arquivo ilegível: os chunks dele não entram (o jogo regenera sozinho se estiver corrompido)
                }
            }
        }
        for (Chunk c : w.getLoadedChunks()) set.add(key(c.getX(), c.getZ()));
        return new ArrayList<Long>(set);
    }

    /**
     * Regenera um mundo. Se for o mundo ativo, terrenos com dono (e em limpeza) ficam intactos;
     * nos demais mundos (sem terrenos) tudo é refeito.
     */
    public static void start(final CorePlots pl, final WorldEntry entry, Player starter) {
        final World w = entry.world;
        final boolean isActive = entry == pl.activeEntry();
        final PlotManager mgr = pl.plots();
        final UUID who = starter == null ? null : starter.getUniqueId();
        pl.setRegenerating(true);
        final List<Long> list;
        try {
            w.save();
            list = chunks(w);
        } catch (Throwable t) {
            pl.setRegenerating(false);
            pl.getLogger().severe("Falha ao listar os chunks do mundo: " + t);
            return;
        }
        final int total = list.size();
        pl.msg().send(starter, "regenerando-inicio", "total", total);
        pl.getLogger().info("Regenerando " + total + " chunk(s) do mundo '" + w.getName() + "'.");
        final int minY = w.getMinHeight();
        final int maxY = w.getMaxHeight();
        final int budget = Math.max(5000, pl.getConfig().getInt("limpeza.blocos-por-tick", 60000));

        new BukkitRunnable() {
            int ci = 0;
            int col = 0;
            int lastPct = 0;

            @Override public void run() {
                try {
                    WorldSpec spec = entry.spec;
                    PlotGrid g = entry.grid;
                    int used = 0;
                    while (ci < total && used < budget) {
                        long k = list.get(ci);
                        int cx = (int) (k >> 32);
                        int cz = (int) k;
                        while (col < 256 && used < budget) {
                            int lx = col >> 4;
                            int lz = col & 15;
                            col++;
                            int x = cx * 16 + lx;
                            int z = cz * 16 + lz;
                            if (kept(isActive, mgr, g, x, z)) continue;
                            int kx = g.kindX(x);
                            int kz = g.kindZ(z);
                            int type = (kx == PlotGrid.NONE || kz == PlotGrid.NONE) ? 0
                                : (kx == PlotGrid.INSIDE && kz == PlotGrid.INSIDE) ? 2 : 1;
                            for (int y = minY; y < maxY; y++) {
                                Material target = type == 2 ? spec.interiorBlock(x, y, z)
                                    : type == 1 ? spec.ringBlock(x, y, z) : spec.roadBlockAt(x, y, z);
                                Block b = w.getBlockAt(x, y, z);
                                if (b.getType() != target) b.setType(target, false);
                            }
                            used += maxY - minY;
                        }
                        if (col >= 256) {
                            for (int bx = 0; bx < 4; bx++) {
                                for (int bz = 0; bz < 4; bz++) {
                                    int x = cx * 16 + bx * 4;
                                    int z = cz * 16 + bz * 4;
                                    if (kept(isActive, mgr, g, x, z)) continue;
                                    for (int y = minY; y < maxY; y += 4) w.setBiome(x, y, z, spec.biome);
                                }
                            }
                            col = 0;
                            ci++;
                            int pct = ci * 100 / Math.max(1, total);
                            if (pct >= lastPct + 10 && pct < 100) {
                                lastPct = pct - pct % 10;
                                pl.msg().send(player(who), "regenerando-progresso", "pct", pct);
                            }
                        }
                    }
                    if (ci >= total) {
                        cancel();
                        if (isActive) for (Plot p : mgr.all()) pl.actions().paintWall(p); // muro dos terrenos com dono na altura/bloco novos
                        pl.setRegenerating(false);
                        pl.getLogger().info("Regeneração concluída (" + total + " chunks).");
                        pl.msg().send(player(who), "regenerado", "total", total);
                    }
                } catch (Throwable t) {
                    cancel();
                    pl.setRegenerating(false);
                    pl.getLogger().severe("Falha ao regenerar o mundo: " + t);
                }
            }
        }.runTaskTimer(pl.getLoader(), 1L, 1L);
    }

    /** Interior de terreno com dono (ou em limpeza): a construção do jogador não é tocada. */
    private static boolean kept(boolean isActive, PlotManager mgr, PlotGrid g, int x, int z) {
        if (!isActive) return false;
        PlotId id = g.plotAt(x, z);
        return id != null && (mgr.get(id) != null || mgr.busy().contains(id));
    }

    private static Player player(UUID u) { return u == null ? null : Bukkit.getPlayer(u); }
}
