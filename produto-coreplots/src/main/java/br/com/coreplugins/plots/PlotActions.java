package br.com.coreplugins.plots;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import br.com.coreplugins.plots.Plot.Role;

/** Toda a lógica de terrenos. Comandos e menus chamam as mesmas funções, então se comportam igual. */
public final class PlotActions {
    private final CorePlots pl;

    public PlotActions(CorePlots pl) { this.pl = pl; }

    private Msg msg() { return pl.msg(); }
    private PlotGrid grid() { return pl.grid(); }
    private PlotManager mgr() { return pl.plots(); }

    // ---------------------------------------------------------------- consultas

    public boolean bypass(Player p) { return p.hasPermission("coreplots.admin.bypass"); }

    public boolean isAdmin(Player p) { return p.hasPermission("coreplots.admin"); }

    /** Recursos que o administrador pode ligar/desligar: mesclar, borda, parede (config recursos.*). */
    public boolean recurso(String nome) { return pl.getConfig().getBoolean("recursos." + nome, true); }

    public void setRecurso(String nome, boolean on) {
        pl.getConfig().set("recursos." + nome, on);
        pl.saveConfig();
    }

    private boolean recursoOk(Player p, String nome) {
        if (recurso(nome)) return true;
        msg().send(p, "recurso-desativado");
        return false;
    }

    public boolean perm(Player p, String node) {
        if (p.hasPermission(node)) return true;
        msg().send(p, "sem-permissao", "permissao", node);
        return false;
    }

    public boolean inWorld(Player p) {
        if (!pl.worldReady()) {
            msg().send(p, "mundo-nao-criado");
            return false;
        }
        if (p.getWorld().equals(pl.world())) return true;
        msg().send(p, "mundo-errado");
        return false;
    }

    public PlotId idAt(Location l) {
        return mgr().idAt(l.getBlockX(), l.getBlockZ());
    }

    public Plot plotAt(Location l) {
        PlotId id = idAt(l);
        return id == null ? null : mgr().get(id);
    }

    public boolean manages(Player p, Plot plot) {
        return plot.owner().equals(p.getUniqueId()) || bypass(p);
    }

    /** Construir/quebrar: dono e confiáveis sempre; membros só com o dono online. */
    public boolean canBuild(Player p, int x, int z) {
        if (bypass(p)) return true;
        PlotId id = mgr().idAt(x, z);
        if (id == null) return false;
        Plot plot = mgr().get(id);
        if (plot == null) return false;
        Role r = plot.roleOf(p.getUniqueId());
        if (r == Role.DONO || r == Role.CONFIAVEL) return true;
        return r == Role.MEMBRO && Bukkit.getPlayer(plot.owner()) != null;
    }

    /** Usar portas, botões, baús...: quem constrói, ou visitantes se a flag permitir. */
    public boolean canUse(Player p, int x, int z) {
        if (canBuild(p, x, z)) return true;
        PlotId id = mgr().idAt(x, z);
        if (id == null) return false;
        Plot plot = mgr().get(id);
        return plot != null && plot.roleOf(p.getUniqueId()) != Role.NEGADO
            && mgr().flag(id, "interacao-visitantes");
    }

    public boolean canEnter(Player p, Plot plot) {
        if (bypass(p)) return true;
        Role r = plot.roleOf(p.getUniqueId());
        if (r == Role.NEGADO) return false;
        if (r == Role.VISITANTE && mgr().flag(plot.id(), "fechado")) return false;
        return true;
    }

    public int limit(Player p) {
        if (p.hasPermission("coreplots.limite.ilimitado")) return Integer.MAX_VALUE;
        int best = pl.getConfig().getInt("limites.padrao", 1);
        for (PermissionAttachmentInfo info : p.getEffectivePermissions()) {
            String perm = info.getPermission();
            if (!info.getValue() || !perm.startsWith("coreplots.limite.")) continue;
            try {
                best = Math.max(best, Integer.parseInt(perm.substring("coreplots.limite.".length())));
            } catch (NumberFormatException ignored) {
                // coreplots.limite.ilimitado e afins
            }
        }
        return best;
    }

    public double claimPrice(Player p, int owned) {
        if (p.hasPermission("coreplots.gratis")) return 0;
        return Math.max(0, pl.getConfig().getDouble("economia.precos.adquirir", 0)
            + pl.getConfig().getDouble("economia.precos.aumento-por-terreno", 0) * owned);
    }

    public String name(UUID u) {
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n == null ? "?" : n;
    }

    // ---------------------------------------------------------------- economia

    private boolean charge(Player p, double price) {
        if (price <= 0) return true;
        EconomyLink e = pl.economy();
        if (!e.ativa()) {
            if (pl.getConfig().getBoolean("economia.permitir-sem-economia", false)) return true;
            msg().send(p, "economia-indisponivel");
            return false;
        }
        if (!e.cobrar(p, price)) {
            msg().send(p, "sem-saldo", "preco", e.fmt(price));
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- adquirir

    public void claimHere(Player p) {
        if (!perm(p, "coreplots.claim") || !inWorld(p)) return;
        PlotId id = idAt(p.getLocation());
        if (id == null) {
            msg().send(p, "fora-de-terreno");
            return;
        }
        claim(p, id);
    }

    /** Funciona de qualquer mundo: pega o próximo terreno livre e teleporta o jogador para o mundo de terrenos. */
    public void claimAuto(Player p) {
        if (!perm(p, "coreplots.claim")) return;
        PlotId id = mgr().nextFree();
        if (id == null) {
            msg().send(p, "sem-terreno-livre");
            return;
        }
        Plot plot = claim(p, id);
        if (plot != null) teleport(p, plot, false);
    }

    private Plot claim(Player p, PlotId id) {
        if (mgr().get(id) != null) {
            msg().send(p, "terreno-ocupado");
            return null;
        }
        if (mgr().busy().contains(id)) {
            msg().send(p, "terreno-limpando");
            return null;
        }
        int owned = mgr().ownedBy(p.getUniqueId()).size();
        int lim = limit(p);
        if (owned >= lim) {
            msg().send(p, "limite", "limite", lim);
            return null;
        }
        double price = claimPrice(p, owned);
        if (!charge(p, price)) return null;
        Plot plot = mgr().create(id, p.getUniqueId());
        paintWall(plot);
        msg().send(p, "adquirido", "id", id, "preco", price > 0 ? pl.economy().fmt(price) : "grátis");
        return plot;
    }

    // ---------------------------------------------------------------- muros

    /** Muro do terreno: o escolhido pelo dono, ou o muro "ocupado" da geração do mundo (pode ser uma mistura). */
    public BlockMix wallOf(Plot plot) {
        if (plot.wall() != null) {
            Material m = Material.matchMaterial(plot.wall());
            if (m != null) return BlockMix.of(m);
        }
        return pl.spec().wallClaimed;
    }

    public void paintWall(Plot plot) {
        if (plot.merged() != 0) repaintWalls(plot);
        else paintRing(plot.id(), wallOf(plot));
    }

    public void paintRing(PlotId id, BlockMix m) {
        World w = pl.world();
        PlotGrid g = grid();
        int y = pl.spec().wallTopY();
        int x0 = g.minX(id.x()) - 1;
        int x1 = g.maxX(id.x()) + 1;
        int z0 = g.minZ(id.z()) - 1;
        int z1 = g.maxZ(id.z()) + 1;
        for (int x = x0; x <= x1; x++) {
            w.getBlockAt(x, y, z0).setType(m.pick(x, y, z0), false);
            w.getBlockAt(x, y, z1).setType(m.pick(x, y, z1), false);
        }
        for (int z = z0 + 1; z < z1; z++) {
            w.getBlockAt(x0, y, z).setType(m.pick(x0, y, z), false);
            w.getBlockAt(x1, y, z).setType(m.pick(x1, y, z), false);
        }
    }

    /** Borda = bloco de cima do muro. */
    public void setWall(Player p, Plot plot, Material m) {
        if (!manages(p, plot) || !perm(p, "coreplots.borda") || !recursoOk(p, "borda")) return;
        if (mgr().busy().contains(plot.id())) {
            msg().send(p, "terreno-limpando");
            return;
        }
        for (Plot g : group(plot)) {
            g.setWall(m.name());
            mgr().dirty(g);
        }
        repaintWalls(plot);
        msg().send(p, "borda-alterada");
    }

    /** Parede = enchimento do muro (do chão até a altura do muro). m == null volta ao padrão do mundo. */
    public void setParede(Player p, Plot plot, Material m) {
        if (!manages(p, plot) || !perm(p, "coreplots.parede") || !recursoOk(p, "parede")) return;
        if (mgr().busy().contains(plot.id())) {
            msg().send(p, "terreno-limpando");
            return;
        }
        if (m != null && !validWallBlock(m)) {
            msg().send(p, "bloco-invalido");
            return;
        }
        for (Plot g : group(plot)) {
            g.setParede(m == null ? null : m.name());
            mgr().dirty(g);
        }
        repaintWalls(plot);
        msg().send(p, m == null ? "parede-padrao" : "parede-alterada");
    }

    public static boolean validWallBlock(Material m) {
        return m != null && m.isBlock() && m.isSolid() && !m.hasGravity() && m != Material.BEDROCK;
    }

    /** Repinta só a faixa do muro (da altura do chão ao topo) de todo o grupo mesclado. */
    private void repaintWalls(Plot plot) {
        List<Plot> grp = group(plot);
        PlotGrid g = grid();
        WorldSpec sp = pl.spec();
        int yLo = Math.min(sp.roadY, sp.plotY);
        int[] b = bounds(grp, g.road + 1);
        PlotPainter.paint(pl, ids(grp), b[0], b[1], b[2], b[3], yLo, sp.wallTopY(), null);
    }

    // ---------------------------------------------------------------- mesclar / separar

    /** Terrenos ligados a este por mesclagem (inclui ele mesmo). */
    public List<Plot> group(Plot start) {
        List<Plot> out = new ArrayList<Plot>();
        Set<PlotId> seen = new HashSet<PlotId>();
        ArrayDeque<Plot> q = new ArrayDeque<Plot>();
        q.add(start);
        seen.add(start.id());
        while (!q.isEmpty()) {
            Plot c = q.poll();
            out.add(c);
            for (int d : Plot.DIRS) {
                if (!c.isMerged(d)) continue;
                Plot n = mgr().neighbor(c, d);
                if (n != null && seen.add(n.id())) q.add(n);
            }
        }
        return out;
    }

    private static List<PlotId> ids(Collection<Plot> ps) {
        List<PlotId> l = new ArrayList<PlotId>();
        for (Plot p : ps) l.add(p.id());
        return l;
    }

    /** Retângulo (minX, minZ, maxX, maxZ) que cobre os terrenos mais uma margem em blocos. */
    private int[] bounds(Collection<Plot> ps, int margin) {
        PlotGrid g = grid();
        int x0 = Integer.MAX_VALUE;
        int z0 = Integer.MAX_VALUE;
        int x1 = Integer.MIN_VALUE;
        int z1 = Integer.MIN_VALUE;
        for (Plot p : ps) {
            x0 = Math.min(x0, g.minX(p.id().x()));
            z0 = Math.min(z0, g.minZ(p.id().z()));
            x1 = Math.max(x1, g.maxX(p.id().x()));
            z1 = Math.max(z1, g.maxZ(p.id().z()));
        }
        return new int[] {x0 - margin, z0 - margin, x1 + margin, z1 + margin};
    }

    public String dirName(int dir) { return Plot.DIR_NAMES[Plot.index(dir)]; }

    /** Por que não dá para mesclar nesta direção (null = dá). */
    public String mergeProblem(Plot plot, int dir) {
        if (plot.isMerged(dir)) return "mesclar-ja";
        Plot other = mgr().neighbor(plot, dir);
        if (other == null) return "mesclar-sem-vizinho";
        if (!other.owner().equals(plot.owner())) return "mesclar-outro-dono";
        if (plot.forSale() || other.forSale()) return "mesclar-a-venda";
        int max = pl.getConfig().getInt("mesclar.max-terrenos", 0);
        if (max > 0 && group(plot).size() + group(other).size() > max) return "mesclar-limite";
        return null;
    }

    public void merge(Player p, Plot plot, int dir) {
        if (!manages(p, plot) || !perm(p, "coreplots.mesclar") || !recursoOk(p, "mesclar")) return;
        String problem = mergeProblem(plot, dir);
        Plot other = mgr().neighbor(plot, dir);
        if (problem != null) {
            msg().send(p, problem, "direcao", dirName(dir), "limite", pl.getConfig().getInt("mesclar.max-terrenos", 0));
            return;
        }
        if (mgr().busy().contains(plot.id()) || mgr().busy().contains(other.id())) {
            msg().send(p, "terreno-limpando");
            return;
        }
        double price = p.hasPermission("coreplots.gratis") ? 0 : pl.getConfig().getDouble("economia.precos.mesclar", 0);
        if (!charge(p, price)) return;

        plot.setMerged(dir, true);
        other.setMerged(Plot.opposite(dir), true);
        share(plot, other);
        mgr().dirty(plot);
        mgr().dirty(other);

        final List<Plot> grp = group(plot);
        final PlotGrid g = grid();
        WorldSpec sp = pl.spec();
        int[] b = bounds(grp, g.road + 1);
        msg().send(p, "mesclando");
        final String a = plot.id().toString();
        final String o = other.id().toString();
        boolean started = PlotPainter.paint(pl, ids(grp), b[0], b[1], b[2], b[3],
            Math.max(pl.world().getMinHeight(), sp.genMin), sp.topY(), () -> msg().send(p, "mesclado", "a", a, "b", o));
        if (!started) msg().send(p, "terreno-limpando");
    }

    /** Dois terrenos mesclados viram um: as pessoas e as regras valem para os dois. */
    private void share(Plot a, Plot b) {
        for (UUID u : new ArrayList<UUID>(b.trusted())) if (a.roleOf(u) == Role.VISITANTE) a.setRole(u, Role.CONFIAVEL);
        for (UUID u : new ArrayList<UUID>(b.members())) if (a.roleOf(u) == Role.VISITANTE) a.setRole(u, Role.MEMBRO);
        for (UUID u : new ArrayList<UUID>(b.denied())) if (a.roleOf(u) == Role.VISITANTE) a.setRole(u, Role.NEGADO);
        for (UUID u : new ArrayList<UUID>(a.trusted())) b.setRole(u, Role.CONFIAVEL);
        for (UUID u : new ArrayList<UUID>(a.members())) b.setRole(u, Role.MEMBRO);
        for (UUID u : new ArrayList<UUID>(a.denied())) b.setRole(u, Role.NEGADO);
        b.flags().putAll(a.flags());
        b.setWall(a.wall());
        b.setParede(a.parede());
    }

    /** dir = 0 separa o terreno de todos os vizinhos mesclados; senão só nessa direção. */
    public void unmerge(final Player p, Plot plot, int dir) {
        if (!manages(p, plot) || !perm(p, "coreplots.separar")) return;
        if (mgr().busy().contains(plot.id())) {
            msg().send(p, "terreno-limpando");
            return;
        }
        final List<Plot> before = group(plot);
        for (Plot q : before) {
            if (mgr().busy().contains(q.id())) {
                msg().send(p, "terreno-limpando");
                return;
            }
        }
        final PlotGrid g = grid();
        final World w = pl.world();
        final int[] b = bounds(before, g.road + 1);

        // colunas que hoje pertencem ao terreno só por causa da mesclagem
        List<int[]> was = new ArrayList<int[]>();
        for (int x = b[0]; x <= b[2]; x++) {
            for (int z = b[1]; z <= b[3]; z++) {
                if (g.plotAt(x, z) == null && mgr().idAt(x, z) != null) was.add(new int[] {x, z});
            }
        }

        boolean any = false;
        for (int d : Plot.DIRS) {
            if ((dir != 0 && d != dir) || !plot.isMerged(d)) continue;
            Plot other = mgr().neighbor(plot, d);
            plot.setMerged(d, false);
            if (other != null) {
                other.setMerged(Plot.opposite(d), false);
                mgr().dirty(other);
            }
            any = true;
        }
        if (!any) {
            msg().send(p, "nao-mesclado");
            return;
        }
        mgr().dirty(plot);

        // o que estava na rua que volta a existir: geradores, entidades e jogadores
        java.util.Set<Long> lost = new HashSet<Long>();
        for (int[] c : was) {
            if (mgr().idAt(c[0], c[1]) == null) {
                lost.add(key(c[0], c[1]));
                SpawnersBridge.purge(pl, w, c[0], c[1], c[0], c[1]);
            }
        }
        if (!lost.isEmpty()) {
            double cx = (b[0] + b[2]) / 2.0 + 0.5;
            double cz = (b[1] + b[3]) / 2.0 + 0.5;
            double cy = (w.getMinHeight() + w.getMaxHeight()) / 2.0;
            for (org.bukkit.entity.Entity e : w.getNearbyEntities(new Location(w, cx, cy, cz),
                (b[2] - b[0]) / 2.0 + 2, (w.getMaxHeight() - w.getMinHeight()) / 2.0, (b[3] - b[1]) / 2.0 + 2)) {
                if (!lost.contains(key(e.getLocation().getBlockX(), e.getLocation().getBlockZ()))) continue;
                if (e instanceof Player) e.teleport(spot(plot));
                else e.remove();
            }
        }

        msg().send(p, "separando");
        final String id = plot.id().toString();
        PlotPainter.paint(pl, ids(before), b[0], b[1], b[2], b[3], w.getMinHeight(), w.getMaxHeight() - 1,
            () -> msg().send(p, "separado", "id", id));
    }

    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }

    // ---------------------------------------------------------------- teleporte

    /** Ponto de teleporte: o definido pelo dono, ou a rua em frente ao terreno. */
    public Location spot(Plot plot) {
        World w = pl.world();
        double[] h = plot.home();
        if (h != null) return new Location(w, h[0], h[1], h[2], (float) h[3], (float) h[4]);
        PlotGrid g = grid();
        return new Location(w, g.centerX(plot.id().x()) + 0.5, pl.spec().roadY + 1, g.minZ(plot.id().z()) - 1.5, 0f, 0f);
    }

    private Location front(Plot plot) {
        PlotGrid g = grid();
        return new Location(pl.world(), g.centerX(plot.id().x()) + 0.5, pl.spec().roadY + 1, g.minZ(plot.id().z()) - 1.5, 0f, 0f);
    }

    public void teleport(Player p, Plot plot, boolean checkEnter) {
        if (checkEnter && !canEnter(p, plot)) {
            msg().send(p, "entrada-negada");
            return;
        }
        p.teleport(spot(plot));
        msg().send(p, "teleportado", "id", plot.id(), "dono", name(plot.owner()));
    }

    /** n = 0 significa "não informado". */
    public void home(Player p, int n) {
        if (!perm(p, "coreplots.casa")) return;
        List<Plot> list = mgr().ownedBy(p.getUniqueId());
        if (list.isEmpty()) {
            msg().send(p, "sem-terrenos");
            return;
        }
        if (n == 0 && list.size() > 1) {
            pl.menus().meus(p, 0);
            return;
        }
        int idx = Math.max(1, n) - 1;
        if (idx >= list.size()) {
            msg().send(p, "terreno-inexistente", "n", n);
            return;
        }
        teleport(p, list.get(idx), false);
    }

    public void visit(Player p, OfflinePlayer owner, int n) {
        if (!perm(p, "coreplots.visitar")) return;
        List<Plot> list = mgr().ownedBy(owner.getUniqueId());
        if (list.isEmpty()) {
            msg().send(p, "jogador-sem-terreno", "jogador", owner.getName() == null ? "?" : owner.getName());
            return;
        }
        int idx = Math.max(1, n) - 1;
        if (idx >= list.size()) {
            msg().send(p, "terreno-inexistente", "n", n);
            return;
        }
        teleport(p, list.get(idx), true);
    }

    public void setHome(Player p) {
        if (!perm(p, "coreplots.definircasa") || !inWorld(p)) return;
        Plot plot = plotAt(p.getLocation());
        if (plot == null || !manages(p, plot)) {
            msg().send(p, "nao-e-seu");
            return;
        }
        Location l = p.getLocation();
        plot.setHome(new double[] {l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()});
        mgr().dirty(plot);
        msg().send(p, "casa-definida");
    }

    // ---------------------------------------------------------------- membros

    public void setRole(Player p, Plot plot, OfflinePlayer target, Role role) {
        if (!manages(p, plot) || !perm(p, "coreplots.pessoas")) return;
        UUID u = target.getUniqueId();
        if (u.equals(plot.owner())) {
            msg().send(p, "alvo-e-dono");
            return;
        }
        if (role == Role.VISITANTE) {
            plot.setRole(u, Role.VISITANTE);
            msg().send(p, "removido-do-terreno", "jogador", name(u));
        } else {
            plot.setRole(u, role);
            msg().send(p, "papel-definido", "jogador", name(u), "papel", roleName(role));
        }
        mgr().dirty(plot);
        if (role == Role.NEGADO) {
            Player online = Bukkit.getPlayer(u);
            if (online != null) eject(online, plot);
        }
    }

    public String roleName(Role r) {
        return msg().get("papel." + r.name().toLowerCase());
    }

    public void kick(Player p, Plot plot, Player target) {
        if (!manages(p, plot) || !perm(p, "coreplots.pessoas")) return;
        if (target.getUniqueId().equals(plot.owner()) || bypass(target)) {
            msg().send(p, "nao-pode-expulsar");
            return;
        }
        if (!plot.id().equals(idAt(target.getLocation()))) {
            msg().send(p, "nao-esta-no-terreno", "jogador", target.getName());
            return;
        }
        eject(target, plot);
        msg().send(p, "expulso", "jogador", target.getName());
    }

    /** Leva o jogador para a rua em frente ao terreno. */
    public void eject(Player target, Plot plot) {
        if (!target.getWorld().equals(pl.world())) return;
        if (!plot.id().equals(idAt(target.getLocation()))) return;
        target.teleport(front(plot));
        msg().send(target, "voce-foi-expulso", "id", plot.id());
    }

    // ---------------------------------------------------------------- flags / bioma

    /** Admin: força a regra para o mundo inteiro (true/false) ou libera (null) para os donos decidirem. */
    public void setWorldFlag(CommandSender s, String flag, Boolean value) {
        if (!s.hasPermission("coreplots.admin.flags")) {
            msg().send(s, "sem-permissao", "permissao", "coreplots.admin.flags");
            return;
        }
        mgr().setWorldFlag(flag, value);
        if (value == null) msg().send(s, "flag-mundo-liberada", "flag", pl.menus().flagName(flag));
        else msg().send(s, "flag-mundo-alterada", "flag", pl.menus().flagName(flag), "valor", msg().get(value ? "ligado" : "desligado"));
    }

    public void setFlag(Player p, Plot plot, String flag, boolean value) {
        if (!manages(p, plot) || !perm(p, "coreplots.flags")) return;
        if (mgr().worldFlag(flag) != null) {
            msg().send(p, "flag-travada", "flag", pl.menus().flagName(flag));
            return;
        }
        plot.flags().put(flag, value);
        mgr().dirty(plot);
        msg().send(p, "flag-alterada", "flag", pl.menus().flagName(flag), "valor", msg().get(value ? "ligado" : "desligado"));
        if (flag.equals("fechado") && value) {
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (plot.id().equals(idAt(o.getLocation())) && !canEnter(o, plot)) eject(o, plot);
            }
        }
    }

    public void setBiome(Player p, Plot plot, Biome biome) {
        if (!manages(p, plot) || !perm(p, "coreplots.bioma")) return;
        World w = pl.world();
        PlotGrid g = grid();
        int x0 = g.minX(plot.id().x());
        int z0 = g.minZ(plot.id().z());
        for (int x = x0; x < x0 + g.size; x += 4) {
            for (int z = z0; z < z0 + g.size; z += 4) {
                for (int y = w.getMinHeight(); y < w.getMaxHeight(); y += 4) {
                    w.setBiome(x, y, z, biome);
                }
            }
        }
        plot.setBiome(biome.name());
        mgr().dirty(plot);
        refreshChunks(w, x0, z0, x0 + g.size - 1, z0 + g.size - 1);
        msg().send(p, "bioma-alterado", "bioma", biome.name());
    }

    /** Reenvia os chunks do retângulo aos jogadores próximos: o cliente só lê o bioma novo quando recebe o chunk de novo. */
    @SuppressWarnings("deprecation")
    private void refreshChunks(World w, int x0, int z0, int x1, int z1) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (!w.isChunkLoaded(cx, cz)) continue;
                try {
                    w.refreshChunk(cx, cz);
                } catch (Throwable ignored) {
                    // versão sem refreshChunk: o bioma novo aparece quando o jogador reentrar na área
                }
            }
        }
    }

    // ---------------------------------------------------------------- limpar / abandonar

    public void clear(Player p, Plot plot) {
        if (!manages(p, plot) || !perm(p, "coreplots.limpar")) return;
        if (mgr().busy().contains(plot.id())) {
            msg().send(p, "terreno-limpando");
            return;
        }
        if (plot.merged() != 0) {
            msg().send(p, "separe-antes");
            return;
        }
        double price = p.hasPermission("coreplots.gratis") ? 0 : pl.getConfig().getDouble("economia.precos.limpar", 0);
        if (!charge(p, price)) return;
        msg().send(p, "limpando");
        PlotCleaner.clear(pl, plot.id(), () -> msg().send(p, "limpo", "id", plot.id()));
    }

    public void abandon(Player p, Plot plot) {
        if (!manages(p, plot) || !perm(p, "coreplots.abandonar")) return;
        if (mgr().busy().contains(plot.id())) {
            msg().send(p, "terreno-limpando");
            return;
        }
        if (plot.merged() != 0) {
            msg().send(p, "separe-antes");
            return;
        }
        final PlotId id = plot.id();
        mgr().remove(plot);
        paintRing(id, pl.spec().placeTopBlock ? pl.spec().wallFree : BlockMix.of(Material.AIR));
        msg().send(p, "abandonando");
        PlotCleaner.clear(pl, id, () -> msg().send(p, "abandonado", "id", id));
    }

    /** Admin: remove o dono e limpa (igual a abandonar, sem checar o dono). */
    public void adminRemove(Player p) {
        if (!perm(p, "coreplots.admin.remover") || !inWorld(p)) return;
        Plot plot = plotAt(p.getLocation());
        if (plot == null) {
            msg().send(p, "terreno-sem-dono");
            return;
        }
        abandon(p, plot);
    }

    public void adminSetOwner(Player p, OfflinePlayer target) {
        if (!perm(p, "coreplots.admin.definirdono") || !inWorld(p)) return;
        Plot plot = plotAt(p.getLocation());
        if (plot == null) {
            msg().send(p, "terreno-sem-dono");
            return;
        }
        if (plot.merged() != 0) {
            msg().send(p, "separe-antes");
            return;
        }
        plot.setOwner(target.getUniqueId());
        plot.setRole(target.getUniqueId(), Role.VISITANTE);
        mgr().dirty(plot);
        msg().send(p, "dono-alterado", "id", plot.id(), "jogador", name(target.getUniqueId()));
    }

    // ---------------------------------------------------------------- mercado

    public void sell(Player p, Plot plot, double price) { sell(p, plot, price, null); }

    /** currency: economia escolhida ("core:moeda" | "vault"); null = a padrão. */
    public void sell(Player p, Plot plot, double price, String currency) {
        if (!manages(p, plot) || !perm(p, "coreplots.vender")) return;
        if (price <= 0) {
            msg().send(p, "preco-invalido");
            return;
        }
        if (plot.merged() != 0) {
            msg().send(p, "separe-antes");
            return;
        }
        String cur = currency == null || currency.isEmpty() ? pl.economy().padrao() : currency;
        if (!cur.isEmpty() && !pl.economy().disponivel(cur)) {
            msg().send(p, "moeda-indisponivel");
            return;
        }
        plot.setSale(price);
        plot.setSaleCurrency(cur);
        mgr().dirty(plot);
        msg().send(p, "a-venda", "id", plot.id(), "preco", pl.economy().fmt(price, cur));
    }

    public void cancelSale(Player p, Plot plot) {
        if (!manages(p, plot) || !perm(p, "coreplots.vender")) return;
        plot.setSale(-1);
        plot.setSaleCurrency(null);
        mgr().dirty(plot);
        msg().send(p, "venda-cancelada", "id", plot.id());
    }

    public void buy(Player p, Plot plot) {
        if (!perm(p, "coreplots.mercado")) return;
        if (!plot.forSale()) {
            msg().send(p, "nao-esta-a-venda");
            return;
        }
        if (plot.owner().equals(p.getUniqueId())) {
            msg().send(p, "ja-e-seu");
            return;
        }
        int lim = limit(p);
        if (mgr().ownedBy(p.getUniqueId()).size() >= lim) {
            msg().send(p, "limite", "limite", lim);
            return;
        }
        double price = plot.sale();
        final String cur = plot.saleCurrency();
        EconomyLink eco = pl.economy();
        if (cur != null && !eco.disponivel(cur)) {
            msg().send(p, "moeda-indisponivel");
            return;
        }
        if (!eco.ativa()) {
            msg().send(p, "economia-indisponivel");
            return;
        }
        if (!eco.cobrar(p, price, cur)) {
            msg().send(p, "sem-saldo", "preco", eco.fmt(price, cur));
            return;
        }
        double fee = Math.max(0, Math.min(100, pl.getConfig().getDouble("economia.taxa-venda", 0)));
        OfflinePlayer seller = Bukkit.getOfflinePlayer(plot.owner());
        pl.economy().pagar(seller, price * (1 - fee / 100.0), cur);
        Player sellerOnline = seller.getPlayer();
        if (sellerOnline != null) {
            msg().send(sellerOnline, "vendido", "id", plot.id(), "comprador", p.getName(),
                "preco", pl.economy().fmt(price * (1 - fee / 100.0), cur));
        }
        plot.setOwner(p.getUniqueId());
        plot.trusted().clear();
        plot.members().clear();
        plot.denied().clear();
        plot.setSale(-1);
        plot.setSaleCurrency(null);
        plot.setHome(null);
        mgr().dirty(plot);
        paintWall(plot);
        msg().send(p, "comprado", "id", plot.id(), "preco", pl.economy().fmt(price, cur));
    }
}
