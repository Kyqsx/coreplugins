package br.com.coreplugins.spawners.manager;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.model.BoosterType;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.util.Items;
import br.com.coreplugins.spawners.util.Text;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

public final class BoosterManager {
   private final SpawnersProduct plugin;
   private final Map<String, BoosterType> boosters = new LinkedHashMap();

   public BoosterManager(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public void load() {
      this.boosters.clear();
      YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new File(this.plugin.getDataFolder(), "boosters.yml"));
      ConfigurationSection root = cfg.getConfigurationSection("boosters");
      if (root != null) {
         Iterator<String> var3 = root.getKeys(false).iterator();

         while(true) {
            String key;
            ConfigurationSection b;
            BoosterType.Kind kind;
            while(true) {
               if (!var3.hasNext()) {
                  return;
               }

               key = var3.next();
               b = root.getConfigurationSection(key);
               if (b != null) {
                  try {
                     kind = BoosterType.Kind.valueOf(b.getString("kind", "").trim().toUpperCase(Locale.ROOT));
                     break;
                  } catch (IllegalArgumentException var12) {
                     this.plugin.getLogger().warning("boosters.yml: '" + key + "' tem 'kind' inválido (use DROPS, SPEED ou SELL). Ignorado.");
                  }
               }
            }

            double mult = b.getDouble("multiplier", (double)1.0F);
            long duration = b.getLong("duration", 3600L);
            if (!(mult <= (double)1.0F) && duration > 0L) {
               String id = key.toLowerCase(Locale.ROOT);
               this.boosters.put(id, new BoosterType(id, kind, mult, duration, b.getString("display", "&f" + key), b.getString("item.material", "EXPERIENCE_BOTTLE"), b.getString("item.name", b.getString("display", key)), b.getStringList("item.lore")));
            } else {
               this.plugin.getLogger().warning("boosters.yml: '" + key + "' precisa de multiplier > 1 e duration > 0. Ignorado.");
            }
         }
      }
   }

   public BoosterType get(String id) {
      return id == null ? null : this.boosters.get(id.toLowerCase(Locale.ROOT));
   }

   public Collection<BoosterType> all() {
      return this.boosters.values();
   }

   public List<String> ids() {
      return new ArrayList(this.boosters.keySet());
   }

   private static Map<String, String> vars(BoosterType b) {
      return Text.vars("booster", Text.color(b.display), "multiplier", trim(b.multiplier), "time", Text.duration(b.durationSeconds), "kind", b.kind.name());
   }

   public static String trim(double v) {
      return v == Math.floor(v) ? String.valueOf((long)v) : String.valueOf(v);
   }

   public ItemStack createItem(BoosterType b, int amount) {
      ItemStack it = Items.parse(b.material, Math.max(1, amount));
      Items.decorate(it, b.itemName, b.itemLore, vars(b), true);
      return Items.withTag(this.plugin.getLoader(), it, "booster", b.id);
   }

   public BoosterType fromItem(ItemStack it) {
      return this.get(Items.readTag(this.plugin.getLoader(), it, "booster"));
   }

   public BoosterType active(Spawner s, BoosterType.Kind k) {
      Spawner.Boost b = s.boosts.get(k.name());
      if (b == null) {
         return null;
      } else if (b.expiresAt <= System.currentTimeMillis()) {
         s.boosts.remove(k.name());
         s.dirty = true;
         return null;
      } else {
         return this.get(b.boosterId);
      }
   }

   public double multiplier(Spawner s, BoosterType.Kind k) {
      BoosterType b = this.active(s, k);
      return b == null ? (double)1.0F : b.multiplier;
   }

   public long remainingSeconds(Spawner s, BoosterType.Kind k) {
      Spawner.Boost b = s.boosts.get(k.name());
      return b == null ? 0L : Math.max(0L, (b.expiresAt - System.currentTimeMillis() + 999L) / 1000L);
   }

   public Result apply(Spawner s, BoosterType b) {
      if (this.active(s, b.kind) != null) {
         return BoosterManager.Result.ALREADY_ACTIVE;
      } else {
         s.boosts.put(b.kind.name(), new Spawner.Boost(b.id, System.currentTimeMillis() + b.durationSeconds * 1000L));
         s.dirty = true;
         return BoosterManager.Result.OK;
      }
   }

   public Map<String, String> describe(BoosterType b) {
      return vars(b);
   }

   public static enum Result {
      OK,
      ALREADY_ACTIVE;

      // $FF: synthetic method
      private static Result[] $values() {
         return new Result[]{OK, ALREADY_ACTIVE};
      }
   }
}
