package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Lê o recompensas.yml (onde as recompensas são criadas) e entrega as que a mina sorteia ao quebrar um bloco.
 * No arquivo da mina só ficam o nome da recompensa e a chance.
 */
final class Recompensas {

    private final MinasProduct plugin;
    private volatile Map<String, Recompensa> mapa = new LinkedHashMap<String, Recompensa>();

    Recompensas(MinasProduct plugin) {
        this.plugin = plugin;
    }

    void carregar() {
        Map<String, Recompensa> novo = new LinkedHashMap<String, Recompensa>();
        File arquivo = new File(plugin.getDataFolder(), "recompensas.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(arquivo);
        ConfigurationSection raiz = y.getConfigurationSection("Recompensas");
        if (raiz == null) {
            plugin.getLogger().warning("recompensas.yml: falta a seção 'Recompensas:' (formato do yMinas).");
        }
        for (String chave : raiz == null ? new ArrayList<String>() : new ArrayList<String>(raiz.getKeys(false))) {
            ConfigurationSection c = raiz.getConfigurationSection(chave);
            if (c == null) {
                continue;
            }
            String[] erro = new String[1];
            Recompensa r = Recompensa.ler(chave, c, erro);
            if (r == null) {
                plugin.getLogger().warning("recompensas.yml: '" + chave + "' ignorada: " + erro[0]);
            } else {
                novo.put(chave.toLowerCase(Locale.ROOT), r);
            }
        }
        mapa = novo;
        plugin.getLogger().info(novo.size() + " recompensa(s) carregada(s).");
    }

    Recompensa get(String nome) {
        return nome == null ? null : mapa.get(nome.toLowerCase(Locale.ROOT));
    }

    List<Recompensa> todas() {
        return new ArrayList<Recompensa>(mapa.values());
    }

    /** Sorteia as recompensas da mina (cada uma com a sua chance, em %) e entrega as sorteadas. */
    void rolar(Player p, Mina mina) {
        if (mina.recompensas.isEmpty()) {
            return;
        }
        for (Mina.Rec ref : mina.recompensas) {
            if (ThreadLocalRandom.current().nextDouble() * 100D >= ref.chance) {
                continue;
            }
            Recompensa r = get(ref.nome);
            if (r != null) {
                entregar(p, mina, r);
            }
        }
    }

    void entregar(Player p, Mina mina, Recompensa r) {
        if (r.comandoUsar) {
            // {amount}: por enquanto cada recompensa vale uma unidade (PlaceholderAmount); a soma da quantidade
            // acumulada (MultiplyPlaceholder) só passa a valer quando existir o armazém de recompensas.
            String quantia = String.valueOf(r.placeholderAmount);
            for (String cmd : r.comandos) {
                String linha = trocar(cmd, p, mina, r).replace("{amount}", quantia);
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), linha.startsWith("/") ? linha.substring(1) : linha);
            }
        } else {
            dar(p, r.item.montar());
        }
        mensagens(p, mina, r);
    }

    private String trocar(String s, Player p, Mina mina, Recompensa r) {
        return s.replace("{player}", p.getName()).replace("{mina}", mina.nome).replace("{recompensa}", r.nome);
    }

    /** Title, Actionbar e linhas de chat; qualquer uma pode ficar vazia. */
    private void mensagens(Player p, Mina mina, Recompensa r) {
        if (!r.title.isEmpty()) {
            Aviso.titulo(p, Compat.cor(trocar(r.title, p, mina, r)));
        }
        if (!r.actionbar.isEmpty()) {
            Aviso.actionbar(p, Compat.cor(trocar(r.actionbar, p, mina, r)));
        }
        for (String linha : r.chat) {
            p.sendMessage(Compat.cor(trocar(linha, p, mina, r)));
        }
    }

    private void dar(Player p, ItemStack item) {
        for (ItemStack sobra : p.getInventory().addItem(item).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), sobra);
        }
    }
}
