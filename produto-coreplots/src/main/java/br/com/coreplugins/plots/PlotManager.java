package br.com.coreplugins.plots;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

/** Terrenos em memória (consulta rápida nos eventos) com gravação no MySQL por trás. */
public final class PlotManager {
    public static final String[] FLAGS = {
        "pvp", "monstros", "animais", "explosoes", "fogo", "interacao-visitantes", "fechado"
    };

    private final CorePlots pl;
    private final Map<PlotId, Plot> plots = new HashMap<PlotId, Plot>();
    private final Set<PlotId> busy = new HashSet<PlotId>();
    private final Set<PlotId> dirtyIds = new LinkedHashSet<PlotId>();
    private BukkitTask saver;

    public PlotManager(CorePlots pl) { this.pl = pl; }

    public void load() throws SQLException {
        plots.clear();
        for (Plot p : pl.database().loadAll()) plots.put(p.id(), p);
        pl.getLogger().info(plots.size() + " terreno(s) carregado(s) do banco.");
    }

    /** Marca um terreno para gravar (junta várias mudanças seguidas numa gravação só). */
    public void dirty(Plot p) {
        if (p == null) return;
        dirtyIds.add(p.id());
        if (saver != null) return;
        long delay = Math.max(10L, pl.getConfig().getLong("salvamento.atraso-ticks", 40L));
        saver = Bukkit.getScheduler().runTaskLater(pl.getLoader(), new Runnable() {
            @Override public void run() {
                saver = null;
                flush();
            }
        }, delay);
        pl.track(saver);
    }

    private void flush() {
        List<Database.Row> rows = new ArrayList<Database.Row>();
        for (PlotId id : dirtyIds) {
            Plot p = plots.get(id);
            if (p != null) rows.add(new Database.Row(p));
        }
        dirtyIds.clear();
        pl.database().save(rows);
    }

    /** Grava o que estiver pendente (usado ao desligar; o banco espera a fila terminar). */
    public void saveNow() {
        if (saver != null) {
            saver.cancel();
            saver = null;
        }
        flush();
    }

    public Plot get(PlotId id) { return plots.get(id); }

    /**
     * Terreno a que o bloco (x,z) pertence, considerando terrenos mesclados: a rua entre dois terrenos
     * mesclados passa a ser do terreno (os cruzamentos só quando os quatro terrenos em volta estão ligados).
     * Devolve null em rua/muro. Todo o código de proteção usa esta função, não a grade crua.
     */
    public PlotId idAt(int x, int z) {
        PlotGrid g = pl.grid();
        PlotId id = g.plotAt(x, z);
        if (id != null) return id;
        boolean rx = g.kindX(x) != PlotGrid.INSIDE;
        boolean rz = g.kindZ(z) != PlotGrid.INSIDE;
        int i = Math.floorDiv(x - g.offX, g.period);
        int j = Math.floorDiv(z - g.offZ, g.period);
        if (rx && !rz) {
            Plot p = plots.get(new PlotId(i, j));
            return p != null && p.isMerged(Plot.W) ? p.id() : null;
        }
        if (!rx && rz) {
            Plot p = plots.get(new PlotId(i, j));
            return p != null && p.isMerged(Plot.N) ? p.id() : null;
        }
        if (rx && rz) {
            Plot d = plots.get(new PlotId(i, j));
            Plot b = plots.get(new PlotId(i - 1, j));
            Plot c = plots.get(new PlotId(i, j - 1));
            if (d != null && b != null && c != null && d.isMerged(Plot.W) && d.isMerged(Plot.N)
                && b.isMerged(Plot.N) && c.isMerged(Plot.W)) {
                return d.id();
            }
        }
        return null;
    }

    /** Vizinho de um terreno numa direção (null se não existe/sem dono). */
    public Plot neighbor(Plot p, int dir) {
        int k = Plot.index(dir);
        return plots.get(new PlotId(p.id().x() + Plot.DX[k], p.id().z() + Plot.DZ[k]));
    }
    public Collection<Plot> all() { return plots.values(); }

    public Plot create(PlotId id, UUID owner) {
        Plot p = new Plot(id, owner);
        for (String f : FLAGS) p.flags().put(f, pl.getConfig().getBoolean("flags-padrao." + f, false));
        plots.put(id, p);
        dirty(p);
        return p;
    }

    public void remove(Plot p) {
        plots.remove(p.id());
        dirtyIds.remove(p.id());
        pl.database().delete(p.id());
    }

    public List<Plot> ownedBy(UUID u) {
        List<Plot> l = new ArrayList<Plot>();
        for (Plot p : plots.values()) if (p.owner().equals(u)) l.add(p);
        l.sort(Comparator.comparingLong(Plot::since));
        return l;
    }

    public List<Plot> forSale() {
        List<Plot> l = new ArrayList<Plot>();
        for (Plot p : plots.values()) if (p.forSale()) l.add(p);
        l.sort(Comparator.comparingDouble(Plot::sale));
        return l;
    }

    public boolean flag(PlotId id, String flag) {
        Plot p = id == null ? null : plots.get(id);
        if (p != null && p.flags().containsKey(flag)) return p.flags().get(flag);
        return pl.getConfig().getBoolean("flags-padrao." + flag, false);
    }

    public Set<PlotId> busy() { return busy; }

    /** Próximo terreno livre, andando em anéis a partir do centro (0,0). */
    public PlotId nextFree() {
        PlotId c = new PlotId(0, 0);
        if (free(c)) return c;
        for (int r = 1; r < 100000; r++) {
            for (int i = -r; i <= r; i++) {
                PlotId a = new PlotId(i, -r);
                if (free(a)) return a;
                PlotId b = new PlotId(i, r);
                if (free(b)) return b;
            }
            for (int j = -r + 1; j <= r - 1; j++) {
                PlotId a = new PlotId(-r, j);
                if (free(a)) return a;
                PlotId b = new PlotId(r, j);
                if (free(b)) return b;
            }
        }
        return null;
    }

    private boolean free(PlotId id) { return !plots.containsKey(id) && !busy.contains(id); }
}
