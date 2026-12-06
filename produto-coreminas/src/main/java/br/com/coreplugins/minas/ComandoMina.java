package br.com.coreplugins.minas;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** /mina - igual nos dois modos: menu, ir, sair e lista. */
final class ComandoMina implements CommandExecutor, TabCompleter {

    private final MinasProduct plugin;

    ComandoMina(MinasProduct plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        Mensagens ms = plugin.mensagens();
        if (a.length > 0 && a[0].equalsIgnoreCase("lista")) {
            ms.enviar(s, "lista-titulo");
            for (Catalogo.Entrada e : plugin.catalogo().lista()) {
                String status;
                if (!plugin.catalogo().online(e)) {
                    status = ms.texto("status-offline");
                } else if (e.manutencao) {
                    status = ms.texto("status-manutencao");
                } else {
                    status = ms.texto("status-online");
                }
                s.sendMessage(ms.texto("lista-item", "{mina}", e.nome, "{status}", status));
            }
            return true;
        }
        if (!(s instanceof Player)) {
            ms.enviar(s, "somente-jogador");
            return true;
        }
        Player p = (Player) s;
        if (a.length == 0) {
            plugin.menu().abrir(p);
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("sair")) {
            if (plugin.modo() != Modo.MINA) {
                ms.enviar(p, "sair-so-na-mina");
                return true;
            }
            String saida = plugin.getConfig().getString("saida", "");
            if (saida == null || saida.trim().isEmpty()) {
                ms.enviar(p, "sair-sem-destino");
                return true;
            }
            ms.enviar(p, "saindo");
            ProxyUtil.conectar(plugin, p, saida.trim());
            return true;
        }
        if (sub.equals("ir")) {
            if (a.length < 2) {
                ms.enviar(p, "uso", "{uso}", "/" + label + " ir <mina>");
                return true;
            }
            plugin.catalogo().ir(p, a[1]);
            return true;
        }
        // /mina <nome> funciona como atalho
        plugin.catalogo().ir(p, a[0]);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> saida = new ArrayList<String>();
        if (a.length == 1) {
            for (String o : Arrays.asList("ir", "sair", "lista")) {
                if (o.startsWith(a[0].toLowerCase(Locale.ROOT))) {
                    saida.add(o);
                }
            }
        } else if (a.length == 2 && a[0].equalsIgnoreCase("ir")) {
            for (Catalogo.Entrada e : plugin.catalogo().lista()) {
                if (e.nome.toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT))) {
                    saida.add(e.nome);
                }
            }
        }
        return saida;
    }
}
