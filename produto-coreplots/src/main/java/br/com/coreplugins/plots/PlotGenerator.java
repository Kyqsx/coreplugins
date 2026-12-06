package br.com.coreplugins.plots;

import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

/**
 * Gerador infinito da grade. Função pura de (chunkX, chunkZ): sem estado, sem limite de distância.
 * Cada chunk novo que o jogador descobre já nasce com terrenos, muros e ruas no lugar certo.
 */
public final class PlotGenerator extends ChunkGenerator {
    private volatile PlotGrid grid;
    private final WorldSpec spec;

    public PlotGenerator(PlotGrid grid, WorldSpec spec) {
        this.grid = grid;
        this.spec = spec;
    }

    /** Chamado depois de editar o mundo: passa a usar a grade nova nos próximos chunks. */
    public void refresh() { this.grid = new PlotGrid(spec); }

    @Override
    public void generateNoise(WorldInfo info, Random random, int chunkX, int chunkZ, ChunkData data) {
        final PlotGrid grid = this.grid;
        int lo = Math.max(info.getMinHeight(), spec.genMin);
        int hi = Math.min(info.getMaxHeight() - 1, Math.min(spec.genMax, spec.topY()));
        for (int lx = 0; lx < 16; lx++) {
            int x = chunkX * 16 + lx;
            int kx = grid.kindX(x);
            for (int lz = 0; lz < 16; lz++) {
                int z = chunkZ * 16 + lz;
                int kz = grid.kindZ(z);
                int type; // 0 = rua, 1 = muro, 2 = interior
                if (kx == PlotGrid.NONE || kz == PlotGrid.NONE) type = 0;
                else if (kx == PlotGrid.INSIDE && kz == PlotGrid.INSIDE) type = 2;
                else type = 1;
                column(data, lx, lz, x, z, lo, hi, type);
            }
        }
    }

    /** Preenche uma coluna agrupando blocos iguais seguidos (poucas chamadas quando o bloco não é misto). */
    private void column(ChunkData data, int lx, int lz, int x, int z, int lo, int hi, int type) {
        Material run = null;
        int runStart = lo;
        for (int y = lo; y <= hi + 1; y++) {
            Material m = y > hi ? Material.AIR : block(type, x, y, z);
            if (run == null) {
                run = m;
                runStart = y;
            } else if (m != run) {
                if (run != Material.AIR) data.setRegion(lx, runStart, lz, lx + 1, y, lz + 1, run);
                run = m;
                runStart = y;
            }
        }
        if (run != null && run != Material.AIR && hi + 1 > runStart) {
            data.setRegion(lx, runStart, lz, lx + 1, hi + 1, lz + 1, run);
        }
    }

    private Material block(int type, int x, int y, int z) {
        switch (type) {
            case 2: return spec.interiorBlock(x, y, z);
            case 1: return spec.ringBlock(x, y, z);
            default: return spec.roadBlockAt(x, y, z);
        }
    }

    @Override public boolean shouldGenerateNoise() { return false; }
    @Override public boolean shouldGenerateSurface() { return false; }
    @Override public boolean shouldGenerateBedrock() { return false; }
    @Override public boolean shouldGenerateCaves() { return false; }
    @Override public boolean shouldGenerateDecorations() { return false; }
    @Override public boolean shouldGenerateMobs() { return false; }
    @Override public boolean shouldGenerateStructures() { return false; }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo info, int x, int y, int z) {
                return spec.biome;
            }

            @Override
            public List<Biome> getBiomes(WorldInfo info) {
                return Collections.singletonList(spec.biome);
            }
        };
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        PlotGrid g = this.grid;
        return new Location(world, g.spawnX() + 0.5, spec.roadY + 1, g.spawnZ() + 0.5);
    }
}
