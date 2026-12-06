package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /minaadmin: abre o menu de configuração (modo MINA). Toda a configuração das minas é feita por menu;
 * os únicos subcomandos são {@code reload} e {@code economias}. {@code /minaadmin <mina>} abre direto o menu da mina.
 */
final class ComandoAdmin implements CommandExecutor, TabCompleter {

    private final MinasProduct plugin;

    ComandoAdmin(MinasProduct plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        Mensagens ms = plugin.mensagens();
        if (!s.hasPermission("coreminas.admin")) {
            ms.enviar(s, "sem-permissao");
            return true;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("reload")) {
            plugin.reloadConfig();
            ms.carregar();
            plugin.menus().carregar();
            plugin.recompensas().carregar();
            plugin.picaretas().recarregar();
            if (plugin.modo() == Modo.MINA) {
                plugin.minas().carregar();
            }
            ms.enviar(s, "recarregado");
            return true;
        }
        if (a.length > 0 && a[0].equalsIgnoreCase("economias")) {
            plugin.economias().rescan();
            String resumo = plugin.economias().resumoAtual();
            if (resumo.isEmpty()) {
                ms.enviar(s, "economias-nenhuma");
            } else {
                ms.enviar(s, "economias-detectadas", "{lista}", resumo);
            }
            return true;
        }
        if (plugin.modo() != Modo.MINA) {
            ms.enviar(s, "admin-so-na-mina");
            return true;
        }
        if (!(s instanceof Player)) {
            ms.enviar(s, "somente-jogador");
            return true;
        }
        Player p = (Player) s;
        if (a.length == 0) {
            plugin.menuAdmin().abrir(p);
            return true;
        }
        if (a[0].equalsIgnoreCase("picareta")) {
            Player alvo = p;
            if (a.length > 1) {
                alvo = Bukkit.getPlayerExact(a[1]);
                if (alvo == null) {
                    ms.enviar(s, "jogador-offline", "{jogador}", a[1]);
                    return true;
                }
            }
            plugin.picaretas().entregar(alvo);
            ms.enviar(s, "picareta-dada", "{jogador}", alvo.getName());
            return true;
        }
        if (a[0].equalsIgnoreCase("pos1") || a[0].equalsIgnoreCase("pos2")) {
            // Alternativa ao machado: usa o bloco em que o admin está (como o //pos1 do WorldEdit).
            String nome = a.length > 1 ? a[1] : plugin.machado().armada(p);
            if (nome == null) {
                ms.enviar(s, "posicao-sem-mina");
                return true;
            }
            plugin.machado().definir(p, nome, a[0].equalsIgnoreCase("pos1"), p.getLocation());
            return true;
        }
        Mina m = plugin.minas().get(a[0]);
        if (m == null) {
            ms.enviar(s, "mina-nao-existe", "{mina}", a[0]);
            return true;
        }
        plugin.menuAdmin().abrirDaMina(p, m.nome);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> saida = new ArrayList<String>();
        if (!s.hasPermission("coreminas.admin") || a.length != 1) {
            return saida;
        }
        String inicio = a[0].toLowerCase(Locale.ROOT);
        for (String o : new String[]{"reload", "economias", "pos1", "pos2", "picareta"}) {
            if (o.startsWith(inicio)) {
                saida.add(o);
            }
        }
        if (plugin.modo() == Modo.MINA) {
            for (Mina m : plugin.minas().todas()) {
                if (m.nome.toLowerCase(Locale.ROOT).startsWith(inicio)) {
                    saida.add(m.nome);
                }
            }
        }
        return saida;
    }
}
