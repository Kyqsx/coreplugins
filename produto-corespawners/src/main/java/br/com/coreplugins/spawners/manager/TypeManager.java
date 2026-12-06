package br.com.coreplugins.spawners.manager;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.economy.EconomyManager;
import br.com.coreplugins.spawners.model.DropType;
import br.com.coreplugins.spawners.model.Price;
import br.com.coreplugins.spawners.model.SpawnerType;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.configuration.file.YamlConfiguration;

public final class TypeManager {
   private final SpawnersProduct plugin;
   private final Map<String, SpawnerType> types = new LinkedHashMap();

   public TypeManager(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public void load() {
      this.types.clear();
      File dir = new File(this.plugin.getDataFolder(), "spawners");
      if (!dir.isDirectory() && !dir.mkdirs()) {
         this.plugin.getLogger().warning("Não foi possível criar a pasta spawners/.");
      } else {
         File[] files = dir.listFiles();
         if (files != null) {
            Arrays.sort(files);

            for(File f : files) {
               String n = f.getName();
               if (n.toLowerCase(Locale.ROOT).endsWith(".yml")) {
                  String id = n.substring(0, n.length() - 4);

                  try {
                     SpawnerType t = SpawnerType.load(id, YamlConfiguration.loadConfiguration(f), this.plugin.getLogger());
                     if (t != null) {
                        this.types.put(t.id, t);
                     }
                  } catch (Exception e) {
                     this.plugin.getLogger().log(Level.WARNING, "Falha ao ler spawners/" + n, e);
                  }
               }
            }

         }
      }
   }

   public SpawnerType get(String id) {
      return id == null ? null : this.types.get(id.toLowerCase(Locale.ROOT));
   }

   public Collection<SpawnerType> all() {
      return this.types.values();
   }

   public List<String> ids() {
      return new ArrayList(this.types.keySet());
   }

   public void validateEconomies(EconomyManager eco) {
      for(SpawnerType t : this.types.values()) {
         this.check(eco, t.id, "upgrades.drops", t.dropsUpgrade.currency, t.dropsUpgrade.enabled());
         this.check(eco, t.id, "upgrades.speed", t.speedUpgrade.currency, t.speedUpgrade.enabled());

         for(DropType d : t.drops().values()) {
            for(Price p : d.prices) {
               this.check(eco, t.id, "drops.types." + d.key, p.currency, true);
            }
         }
      }

   }

   private void check(EconomyManager eco, String type, String where, String currency, boolean used) {
      if (used && eco.get(currency) == null) {
         this.plugin.getLogger().warning("spawners/" + type + ".yml (" + where + "): economia '" + currency + "' não encontrada. Veja /spawners economies.");
      }

   }
}
