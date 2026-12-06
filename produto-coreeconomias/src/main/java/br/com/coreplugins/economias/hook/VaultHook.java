package br.com.coreplugins.economias.hook;

import br.com.coreplugins.economias.EconomiasProduct;
import br.com.coreplugins.economias.economy.Currency;
import br.com.coreplugins.economias.economy.EconomyService;
import br.com.coreplugins.economias.storage.Storage;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.economy.EconomyResponse.ResponseType;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;

public final class VaultHook implements Economy {
   private final EconomiasProduct plugin;
   private final EconomyService service;
   private final String currencyId;
   private volatile Currency lastKnown;

   private VaultHook(EconomiasProduct plugin, EconomyService service, Currency currency) {
      this.plugin = plugin;
      this.service = service;
      this.currencyId = currency.getId();
      this.lastKnown = currency;
   }

   private Currency cur() {
      Currency c = this.plugin.getCurrencies().get(this.currencyId);
      if (c != null) {
         this.lastKnown = c;
         return c;
      } else {
         return this.lastKnown;
      }
   }

   public static Object register(EconomiasProduct plugin, String currencyId) {
      Currency c = plugin.getCurrencies().get(currencyId);
      if (c == null) {
         plugin.getLogger().warning("vault-currency '" + currencyId + "' não existe em economies/: integração com o Vault desativada.");
         return null;
      } else {
         VaultHook hook = new VaultHook(plugin, plugin.getService(), c);
         plugin.getServer().getServicesManager().register(Economy.class, hook, plugin.getLoader(), ServicePriority.Highest);
         plugin.getLogger().info("Vault: economia '" + c.getId() + "' registrada.");
         return hook;
      }
   }

   private UUID uuidOf(String name) {
      Player p = Bukkit.getPlayerExact(name);
      if (p != null) {
         return p.getUniqueId();
      } else {
         Storage.PlayerRef ref = this.service.findPlayer(name);
         return ref == null ? null : ref.uuid;
      }
   }

   private double balanceOf(UUID id) {
      return id == null ? (double)0.0F : this.service.get(id, this.cur());
   }

   private EconomyResponse deposit(UUID id, double amount) {
      if (id == null) {
         return new EconomyResponse((double)0.0F, (double)0.0F, ResponseType.FAILURE, "Conta não encontrada");
      } else if (!Double.isNaN(amount) && !(amount < (double)0.0F)) {
         return amount > (double)0.0F && !this.service.add(id, this.cur(), amount) ? new EconomyResponse((double)0.0F, this.balanceOf(id), ResponseType.FAILURE, "Não foi possível depositar") : new EconomyResponse(amount, this.balanceOf(id), ResponseType.SUCCESS, (String)null);
      } else {
         return new EconomyResponse((double)0.0F, this.balanceOf(id), ResponseType.FAILURE, "Valor inválido");
      }
   }

   private EconomyResponse withdraw(UUID id, double amount) {
      if (id == null) {
         return new EconomyResponse((double)0.0F, (double)0.0F, ResponseType.FAILURE, "Conta não encontrada");
      } else if (!Double.isNaN(amount) && !(amount < (double)0.0F)) {
         if (amount > (double)0.0F) {
            EconomyService.Result r = this.service.tryRemove(id, this.cur(), amount);
            if (r == EconomyService.Result.INSUFFICIENT) {
               return new EconomyResponse((double)0.0F, this.balanceOf(id), ResponseType.FAILURE, "Saldo insuficiente");
            }

            if (r != EconomyService.Result.OK) {
               return new EconomyResponse((double)0.0F, this.balanceOf(id), ResponseType.FAILURE, "Não foi possível confirmar o débito no banco de dados");
            }
         }

         return new EconomyResponse(amount, this.balanceOf(id), ResponseType.SUCCESS, (String)null);
      } else {
         return new EconomyResponse((double)0.0F, this.balanceOf(id), ResponseType.FAILURE, "Valor inválido");
      }
   }

   private EconomyResponse noBanks() {
      return new EconomyResponse((double)0.0F, (double)0.0F, ResponseType.NOT_IMPLEMENTED, "Bancos não são suportados");
   }

   public boolean isEnabled() {
      return true;
   }

   public String getName() {
      return "coreEconomias";
   }

   public boolean hasBankSupport() {
      return false;
   }

   public int fractionalDigits() {
      return 2;
   }

   public String format(double amount) {
      return this.cur().format(amount) + " " + this.cur().unit(amount);
   }

   public String currencyNamePlural() {
      return this.cur().getPlural();
   }

   public String currencyNameSingular() {
      return this.cur().getSingular();
   }

   public boolean hasAccount(String name) {
      return this.uuidOf(name) != null;
   }

   public boolean hasAccount(OfflinePlayer player) {
      return true;
   }

   public boolean hasAccount(String name, String world) {
      return this.hasAccount(name);
   }

   public boolean hasAccount(OfflinePlayer player, String world) {
      return true;
   }

   public boolean createPlayerAccount(String name) {
      return this.uuidOf(name) != null;
   }

   public boolean createPlayerAccount(OfflinePlayer player) {
      return true;
   }

   public boolean createPlayerAccount(String name, String world) {
      return this.createPlayerAccount(name);
   }

   public boolean createPlayerAccount(OfflinePlayer player, String world) {
      return true;
   }

   public double getBalance(String name) {
      return this.balanceOf(this.uuidOf(name));
   }

   public double getBalance(OfflinePlayer player) {
      return this.balanceOf(player.getUniqueId());
   }

   public double getBalance(String name, String world) {
      return this.getBalance(name);
   }

   public double getBalance(OfflinePlayer player, String world) {
      return this.getBalance(player);
   }

   public boolean has(String name, double amount) {
      return this.getBalance(name) >= amount;
   }

   public boolean has(OfflinePlayer player, double amount) {
      return this.getBalance(player) >= amount;
   }

   public boolean has(String name, String world, double amount) {
      return this.has(name, amount);
   }

   public boolean has(OfflinePlayer player, String world, double amount) {
      return this.has(player, amount);
   }

   public EconomyResponse withdrawPlayer(String name, double amount) {
      return this.withdraw(this.uuidOf(name), amount);
   }

   public EconomyResponse withdrawPlayer(OfflinePlayer player, double amount) {
      return this.withdraw(player.getUniqueId(), amount);
   }

   public EconomyResponse withdrawPlayer(String name, String world, double amount) {
      return this.withdrawPlayer(name, amount);
   }

   public EconomyResponse withdrawPlayer(OfflinePlayer player, String world, double amount) {
      return this.withdrawPlayer(player, amount);
   }

   public EconomyResponse depositPlayer(String name, double amount) {
      return this.deposit(this.uuidOf(name), amount);
   }

   public EconomyResponse depositPlayer(OfflinePlayer player, double amount) {
      return this.deposit(player.getUniqueId(), amount);
   }

   public EconomyResponse depositPlayer(String name, String world, double amount) {
      return this.depositPlayer(name, amount);
   }

   public EconomyResponse depositPlayer(OfflinePlayer player, String world, double amount) {
      return this.depositPlayer(player, amount);
   }

   public EconomyResponse createBank(String name, String player) {
      return this.noBanks();
   }

   public EconomyResponse createBank(String name, OfflinePlayer player) {
      return this.noBanks();
   }

   public EconomyResponse deleteBank(String name) {
      return this.noBanks();
   }

   public EconomyResponse bankBalance(String name) {
      return this.noBanks();
   }

   public EconomyResponse bankHas(String name, double amount) {
      return this.noBanks();
   }

   public EconomyResponse bankWithdraw(String name, double amount) {
      return this.noBanks();
   }

   public EconomyResponse bankDeposit(String name, double amount) {
      return this.noBanks();
   }

   public EconomyResponse isBankOwner(String name, String player) {
      return this.noBanks();
   }

   public EconomyResponse isBankOwner(String name, OfflinePlayer player) {
      return this.noBanks();
   }

   public EconomyResponse isBankMember(String name, String player) {
      return this.noBanks();
   }

   public EconomyResponse isBankMember(String name, OfflinePlayer player) {
      return this.noBanks();
   }

   public List getBanks() {
      return Collections.emptyList();
   }
}
