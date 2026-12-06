package br.com.coreplugins.minas;

import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Lê um .yml de textos (messages.yml ou menus.yml), com o do jar como padrão para chaves apagadas. */
final class Mensagens {

    private final MinasProduct plugin;
    private final String arquivoNome;
    private YamlConfiguration cfg;

    Mensagens(MinasProduct plugin) {
        this(plugin, "messages.yml");
    }

    Mensagens(MinasProduct plugin, String arquivoNome) {
        this.plugin = plugin;
        this.arquivoNome = arquivoNome;
        carregar();
    }

    void carregar() {
        File arquivo = new File(plugin.getDataFolder(), arquivoNome);
        cfg = YamlConfiguration.loadConfiguration(arquivo);
        InputStream in = plugin.getResource(arquivoNome);
        if (in != null) {
            cfg.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
        }
    }

    private static String substituir(String s, String... pares) {
        for (int i = 0; i + 1 < pares.length; i += 2) {
            s = s.replace(pares[i], pares[i + 1]);
        }
        return s;
    }

    /** Texto colorido, sem prefixo. */
    String texto(String chave, String... pares) {
        String s = cfg.getString(chave);
        if (s == null) {
            s = chave;
        }
        return Compat.cor(substituir(s, pares));
    }

    int inteiro(String chave, int padrao) {
        return cfg.getInt(chave, padrao);
    }

    double decimal(String chave, double padrao) {
        return cfg.getDouble(chave, padrao);
    }

    boolean booleano(String chave, boolean padrao) {
        return cfg.getBoolean(chave, padrao);
    }

    /** Texto como está no arquivo (sem cor nem substituição), ou o padrão. */
    String bruto(String chave, String padrao) {
        return cfg.getString(chave, padrao);
    }

    /** Nomes das chaves filhas de uma seção (vazio se não existe). */
    java.util.Set<String> chaves(String caminho) {
        org.bukkit.configuration.ConfigurationSection s = cfg.getConfigurationSection(caminho);
        if (s == null) {
            return new java.util.LinkedHashSet<String>();
        }
        return s.getKeys(false);
    }

    List<String> lista(String chave, String... pares) {
        List<String> saida = new ArrayList<String>();
        for (String s : cfg.getStringList(chave)) {
            saida.add(Compat.cor(substituir(s, pares)));
        }
        return saida;
    }

    void enviar(CommandSender destino, String chave, String... pares) {
        destino.sendMessage(Compat.cor(cfg.getString("prefixo", "")) + texto(chave, pares));
    }
}
