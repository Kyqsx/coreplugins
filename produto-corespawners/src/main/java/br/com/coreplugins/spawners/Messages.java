package br.com.coreplugins.spawners;

import br.com.coreplugins.spawners.util.Text;
import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

public final class Messages {
   private final SpawnersProduct plugin;
   private YamlConfiguration cfg;
   private YamlConfiguration defaults;

   public Messages(SpawnersProduct plugin) {
      this.plugin = plugin;
      this.reload();
   }

   public void reload() {
      this.cfg = YamlConfiguration.loadConfiguration(new File(this.plugin.getDataFolder(), "messages.yml"));
      this.defaults = Defaults.load(this.plugin, "messages.yml");
      if (this.defaults != null) {
         this.cfg.setDefaults(this.defaults);
      }

   }

   public String raw(String key) {
      String s = this.cfg.getString(key);
      return s == null ? "&c[mensagem ausente: " + key + "]" : s;
   }

   public String text(String key, Map vars) {
      return Text.render(this.raw(key), vars);
   }

   public String text(String key) {
      return this.text(key, Collections.emptyMap());
   }

   public void send(CommandSender to, String key, Map vars) {
      if (to != null) {
         List<String> lines = this.cfg.isList(key) ? this.cfg.getStringList(key) : null;
         if (lines == null) {
            String s = this.text(key, vars);

            for(String line : s.split("\n")) {
               if (!line.trim().isEmpty()) {
                  to.sendMessage(line);
               }
            }

         } else {
            for(String l : lines) {
               to.sendMessage(Text.render(l, vars));
            }

         }
      }
   }

   public void send(CommandSender to, String key) {
      this.send(to, key, Collections.emptyMap());
   }

   public String on(boolean value) {
      return this.text(value ? "words.on" : "words.off");
   }
}
