package br.com.coreplugins.plots;

/**
 * Geometria da grade infinita. Tudo é calculado por aritmética a partir da coordenada do bloco,
 * então não existe limite de mundo: quanto mais o jogador anda, mais grade o gerador cria.
 *
 * Em cada eixo, um período tem (rua + tamanho) blocos:
 *   m = floorMod(v - deslocamento, periodo)
 *   m em [0, rua)       -> rua   (m == 0 e m == rua-1 são as casas do muro)
 *   m em [rua, periodo) -> interior do terreno
 */
public final class PlotGrid {
    public static final int NONE = 0;
    public static final int WALL = 1;
    public static final int INSIDE = 2;

    public final int size;
    public final int road;
    public final int period;
    /** Altura do piso do terreno (plot.height). */
    public final int ground;
    /** Deslocamento da grade (road.offset.x / road.offset.z do PlotSquared). */
    public final int offX;
    public final int offZ;

    public PlotGrid(int size, int road, int ground) {
        this(size, road, ground, 0, 0);
    }

    public PlotGrid(int size, int road, int ground, int offX, int offZ) {
        this.size = Math.max(8, size);
        this.road = Math.max(3, road);
        this.period = this.size + this.road;
        this.ground = ground;
        this.offX = offX;
        this.offZ = offZ;
    }

    public PlotGrid(WorldSpec s) {
        this(s.size, s.road, s.plotY, s.offX, s.offZ);
    }

    private int kind(int v) {
        int m = Math.floorMod(v, period);
        if (m >= road) return INSIDE;
        if (m == road - 1 || m == 0) return WALL;
        return NONE;
    }

    /** Classifica uma coordenada X / Z (já considerando o deslocamento da grade). */
    public int kindX(int x) { return kind(x - offX); }
    public int kindZ(int z) { return kind(z - offZ); }

    /** Terreno em que o bloco (x,z) está dentro; null se for rua ou muro. */
    public PlotId plotAt(int x, int z) {
        if (kindX(x) == INSIDE && kindZ(z) == INSIDE) {
            return new PlotId(Math.floorDiv(x - offX, period), Math.floorDiv(z - offZ, period));
        }
        return null;
    }

    /** true se o bloco (x,z) faz parte do anel de muro de algum terreno. */
    public boolean isWall(int x, int z) {
        int kx = kindX(x);
        int kz = kindZ(z);
        return kx != NONE && kz != NONE && !(kx == INSIDE && kz == INSIDE);
    }

    public boolean isInside(int x, int z) { return kindX(x) == INSIDE && kindZ(z) == INSIDE; }

    public int minX(int i) { return i * period + road + offX; }
    public int maxX(int i) { return i * period + period - 1 + offX; }
    public int minZ(int j) { return j * period + road + offZ; }
    public int maxZ(int j) { return j * period + period - 1 + offZ; }
    public int centerX(int i) { return minX(i) + size / 2; }
    public int centerZ(int j) { return minZ(j) + size / 2; }

    /** Coordenada X / Z do cruzamento de ruas mais próximo da origem da grade. */
    public int spawnX() { return offX + road / 2; }
    public int spawnZ() { return offZ + road / 2; }
}
