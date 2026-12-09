package br.com.coreplugins.plots;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Aliases configuráveis (config.yml, seção "aliases"):
 * - comandos: outros nomes para /plot (ex.: /p), registrados em tempo de execução;
 * - subcomandos: atalhos para os subcomandos (ex.: /plot a = /plot auto).
 * Se a seção não existir no config.yml, valem os padrões abaixo.
 */
public final class Aliases {
    static final List<String> COMANDOS_PADRAO = Arrays.asList("plots", "terreno", "terrenos", "coreplots", "cplots", "p");

    static final Map<String, List<String>> SUB_PADRAO = new LinkedHashMap<String, List<String>>();
    static {
        SUB_PADRAO.put("menu", Arrays.asList("m"));
        SUB_PADRAO.put("adquirir", Arrays.asList("claim", "adq"));
        SUB_PADRAO.put("auto", Arrays.asList("a", "novo"));
        SUB_PADRAO.put("casa", Arrays.asList("h", "home"));
        SUB_PADRAO.put("visitar", Arrays.asList("v", "visit"));
        SUB_PADRAO.put("info", Arrays.asList("i"));
        SUB_PADRAO.put("confiar", Arrays.asList("trust"));
        SUB_PADRAO.put("membro", Arrays.asList("add"));
        SUB_PADRAO.put("negar", Arrays.asList("deny"));
        SUB_PADRAO.put("remover", Arrays.asList("remove"));
        SUB_PADRAO.put("expulsar", Arrays.asList("kick"));
        SUB_PADRAO.put("limpar", Arrays.asList("clear"));
        SUB_PADRAO.put("abandonar", Arrays.asList("delete"));
        SUB_PADRAO.put("vender", Arrays.asList("sell"));
        SUB_PADRAO.put("cancelarvenda", Arrays.<String>asList());
        SUB_PADRAO.put("comprar", Arrays.asList("buy"));
        SUB_PADRAO.put("bioma", Arrays.asList("biome"));
        SUB_PADRAO.put("flag", Arrays.<String>asList());
        SUB_PADRAO.put("definircasa", Arrays.asList("sethome"));
        SUB_PADRAO.put("lista", Arrays.asList("meus", "l"));
        SUB_PADRAO.put("mercado", Arrays.<String>asList());
        SUB_PADRAO.put("mesclar", Arrays.asList("merge"));
        SUB_PADRAO.put("separar", Arrays.asList("unmerge"));
        SUB_PADRAO.put("borda", Arrays.asList("border"));
        SUB_PADRAO.put("parede", Arrays.asList("wall"));
        SUB_PADRAO.put("admin", Arrays.<String>asList());
    }

    private final CorePlots pl;
    private final Map<String, String> sub = new HashMap<String, String>();
    private final List<AliasCommand> cmds = new ArrayList<AliasCommand>();

    Aliases(CorePlots pl) { this.pl = pl; }

    /** Lê o config.yml: monta o mapa alias -> subcomando. Os nomes originais sempre valem e nunca são sobrescritos. */
    void load() {
        sub.clear();
        ConfigurationSection cfg = pl.getConfig().getConfigurationSection("aliases.subcomandos");
        for (String canon : SUB_PADRAO.keySet()) {
            List<String> list = cfg != null && cfg.isList(canon) ? cfg.getStringList(canon) : SUB_PADRAO.get(canon);
            for (String a : list) {
                String k = a.trim().toLowerCase(Locale.ROOT);
                if (k.isEmpty() || SUB_PADRAO.containsKey(k)) continue;
                if (sub.containsKey(k) && !sub.get(k).equals(canon)) {
                    pl.getLogger().warning("aliases.subcomandos: '" + k + "' já aponta para '" + sub.get(k) + "'; ignorado em '" + canon + "'.");
                    continue;
                }
                sub.put(k, canon);
            }
        }
    }

    /** Alias de subcomando -> nome original (ou o próprio texto, em minúsculas, se não houver alias). */
    public String resolve(String s) {
        String k = s.toLowerCase(Locale.ROOT);
        String c = sub.get(k);
        return c == null ? k : c;
    }

    // ------------------------------------------------------------ aliases do comando /plot

    void registerCommands(PlotCommand exec) {
        unregisterCommands();
        CommandMap map = commandMap();
        if (map == null) {
            pl.getLogger().severe("CommandMap não encontrado: os aliases de /plot não foram registrados.");
            return;
        }
        List<String> names = pl.getConfig().isList("aliases.comandos")
            ? pl.getConfig().getStringList("aliases.comandos") : COMANDOS_PADRAO;
        for (String n : names) {
            String name = n.trim().toLowerCase(Locale.ROOT);
            if (name.startsWith("/")) name = name.substring(1);
            if (name.isEmpty() || name.equals("plot") || name.indexOf(' ') >= 0) continue;
            AliasCommand cmd = new AliasCommand(name, exec);
            boolean ok = map.register("coreplots", cmd);
            if (!ok) {
                pl.getLogger().warning("O comando /" + name + " já pertence a outro plugin: use /coreplots:" + name
                    + " ou troque o alias em aliases.comandos do config.yml.");
            }
            cmds.add(cmd);
        }
        sync();
    }

    void unregisterCommands() {
        if (cmds.isEmpty()) return;
        CommandMap map = commandMap();
        if (map != null) {
            try {
                Field f = SimpleCommandMap.class.getDeclaredField("knownCommands");
                f.setAccessible(true);
                Map<?, ?> known = (Map<?, ?>) f.get(map);
                for (Iterator<? extends Map.Entry<?, ?>> it = known.entrySet().iterator(); it.hasNext(); ) {
                    Object v = it.next().getValue();
                    if (v instanceof AliasCommand && cmds.contains(v)) it.remove();
                }
            } catch (Throwable t) {
                pl.getLogger().warning("Não foi possível remover os aliases de /plot: " + t.getMessage());
            }
            for (AliasCommand c : cmds) c.unregister(map);
        }
        cmds.clear();
        sync();
    }

    /** Atualiza a lista de comandos que os clientes recebem (Paper/Spigot modernos); ignora se não existir. */
    private void sync() {
        try {
            Object server = Bukkit.getServer();
            server.getClass().getMethod("syncCommands").invoke(server);
        } catch (Throwable ignored) {
            // versão sem syncCommands: o comando funciona do mesmo jeito
        }
    }

    private CommandMap commandMap() {
        Object server = Bukkit.getServer();
        try {
            return (CommandMap) server.getClass().getMethod("getCommandMap").invoke(server);
        } catch (Exception e) {
            try {
                Field f = server.getClass().getDeclaredField("commandMap");
                f.setAccessible(true);
                return (CommandMap) f.get(server);
            } catch (Exception e2) {
                return null;
            }
        }
    }

    /** Um alias de /plot: repassa tudo ao mesmo executor. */
    private static final class AliasCommand extends Command {
        private final PlotCommand exec;

        AliasCommand(String name, PlotCommand exec) {
            super(name, "Terrenos (alias de /plot)", "/" + name, new ArrayList<String>());
            this.exec = exec;
        }

        @Override
        public boolean execute(CommandSender s, String label, String[] args) {
            return exec.onCommand(s, this, label, args);
        }

        @Override
        public List<String> tabComplete(CommandSender s, String alias, String[] args) {
            List<String> r = exec.onTabComplete(s, this, alias, args);
            return r == null ? new ArrayList<String>() : r;
        }
    }
}
