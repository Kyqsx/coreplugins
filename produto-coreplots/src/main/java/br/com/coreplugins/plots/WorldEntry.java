package br.com.coreplugins.plots;

import org.bukkit.World;

/** Um mundo de terrenos registrado: nome, valores de geração, grade e o mundo do Bukkit. Só um deles é o ativo. */
public final class WorldEntry {
    public final String name;
    public final WorldSpec spec;
    public PlotGrid grid;
    public World world;

    public WorldEntry(String name, WorldSpec spec) {
        this.name = name;
        this.spec = spec;
        this.spec.name = name;
        this.grid = new PlotGrid(spec);
    }
}
