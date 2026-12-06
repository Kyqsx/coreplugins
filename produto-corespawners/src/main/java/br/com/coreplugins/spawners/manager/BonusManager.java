package br.com.coreplugins.spawners.manager;

import br.com.coreplugins.spawners.SpawnersProduct;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

public final class BonusManager {
   private final SpawnersProduct plugin;
   private final List<Group> groups = new ArrayList();
   private final NavigableMap<Integer, Double> chunkTable = new TreeMap();
   private boolean chunkEnabled;
   private boolean accumulate;

   public BonusManager(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public void load() {
      this.groups.clear();
      this.chunkTable.clear();
      YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new File(this.plugin.getDataFolder(), "bonus.yml"));
      ConfigurationSection s = cfg.getConfigurationSection("bonus");
      if (s != null) {
         for(String key : s.getKeys(false)) {
            ConfigurationSection g = s.getConfigurationSection(key);
            if (g != null && !g.getString("permission", "").isEmpty()) {
               this.groups.add(new Group(g.getString("permission"), g.getDouble("percent", (double)0.0F)));
            }
         }
      }

      this.accumulate = this.plugin.getConfig().getBoolean("general.accumulate-bonus", true);
      this.chunkEnabled = this.plugin.getConfig().getBoolean("chunk-bonus.enabled", true);
      ConfigurationSection t = this.plugin.getConfig().getConfigurationSection("chunk-bonus.table");
      if (t != null) {
         for(String k : t.getKeys(false)) {
            try {
               this.chunkTable.put(Integer.parseInt(k.trim()), t.getDouble(k));
            } catch (NumberFormatException var7) {
               this.plugin.getLogger().warning("chunk-bonus.table: chave inválida '" + k + "'.");
            }
         }
      }

   }

   public double sellBonus(Player p) {
      double sum = (double)0.0F;
      double best = (double)0.0F;

      for(Group g : this.groups) {
         if (p.hasPermission(g.permission)) {
            sum += g.percent;
            best = Math.max(best, g.percent);
         }
      }

      return this.accumulate ? sum : best;
   }

   public double chunkMultiplier(int unitsInChunk) {
      if (this.chunkEnabled && !this.chunkTable.isEmpty()) {
         Map.Entry<Integer, Double> e = this.chunkTable.floorEntry(unitsInChunk);
         return e == null ? (double)1.0F : Math.max((double)1.0F, e.getValue());
      } else {
         return (double)1.0F;
      }
   }

   private static final class Group {
      final String permission;
      final double percent;

      Group(String permission, double percent) {
         this.permission = permission;
         this.percent = percent;
      }
   }
}
