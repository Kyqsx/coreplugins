package br.com.coreplugins.plots;

/** Coordenada de um terreno na grade (pode ser negativa). */
public final class PlotId {
    private final int x;
    private final int z;

    public PlotId(int x, int z) {
        this.x = x;
        this.z = z;
    }

    public int x() { return x; }
    public int z() { return z; }

    public static PlotId parse(String s) {
        String[] p = s.split(";");
        return new PlotId(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()));
    }

    @Override public boolean equals(Object o) {
        if (!(o instanceof PlotId)) return false;
        PlotId b = (PlotId) o;
        return b.x == x && b.z == z;
    }

    @Override public int hashCode() { return 31 * x + z; }

    @Override public String toString() { return x + ";" + z; }
}
