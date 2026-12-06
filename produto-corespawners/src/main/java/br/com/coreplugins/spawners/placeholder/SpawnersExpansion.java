package br.com.coreplugins.spawners.placeholder;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.manager.StatsManager;
import br.com.coreplugins.spawners.model.PlayerStats;
import br.com.coreplugins.spawners.util.Amounts;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public final class SpawnersExpansion extends PlaceholderExpansion {
   private final SpawnersProduct plugin;

   public SpawnersExpansion(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public String getIdentifier() {
      return "corespawners";
   }

   public String getAuthor() {
      return "CorePlugins";
   }

   public String getVersion() {
      return this.plugin.buildInfo().version;
   }

   public boolean persist() {
      return true;
   }

   public String onRequest(OfflinePlayer player, String params) {
      StatsManager st = this.plugin.stats();
      if (st != null && params != null) {
         String p = params.toLowerCase(Locale.ROOT);
         String mode = "";
         if (p.endsWith("_short")) {
            mode = "short";
            p = p.substring(0, p.length() - 6);
         } else if (p.endsWith("_raw")) {
            mode = "raw";
            p = p.substring(0, p.length() - 4);
         }

         if (p.startsWith("top_")) {
            return this.top(st, p.substring(4), mode);
         } else if (player == null) {
            return "";
         } else {
            UUID id = player.getUniqueId();
            StatsManager.Owned owned = st.owned(id);
            PlayerStats ps = st.of(id);
            if (p.equals("stack")) {
               return num((double)owned.stack, mode);
            } else if (p.equals("spawners")) {
               return num((double)owned.blocks, mode);
            } else if (p.equals("drops")) {
               return num((double)owned.drops, mode);
            } else if (p.equals("kills")) {
               return num(ps == null ? (double)0.0F : (double)ps.kills(), mode);
            } else if (p.equals("sold_items")) {
               return num(ps == null ? (double)0.0F : (double)ps.soldItems(), mode);
            } else if (!p.equals("sold")) {
               if (p.startsWith("sold_")) {
                  return num(ps == null ? (double)0.0F : ps.sales(p.substring(5)), mode);
               } else if (p.startsWith("position_")) {
                  String cat = p.substring(9);
                  if (!StatsManager.isCategory(cat)) {
                     return null;
                  } else {
                     int pos = st.position(cat, id);
                     return pos <= 0 ? this.emptyName() : String.valueOf(pos);
                  }
               } else {
                  return !p.equals("limit") && !p.equals("limit_used") && !p.equals("limit_left") ? null : this.limit(st, id, p, mode);
               }
            } else {
               return num(ps != null && !st.snapshot().salesCurrency.isEmpty() ? ps.sales(st.snapshot().salesCurrency) : (double)0.0F, mode);
            }
         }
      } else {
         return "";
      }
   }

   private String limit(StatsManager st, UUID id, String key, String mode) {
      long limit = st.limitOf(id);
      if (limit < 0L) {
         return "";
      } else {
         long used = this.plugin.limits().countStacks() ? st.owned(id).stack : st.owned(id).blocks;
         if (key.equals("limit_used")) {
            return num((double)used, mode);
         } else if (limit == 0L) {
            return mode.equals("raw") ? "0" : this.unlimited();
         } else {
            return num(key.equals("limit") ? (double)limit : (double)Math.max(0L, limit - used), mode);
         }
      }
   }

   private String top(StatsManager st, String rest, String mode) {
      String[] parts = rest.split("_");
      if (parts.length == 3 && StatsManager.isCategory(parts[0])) {
         int pos;
         try {
            pos = Integer.parseInt(parts[1]);
         } catch (NumberFormatException var9) {
            return null;
         }

         boolean name = parts[2].equals("name");
         if (!name && !parts[2].equals("value")) {
            return null;
         } else {
            List<StatsManager.Entry> list = st.top(parts[0]);
            if (pos >= 1 && pos <= list.size()) {
               StatsManager.Entry e = (StatsManager.Entry)list.get(pos - 1);
               return name ? e.name : num(e.value, mode);
            } else {
               return name ? this.emptyName() : this.emptyValue();
            }
         }
      } else {
         return null;
      }
   }

   private String emptyName() {
      return this.plugin.getConfig().getString("ranking.placeholders.empty-name", "-");
   }

   private String emptyValue() {
      return this.plugin.getConfig().getString("ranking.placeholders.empty-value", "0");
   }

   private String unlimited() {
      return this.plugin.getConfig().getString("ranking.placeholders.unlimited", "∞");
   }

   private static String num(double v, String mode) {
      if (mode.equals("short")) {
         return Amounts.letter(v);
      } else {
         return mode.equals("raw") ? BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() : Amounts.number(v);
      }
   }
}
