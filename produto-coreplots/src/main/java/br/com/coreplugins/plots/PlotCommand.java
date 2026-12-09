package br.com.coreplugins.plots;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Biome;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import br.com.coreplugins.plots.Plot.Role;

/** /plot (aliases: plots, terreno, terrenos, coreplots, cplots). Sem argumentos abre o menu. */
public final class PlotCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = Arrays.asList(
        "menu", "adquirir", "auto", "casa", "visitar", "info", "confiar", "membro", "negar", "remover",
        "expulsar", "limpar", "abandonar", "vender", "cancelarvenda", "comprar", "bioma", "flag",
        "definircasa", "lista", "mercado", "mesclar", "separar", "borda", "parede", "admin");

    private final CorePlots pl;

    public PlotCommand(CorePlots pl) { this.pl = pl; }

    private Msg msg() { return pl.msg(); }
    private PlotActions act() { return pl.actions(); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String sub = a.length == 0 ? "menu" : pl.aliases().resolve(a[0]);
        if (!pl.dbOk()) {
            msg().send(s, "banco-indisponivel");
            return true;
        }
        if (sub.equals("admin")) {
            admin(s, Arrays.copyOfRange(a, Math.min(1, a.length), a.length));
            return true;
        }
        if (!(s instanceof Player)) {
            msg().send(s, "so-jogador");
            return true;
        }
        Player p = (Player) s;
        // não depende do loader ter ligado 'permission:' ao comando: sem coreplots.use nada do /plot funciona
        if (!act().perm(p, "coreplots.use")) return true;
        if (!pl.worldReady() && !sub.equals("menu")) {
            msg().send(p, "mundo-nao-criado");
            return true;
        }
        switch (sub) {
            case "menu":
                pl.menus().principal(p);
                break;
            case "adquirir": case "claim":
                act().claimHere(p);
                break;
            case "auto": case "novo":
                act().claimAuto(p);
                break;
            case "casa": case "home":
                act().home(p, a.length > 1 ? num(a[1]) : 0);
                break;
            case "visitar": case "visit": case "v":
                if (a.length < 2) msg().send(p, "uso-visitar");
                else act().visit(p, Bukkit.getOfflinePlayer(a[1]), a.length > 2 ? num(a[2]) : 1);
                break;
            case "info": case "i":
                if (act().perm(p, "coreplots.info")) info(p);
                break;
            case "confiar": case "trust":
                role(p, a, Role.CONFIAVEL);
                break;
            case "membro": case "add":
                role(p, a, Role.MEMBRO);
                break;
            case "negar": case "deny":
                role(p, a, Role.NEGADO);
                break;
            case "remover": case "remove":
                role(p, a, Role.VISITANTE);
                break;
            case "expulsar": case "kick":
                kick(p, a);
                break;
            case "limpar": case "clear": {
                Plot plot = here(p);
                if (plot != null) pl.menus().confirm(p, "limpar", () -> act().clear(p, plot));
                break;
            }
            case "abandonar": case "delete": {
                Plot plot = here(p);
                if (plot != null) pl.menus().confirm(p, "abandonar", () -> act().abandon(p, plot));
                break;
            }
            case "vender": case "sell": {
                Plot plot = here(p);
                if (plot == null) break;
                if (a.length < 2) pl.menus().venda(p, plot, 0);
                else {
                    String cur = null;
                    if (a.length > 2) {
                        cur = pl.economy().achar(a[2]);
                        if (cur == null) { msg().send(p, "moeda-invalida", "moedas", moedasTxt()); break; }
                    }
                    act().sell(p, plot, dbl(a[1]), cur);
                }
                break;
            }
            case "cancelarvenda": {
                Plot plot = here(p);
                if (plot != null) act().cancelSale(p, plot);
                break;
            }
            case "comprar": case "buy": {
                Plot plot = here(p);
                if (plot != null) act().buy(p, plot);
                break;
            }
            case "bioma": case "biome":
                biome(p, a);
                break;
            case "mesclar": case "merge": {
                Plot plot = here(p);
                if (plot == null) break;
                if (a.length < 2) {
                    pl.menus().mesclar(p, plot);
                } else {
                    int d = dir(a[1]);
                    if (d == 0) msg().send(p, "uso-mesclar");
                    else act().merge(p, plot, d);
                }
                break;
            }
            case "separar": case "unmerge": {
                Plot plot = here(p);
                if (plot == null) break;
                int d = a.length < 2 ? 0 : dir(a[1]);
                if (a.length >= 2 && d == 0) msg().send(p, "uso-separar");
                else act().unmerge(p, plot, d);
                break;
            }
            case "borda": case "border": {
                Plot plot = here(p);
                if (plot == null) break;
                if (a.length < 2) {
                    pl.menus().borda(p, plot);
                } else {
                    Material m = Material.matchMaterial(a[1]);
                    if (m == null || !m.isBlock()) msg().send(p, "bloco-invalido");
                    else act().setWall(p, plot, m);
                }
                break;
            }
            case "parede": case "wall": {
                Plot plot = here(p);
                if (plot == null) break;
                if (a.length < 2) {
                    pl.menus().parede(p, plot);
                } else if (a[1].equalsIgnoreCase("padrao") || a[1].equalsIgnoreCase("padrão") || a[1].equalsIgnoreCase("reset")) {
                    act().setParede(p, plot, null);
                } else {
                    Material m = Material.matchMaterial(a[1]);
                    if (m == null) msg().send(p, "bloco-invalido");
                    else act().setParede(p, plot, m);
                }
                break;
            }
            case "flag":
                flag(p, a);
                break;
            case "definircasa": case "sethome":
                act().setHome(p);
                break;
            case "lista": case "meus":
                pl.menus().meus(p, 0);
                break;
            case "mercado":
                if (act().perm(p, "coreplots.mercado")) pl.menus().mercado(p, 0);
                break;
            default:
                msg().send(p, "uso");
        }
        return true;
    }

    /** norte/sul/leste/oeste (e atalhos) -> bit da direção; 0 se não reconhecer. */
    private static int dir(String s) {
        switch (s.toLowerCase(Locale.ROOT)) {
            case "norte": case "n": case "north": return Plot.N;
            case "leste": case "l": case "e": case "east": return Plot.E;
            case "sul": case "s": case "south": return Plot.S;
            case "oeste": case "o": case "w": case "west": return Plot.W;
            default: return 0;
        }
    }

    private static int num(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
    }

    private String moedasTxt() {
        List<String> l = new java.util.ArrayList<String>();
        for (String o : pl.economy().opcoes()) l.add(pl.economy().rotulo(o));
        return String.join(", ", l);
    }

    private static double dbl(String s) {
        try { return Double.parseDouble(s.replace(",", ".")); } catch (NumberFormatException e) { return -1; }
    }

    /** Terreno com dono em que o jogador está. */
    private Plot here(Player p) {
        if (!act().inWorld(p)) return null;
        Plot plot = act().plotAt(p.getLocation());
        if (plot == null) msg().send(p, "terreno-sem-dono");
        return plot;
    }

    private void role(Player p, String[] a, Role r) {
        if (a.length < 2) {
            msg().send(p, "uso-jogador");
            return;
        }
        Plot plot = here(p);
        if (plot != null) act().setRole(p, plot, Bukkit.getOfflinePlayer(a[1]), r);
    }

    private void kick(Player p, String[] a) {
        if (a.length < 2) {
            msg().send(p, "uso-jogador");
            return;
        }
        Plot plot = here(p);
        if (plot == null) return;
        Player t = Bukkit.getPlayerExact(a[1]);
        if (t == null) msg().send(p, "jogador-offline", "jogador", a[1]);
        else act().kick(p, plot, t);
    }

    private void biome(Player p, String[] a) {
        if (a.length < 2) {
            msg().send(p, "uso-bioma");
            return;
        }
        Plot plot = here(p);
        if (plot == null) return;
        try {
            act().setBiome(p, plot, Biome.valueOf(a[1].toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            msg().send(p, "bioma-invalido");
        }
    }

    private void flag(Player p, String[] a) {
        Plot plot = here(p);
        if (plot == null) return;
        if (a.length < 3 || !Arrays.asList(PlotManager.FLAGS).contains(a[1].toLowerCase(Locale.ROOT))) {
            msg().send(p, "uso-flag", "flags", String.join(", ", PlotManager.FLAGS));
            return;
        }
        boolean on = a[2].equalsIgnoreCase("on") || a[2].equalsIgnoreCase("true") || a[2].equalsIgnoreCase("ligar");
        act().setFlag(p, plot, a[1].toLowerCase(Locale.ROOT), on);
    }

    private void info(Player p) {
        Plot plot = here(p);
        if (plot == null) return;
        msg().send(p, "info",
            "id", plot.id(),
            "dono", act().name(plot.owner()),
            "desde", new SimpleDateFormat("dd/MM/yyyy").format(new Date(plot.since())),
            "confiaveis", names(plot.trusted()),
            "membros", names(plot.members()),
            "negados", names(plot.denied()),
            "venda", plot.forSale() ? pl.economy().fmt(plot.sale(), plot.saleCurrency()) : msg().get("nao"));
    }

    private String names(java.util.Set<UUID> set) {
        if (set.isEmpty()) return "-";
        List<String> l = new ArrayList<String>();
        for (UUID u : set) l.add(act().name(u));
        return String.join(", ", l);
    }

    // ------------------------------------------------------------------ admin

    private void admin(CommandSender s, String[] a) {
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("flag")) sub = "flags"; // /plot admin flag e /plot admin flags usam o mesmo nó
        if (sub.equals("perms")) sub = "permissoes"; // o alias precisa virar o nó real, senão cai em coreplots.admin.perms
        String node = "coreplots.admin" + (sub.isEmpty() ? "" : "." + sub);
        if (!s.hasPermission(node)) {
            msg().send(s, "sem-permissao", "permissao", node);
            return;
        }
        switch (sub) {
            case "reload":
                pl.reloadAll();
                msg().send(s, "recarregado");
                break;
            case "economia":
                if (a.length > 1 && a[1].equalsIgnoreCase("debug")) {
                    pl.economy().refresh();
                    List<String> lines = new java.util.ArrayList<String>(pl.economy().diagnostico());
                    lines.addAll(pl.economy().core().debug());
                    for (String line : lines) pl.getLogger().info("[economia] " + line);
                    s.sendMessage("fonte: " + pl.economy().fonte() + " | moeda: " + pl.economy().moeda()
                        + " | " + lines.size() + " linha(s) de diagnóstico no console (corePlots).");
                    for (int i = 0; i < Math.min(15, lines.size()); i++) s.sendMessage(lines.get(i));
                } else if (s instanceof Player) {
                    pl.menus().admin((Player) s);
                } else {
                    pl.economy().refresh();
                    s.sendMessage("fonte: " + pl.economy().fonte() + " | moeda: " + pl.economy().moeda()
                        + " | moedas: " + pl.economy().moedas());
                }
                break;
            case "permissoes": case "perms":
                for (String n : pl.perms().nodes()) {
                    boolean reg = Bukkit.getPluginManager().getPermission(n) != null;
                    s.sendMessage((s.hasPermission(n) ? "§a✔ " : "§c✘ ") + "§f" + n + (reg ? "" : " §8(não registrada)"));
                }
                break;
            case "flags": {
                if (a.length < 3) {
                    if (s instanceof Player) pl.menus().flagsMundo((Player) s);
                    else msg().send(s, "uso-admin-flag", "flags", String.join(", ", PlotManager.FLAGS));
                    break;
                }
                String f = a[1].toLowerCase(Locale.ROOT);
                if (!Arrays.asList(PlotManager.FLAGS).contains(f)) {
                    msg().send(s, "uso-admin-flag", "flags", String.join(", ", PlotManager.FLAGS));
                    break;
                }
                String v = a[2].toLowerCase(Locale.ROOT);
                Boolean val;
                if (v.equals("on") || v.equals("true") || v.equals("ligar")) val = Boolean.TRUE;
                else if (v.equals("off") || v.equals("false") || v.equals("desligar")) val = Boolean.FALSE;
                else if (v.equals("livre") || v.equals("free") || v.equals("auto")) val = null;
                else {
                    msg().send(s, "uso-admin-flag", "flags", String.join(", ", PlotManager.FLAGS));
                    break;
                }
                act().setWorldFlag(s, f, val);
                break;
            }
            case "criarmundo":
                if (s instanceof Player) pl.menus().mundos((Player) s);
                else msg().send(s, "so-jogador");
                break;
            case "definirdono": case "remover": case "ir": {
                if (!(s instanceof Player)) {
                    msg().send(s, "so-jogador");
                    return;
                }
                Player p = (Player) s;
                if (sub.equals("remover")) {
                    act().adminRemove(p);
                } else if (sub.equals("definirdono")) {
                    if (a.length < 2) msg().send(p, "uso-jogador");
                    else act().adminSetOwner(p, Bukkit.getOfflinePlayer(a[1]));
                } else if (!pl.worldReady()) {
                    msg().send(p, "mundo-nao-criado");
                } else if (a.length < 3) {
                    msg().send(p, "uso-ir");
                } else {
                    PlotId id = new PlotId(num(a[1]), num(a[2]));
                    Plot plot = pl.plots().get(id);
                    Location l;
                    if (plot != null) {
                        l = act().spot(plot);
                    } else {
                        PlotGrid g = pl.grid();
                        l = new Location(pl.world(), g.centerX(id.x()) + 0.5, pl.spec().roadY + 1, g.minZ(id.z()) - 1.5);
                    }
                    p.teleport(l);
                }
                break;
            }
            default:
                msg().send(s, "uso-admin");
        }
    }

    // ------------------------------------------------------------------ tab

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
        List<String> out = new ArrayList<String>();
        String cur = a[a.length - 1].toLowerCase(Locale.ROOT);
        if (a.length == 1) {
            for (String x : SUBS) if (x.startsWith(cur) && (!x.equals("admin") || s.hasPermission("coreplots.admin"))) out.add(x);
        } else if (a.length == 2) {
            String sub = pl.aliases().resolve(a[0]);
            if (Arrays.asList("visitar", "confiar", "membro", "negar", "remover", "expulsar").contains(sub)) {
                for (Player o : Bukkit.getOnlinePlayers()) if (o.getName().toLowerCase(Locale.ROOT).startsWith(cur)) out.add(o.getName());
            } else if (sub.equals("flag")) {
                for (String f : PlotManager.FLAGS) if (f.startsWith(cur)) out.add(f);
            } else if (sub.equals("mesclar") || sub.equals("separar")) {
                for (String d : Plot.DIR_NAMES) if (d.startsWith(cur)) out.add(d);
            } else if (sub.equals("admin") && s.hasPermission("coreplots.admin")) {
                for (String x : new String[] {"reload", "economia", "flags", "criarmundo", "definirdono", "remover", "ir", "permissoes"}) if (x.startsWith(cur)) out.add(x);
            }
        } else if (a.length == 3 && pl.aliases().resolve(a[0]).equals("flag")) {
            for (String x : new String[] {"on", "off"}) if (x.startsWith(cur)) out.add(x);
        } else if (a.length == 3 && pl.aliases().resolve(a[0]).equals("admin") && a[1].equalsIgnoreCase("economia")) {
            if ("debug".startsWith(cur)) out.add("debug");
        } else if (a.length == 3 && pl.aliases().resolve(a[0]).equals("admin") && (a[1].equalsIgnoreCase("flags") || a[1].equalsIgnoreCase("flag"))
            && s.hasPermission("coreplots.admin.flags")) {
            for (String f : PlotManager.FLAGS) if (f.startsWith(cur)) out.add(f);
        } else if (a.length == 4 && pl.aliases().resolve(a[0]).equals("admin") && (a[1].equalsIgnoreCase("flags") || a[1].equalsIgnoreCase("flag"))
            && s.hasPermission("coreplots.admin.flags")) {
            for (String x : new String[] {"on", "off", "livre"}) if (x.startsWith(cur)) out.add(x);
        }
        return out;
    }
}
