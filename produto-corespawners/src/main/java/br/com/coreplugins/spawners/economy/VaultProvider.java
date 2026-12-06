package br.com.coreplugins.spawners.economy;

import br.com.coreplugins.spawners.util.Amounts;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

public final class VaultProvider implements EconomyProvider {
   private Economy eco() {
      RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
      return rsp == null ? null : (Economy)rsp.getProvider();
   }

   public String id() {
      return "vault";
   }

   public String source() {
      Economy e = this.eco();
      return "Vault" + (e == null ? "" : " (" + e.getName() + ")");
   }

   public String currencyName() {
      Economy e = this.eco();
      String n = e == null ? null : e.currencyNamePlural();
      return n != null && !n.isEmpty() ? n : "dinheiro";
   }

   public boolean isAvailable() {
      Economy e = this.eco();
      return e != null && e.isEnabled();
   }

   public boolean threadSafe() {
      return false;
   }

   public double balance(OfflinePlayer player) {
      Economy e = this.eco();
      return e == null ? (double)0.0F : e.getBalance(player);
   }

   public EconomyProvider.Result withdraw(OfflinePlayer player, double amount) {
      Economy e = this.eco();
      if (e == null) {
         return EconomyProvider.Result.ERROR;
      } else if (!e.has(player, amount)) {
         return EconomyProvider.Result.INSUFFICIENT;
      } else {
         EconomyResponse r = e.withdrawPlayer(player, amount);
         return r.transactionSuccess() ? EconomyProvider.Result.OK : EconomyProvider.Result.ERROR;
      }
   }

   public boolean deposit(OfflinePlayer player, double amount) {
      Economy e = this.eco();
      return e != null && e.depositPlayer(player, amount).transactionSuccess();
   }

   public String format(double amount) {
      Economy e = this.eco();

      try {
         if (e != null) {
            return e.format(amount);
         }
      } catch (Throwable var5) {
      }

      return Amounts.letter(amount);
   }
}
