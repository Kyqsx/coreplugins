package br.com.coreplugins.plots;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

/** Mensagens do messages.yml. Sem prefixo de nome no chat. */
public final class Msg {
    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");

    private final CorePlots pl;
    private YamlConfiguration cfg;

    public Msg(CorePlots pl) {
        this.pl = pl;
        reload();
    }

    public void reload() {
        cfg = YamlConfiguration.loadConfiguration(new File(pl.getDataFolder(), "messages.yml"));
        InputStream in = pl.getResource("messages.yml");
        if (in != null) {
            cfg.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
        }
    }

    public static String color(String s) {
        if (s == null) return "";
        Matcher m = HEX.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            StringBuilder r = new StringBuilder("&x");
            for (char c : m.group(1).toCharArray()) r.append('&').append(c);
            m.appendReplacement(sb, Matcher.quoteReplacement(r.toString()));
        }
        m.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }

    /** Texto cru (com placeholders trocados e cores aplicadas). kv = chave1, valor1, chave2, valor2... */
    public String get(String key, Object... kv) {
        String s = cfg.getString(key);
        if (s == null) s = key;
        return color(fill(s, kv));
    }

    public static String fill(String s, Object... kv) {
        for (int i = 0; i + 1 < kv.length; i += 2) {
            s = s.replace("{" + kv[i] + "}", String.valueOf(kv[i + 1]));
        }
        return s;
    }

    public void send(CommandSender to, String key, Object... kv) {
        if (to == null) return;
        String s = get(key, kv);
        if (s.isEmpty()) return;
        for (String line : s.split("\n")) to.sendMessage(line);
    }
}
