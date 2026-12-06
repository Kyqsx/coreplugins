package br.com.coreplugins.economias;

import br.com.coreplugins.economias.util.Yml;
import java.io.File;
import java.util.List;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

public final class Messages {
   private final EconomiasProduct plugin;
   private YamlConfiguration yaml;

   public Messages(EconomiasProduct plugin) {
      this.plugin = plugin;
      this.reload();
   }

   public void reload() {
      this.yaml = Yml.load(new File(this.plugin.getDataFolder(), "messages.yml"));
   }

   public String raw(String key) {
      if (this.yaml.isList(key)) {
         List<String> lines = this.yaml.getStringList(key);
         StringBuilder sb = new StringBuilder();

         for(int i = 0; i < lines.size(); ++i) {
            if (i > 0) {
               sb.append('\n');
            }

            sb.append((String)lines.get(i));
         }

         return sb.toString();
      } else {
         String v = this.yaml.getString(key);
         return v == null ? "&c[mensagem ausente: " + key + "]" : v;
      }
   }

   public String get(String key) {
      return ChatColor.translateAlternateColorCodes('&', this.raw(key));
   }

   public void send(CommandSender to, String key, String... placeholders) {
      String text = this.raw(key);

      for(int i = 0; i + 1 < placeholders.length; i += 2) {
         text = text.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
      }

      if (!text.isEmpty()) {
         for(String line : text.split("\n")) {
            to.sendMessage(ChatColor.translateAlternateColorCodes('&', line));
         }

      }
   }
}
