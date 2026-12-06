package br.com.coreplugins.spawners.economy;

import br.com.coreplugins.spawners.util.Amounts;
import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

public final class PlayerPointsProvider implements EconomyProvider {
   private Object api() {
      try {
         Plugin pl = Bukkit.getPluginManager().getPlugin("PlayerPoints");
         return pl != null && pl.isEnabled() ? pl.getClass().getMethod("getAPI").invoke(pl) : null;
      } catch (Throwable var2) {
         return null;
      }
   }

   private static Method find(Object api, String name, int params) {
      for(Method m : api.getClass().getMethods()) {
         if (m.getName().equals(name) && m.getParameterTypes().length == params) {
            return m;
         }
      }

      return null;
   }

   public String id() {
      return "playerpoints";
   }

   public String source() {
      return "PlayerPoints";
   }

   public String currencyName() {
      return "pontos";
   }

   public boolean isAvailable() {
      return this.api() != null;
   }

   public boolean threadSafe() {
      return false;
   }

   public double balance(OfflinePlayer player) {
      try {
         Object api = this.api();
         Method look = api == null ? null : find(api, "look", 1);
         if (look == null) {
            return (double)0.0F;
         } else {
            Object r = look.invoke(api, player.getUniqueId());
            return r instanceof Number ? ((Number)r).doubleValue() : (double)0.0F;
         }
      } catch (Throwable var5) {
         return (double)0.0F;
      }
   }

   public EconomyProvider.Result withdraw(OfflinePlayer player, double amount) {
      try {
         Object api = this.api();
         Method take = api == null ? null : find(api, "take", 2);
         if (take == null) {
            return EconomyProvider.Result.ERROR;
         } else {
            int points = (int)Math.ceil(amount);
            if (this.balance(player) < (double)points) {
               return EconomyProvider.Result.INSUFFICIENT;
            } else {
               return Boolean.TRUE.equals(take.invoke(api, player.getUniqueId(), points)) ? EconomyProvider.Result.OK : EconomyProvider.Result.ERROR;
            }
         }
      } catch (Throwable var7) {
         return EconomyProvider.Result.ERROR;
      }
   }

   public boolean deposit(OfflinePlayer player, double amount) {
      try {
         Object api = this.api();
         Method give = api == null ? null : find(api, "give", 2);
         if (give == null) {
            return false;
         } else {
            int points = (int)Math.floor(amount);
            return points <= 0 || Boolean.TRUE.equals(give.invoke(api, player.getUniqueId(), points));
         }
      } catch (Throwable var7) {
         return false;
      }
   }

   public String format(double amount) {
      return Amounts.letter(Math.floor(amount)) + " pontos";
   }
}
