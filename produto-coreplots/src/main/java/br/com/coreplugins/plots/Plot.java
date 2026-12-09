package br.com.coreplugins.plots;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Plot {
    public enum Role { DONO, CONFIAVEL, MEMBRO, NEGADO, VISITANTE }

    /** Direções de mesclagem (bits de {@link #merged()}). Norte = -Z, leste = +X, sul = +Z, oeste = -X. */
    public static final int N = 1;
    public static final int E = 2;
    public static final int S = 4;
    public static final int W = 8;
    public static final int[] DIRS = {N, E, S, W};
    public static final int[] DX = {0, 1, 0, -1};
    public static final int[] DZ = {-1, 0, 1, 0};
    public static final String[] DIR_NAMES = {"norte", "leste", "sul", "oeste"};

    public static int opposite(int dir) { return dir == N ? S : dir == S ? N : dir == E ? W : E; }

    /** Índice (0..3) de uma direção em DIRS. */
    public static int index(int dir) { return dir == N ? 0 : dir == E ? 1 : dir == S ? 2 : 3; }

    private final PlotId id;
    private UUID owner;
    private long since = System.currentTimeMillis();
    private final Set<UUID> trusted = new LinkedHashSet<UUID>();
    private final Set<UUID> members = new LinkedHashSet<UUID>();
    private final Set<UUID> denied = new LinkedHashSet<UUID>();
    private final Map<String, Boolean> flags = new LinkedHashMap<String, Boolean>();
    private String wall;
    private String parede;
    private int merged;
    private String biome;
    private double sale = -1;
    private String saleCurrency;
    private double[] home;

    public Plot(PlotId id, UUID owner) {
        this.id = id;
        this.owner = owner;
    }

    public PlotId id() { return id; }
    public UUID owner() { return owner; }
    public void setOwner(UUID o) { this.owner = o; }
    public long since() { return since; }
    public void setSince(long s) { this.since = s; }
    public Set<UUID> trusted() { return trusted; }
    public Set<UUID> members() { return members; }
    public Set<UUID> denied() { return denied; }
    public Map<String, Boolean> flags() { return flags; }
    public String wall() { return wall; }
    public void setWall(String w) { this.wall = w; }
    public String parede() { return parede; }
    public void setParede(String w) { this.parede = w; }
    public int merged() { return merged; }
    public void setMerged(int m) { this.merged = m & 15; }
    public boolean isMerged(int dir) { return (merged & dir) != 0; }
    public void setMerged(int dir, boolean on) { merged = on ? (merged | dir) : (merged & ~dir); }
    public String biome() { return biome; }
    public void setBiome(String b) { this.biome = b; }
    public double sale() { return sale; }
    public void setSale(double s) { this.sale = s; }
    /** Economia em que o preço está ("core:moeda" ou "vault"); null = a padrão do servidor. */
    public String saleCurrency() { return saleCurrency; }
    public void setSaleCurrency(String c) { this.saleCurrency = c == null || c.isEmpty() ? null : c; }
    public boolean forSale() { return sale > 0; }
    public double[] home() { return home; }
    public void setHome(double[] h) { this.home = h; }

    public Role roleOf(UUID u) {
        if (u.equals(owner)) return Role.DONO;
        if (trusted.contains(u)) return Role.CONFIAVEL;
        if (members.contains(u)) return Role.MEMBRO;
        if (denied.contains(u)) return Role.NEGADO;
        return Role.VISITANTE;
    }

    public void setRole(UUID u, Role r) {
        trusted.remove(u);
        members.remove(u);
        denied.remove(u);
        if (r == Role.CONFIAVEL) trusted.add(u);
        else if (r == Role.MEMBRO) members.add(u);
        else if (r == Role.NEGADO) denied.add(u);
    }
}
