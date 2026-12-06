package br.com.coreplugins.spawners.economy;

import org.bukkit.OfflinePlayer;

public interface EconomyProvider {
   String id();

   String source();

   String currencyName();

   boolean isAvailable();

   boolean threadSafe();

   double balance(OfflinePlayer var1);

   Result withdraw(OfflinePlayer var1, double var2);

   boolean deposit(OfflinePlayer var1, double var2);

   String format(double var1);

   public static enum Result {
      OK,
      INSUFFICIENT,
      ERROR;

      // $FF: synthetic method
      private static Result[] $values() {
         return new Result[]{OK, INSUFFICIENT, ERROR};
      }
   }
}
