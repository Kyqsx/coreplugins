package br.com.coreplugins.spawners.economy;

import br.com.coreplugins.spawners.util.Amounts;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

public final class CommandProvider implements EconomyProvider {
   private final String id;
   private final String display;
   private final String balancePlaceholder;
   private final String giveCommand;
   private final String takeCommand;

   public CommandProvider(String id, String display, String balancePlaceholder, String giveCommand, String takeCommand) {
      this.id = id.toLowerCase(Locale.ROOT);
      this.display = display;
      this.balancePlaceholder = balancePlaceholder;
      this.giveCommand = giveCommand;
      this.takeCommand = takeCommand;
   }

   public String id() {
      return this.id;
   }

   public String source() {
      return "comandos (economies.yml)";
   }

   public String currencyName() {
      return this.display;
   }

   public boolean isAvailable() {
      return Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI") && this.giveCommand != null && !this.giveCommand.isEmpty() && this.takeCommand != null && !this.takeCommand.isEmpty();
   }

   public boolean threadSafe() {
      return false;
   }

   public double balance(OfflinePlayer player) {
      try {
         Class<?> papi = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
         Method m = papi.getMethod("setPlaceholders", OfflinePlayer.class, String.class);
         String raw = String.valueOf(m.invoke((Object)null, player, this.balancePlaceholder));
         String clean = raw.replaceAll("[^0-9,.\\-]", "");
         if (clean.isEmpty()) {
            return (double)0.0F;
         } else {
            int comma = clean.lastIndexOf(44);
            int dot = clean.lastIndexOf(46);
            if (comma > dot) {
               clean = clean.replace(".", "").replace(',', '.');
            } else {
               clean = clean.replace(",", "");
            }

            double v = Double.parseDouble(clean);
            return !Double.isNaN(v) && !Double.isInfinite(v) ? v : (double)0.0F;
         }
      } catch (Throwable var10) {
         return (double)0.0F;
      }
   }

   private String plain(double amount) {
      return BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString();
   }

   public EconomyProvider.Result withdraw(OfflinePlayer player, double amount) {
      if (player.getName() == null) {
         return EconomyProvider.Result.ERROR;
      } else if (this.balance(player) < amount) {
         return EconomyProvider.Result.INSUFFICIENT;
      } else {
         return this.run(this.takeCommand, player, amount) ? EconomyProvider.Result.OK : EconomyProvider.Result.ERROR;
      }
   }

   public boolean deposit(OfflinePlayer player, double amount) {
      return player.getName() != null && this.run(this.giveCommand, player, amount);
   }

   private boolean run(String template, OfflinePlayer player, double amount) {
      String cmd = template.replace("{player}", player.getName()).replace("{amount}", this.plain(amount));

      try {
         return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
      } catch (Throwable var7) {
         return false;
      }
   }

   public String format(double amount) {
      return Amounts.letter(amount) + " " + this.display;
   }
}
