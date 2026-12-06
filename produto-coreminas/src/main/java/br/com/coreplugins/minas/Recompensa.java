package br.com.coreplugins.minas;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Uma recompensa do recompensas.yml, no formato do yMinas: Preview (ícone nos menus), Item (o que é dado),
 * Mensagens (Title, Actionbar, Chat) e Command (Use, PlaceholderAmount, MultiplyPlaceholder, List).
 * Com Command.Use ligado só os comandos rodam; o Item só é dado com Command.Use desligado.
 */
final class Recompensa {

    final String nome;
    ItemDef preview;
    ItemDef item;

    String title = "";
    String actionbar = "";
    final List<String> chat = new ArrayList<String>();

    boolean comandoUsar;
    int placeholderAmount = 1;
    boolean multiplicar = true;
    final List<String> comandos = new ArrayList<String>();

    private Recompensa(String nome) {
        this.nome = nome;
    }

    /** Lê uma seção (Reco1, Reco2...) de "Recompensas". Devolve null (e a razão em erro[0]) se for inválida. */
    static Recompensa ler(String nome, ConfigurationSection c, String[] erro) {
        Recompensa r = new Recompensa(nome);

        ConfigurationSection cmd = c.getConfigurationSection("Command");
        if (cmd != null) {
            r.comandoUsar = cmd.getBoolean("Use", false);
            r.placeholderAmount = Math.max(1, cmd.getInt("PlaceholderAmount", 1));
            r.multiplicar = cmd.getBoolean("MultiplyPlaceholder", true);
            for (String linha : cmd.getStringList("List")) {
                if (linha != null && !linha.trim().isEmpty()) {
                    r.comandos.add(linha.trim());
                }
            }
        }
        if (r.comandoUsar && r.comandos.isEmpty()) {
            erro[0] = "Command.Use está true mas Command.List está vazio";
            return null;
        }

        String[] e = new String[1];
        r.item = ItemDef.ler(c.getConfigurationSection("Item"), e);
        if (!r.comandoUsar && r.item == null) {
            erro[0] = "Command.Use está false e o bloco Item é inválido: " + e[0];
            return null;
        }
        r.preview = ItemDef.ler(c.getConfigurationSection("Preview"), e);
        if (r.preview == null) {
            r.preview = r.item != null ? r.item : ItemDef.padrao();
        }

        ConfigurationSection m = c.getConfigurationSection("Mensagens");
        if (m != null) {
            r.title = m.getString("Title", "");
            r.actionbar = m.getString("Actionbar", "");
            if (m.isList("Chat")) {
                for (String linha : m.getStringList("Chat")) {
                    if (linha != null && !linha.isEmpty()) {
                        r.chat.add(linha);
                    }
                }
            } else if (m.isString("Chat") && !m.getString("Chat").isEmpty()) {
                r.chat.add(m.getString("Chat"));
            }
        }
        return r;
    }

    /** COMANDO se Command.Use está ligado, senão ITEM (só para mostrar nos menus de admin). */
    String tipoNome() {
        return comandoUsar ? "COMANDO" : "ITEM";
    }

    /** Ícone para os menus: o Preview. */
    ItemStack icone() {
        return preview.montar();
    }
}
