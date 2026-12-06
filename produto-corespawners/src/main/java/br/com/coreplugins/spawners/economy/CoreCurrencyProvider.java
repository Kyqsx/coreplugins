package br.com.coreplugins.spawners.economy;

import org.bukkit.OfflinePlayer;

public final class CoreCurrencyProvider implements EconomyProvider {
   private final CoreEconomiasLink link;
   private final String id;

   public CoreCurrencyProvider(CoreEconomiasLink link, String id) {
      this.link = link;
      this.id = id;
   }

   public String id() {
      return this.id;
   }

   public String source() {
      return "coreEconomias";
   }

   public String currencyName() {
      Object c = this.link.currency(this.id);
      if (c == null) {
         return this.id;
      } else {
         String plural = this.link.plural(c);
         return plural.isEmpty() ? this.id : plural;
      }
   }

   public boolean isAvailable() {
      return this.link.ready() && this.link.currency(this.id) != null;
   }

   public boolean threadSafe() {
      return true;
   }

   public double balance(OfflinePlayer player) {
      Object c = this.link.currency(this.id);
      return c == null ? (double)0.0F : this.link.get(player.getUniqueId(), c);
   }

   public EconomyProvider.Result withdraw(OfflinePlayer player, double amount) {
      Object c = this.link.currency(this.id);
      if (c == null) {
         return EconomyProvider.Result.ERROR;
      } else {
         String r = this.link.tryRemove(player.getUniqueId(), c, amount);
         if ("OK".equals(r)) {
            return EconomyProvider.Result.OK;
         } else {
            return "INSUFFICIENT".equals(r) ? EconomyProvider.Result.INSUFFICIENT : EconomyProvider.Result.ERROR;
         }
      }
   }

   public boolean deposit(OfflinePlayer player, double amount) {
      Object c = this.link.currency(this.id);
      return c != null && this.link.add(player.getUniqueId(), c, amount);
   }

   public String format(double amount) {
      Object c = this.link.currency(this.id);
      return c == null ? String.valueOf(amount) : this.link.format(c, amount);
   }
}
