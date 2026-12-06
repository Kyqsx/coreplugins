package br.com.coreplugins.economias.command;

import br.com.coreplugins.economias.EconomiasProduct;
import br.com.coreplugins.economias.economy.Currency;
import br.com.coreplugins.economias.economy.EconomyService;
import br.com.coreplugins.economias.storage.Storage;
import br.com.coreplugins.economias.util.Amounts;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class CurrencyCommand extends Command {
   private static final List TARGET_ACTIONS = Arrays.asList("pay", "add", "remove", "set");
   private final EconomiasProduct plugin;
   private final Currency currency;
   private final Map lastUse = new ConcurrentHashMap();

   public CurrencyCommand(EconomiasProduct plugin, Currency currency) {
      super(currency.getCommandName(), "Economia " + currency.getId(), "/" + currency.getCommandName(), new ArrayList(currency.getAliases()));
      this.plugin = plugin;
      this.currency = currency;
   }

   public boolean execute(CommandSender sender, String label, String[] args) {
      try {
         this.handle(sender, args);
      } catch (Exception e) {
         this.plugin.getLogger().log(Level.SEVERE, "Erro no comando /" + this.getName(), e);
         sender.sendMessage(ChatColor.RED + "Erro interno. Avise a administração.");
      }

      return true;
   }

   private void handle(CommandSender sender, String[] args) {
      if (!this.allowed(sender, "use")) {
         this.send(sender, "permission");
      } else if (!(sender instanceof Player) || !this.onCooldown((Player)sender)) {
         if (args.length == 0) {
            if (sender instanceof Player) {
               Player p = (Player)sender;
               double bal = this.plugin.getService().get(p.getUniqueId(), this.currency);
               this.send(sender, "balance", "amount", this.currency.format(bal), "unit", this.currency.unit(bal));
            } else {
               this.sendHelp(sender);
            }

         } else {
            String action = this.currency.actionOf(args[0]);
            if (action == null) {
               this.lookup(sender, args[0]);
            } else {
               switch (action) {
                  case "pay":
                     this.pay(sender, args);
                     break;
                  case "add":
                  case "remove":
                  case "set":
                     this.admin(sender, action, args);
                     break;
                  case "top":
                     this.top(sender);
                     break;
                  case "forceupdate":
                     this.forceUpdate(sender);
                     break;
                  default:
                     this.sendHelp(sender);
               }

            }
         }
      }
   }

   private void lookup(CommandSender sender, String targetName) {
      if (!this.allowed(sender, "look")) {
         this.send(sender, "permission");
      } else {
         EconomyService service = this.plugin.getService();
         this.withTarget(sender, targetName, true, (id, name) -> {
            double bal = service.get(id, this.currency);
            this.send(sender, "balance-target", "player", name, "amount", this.currency.format(bal), "unit", this.currency.unit(bal));
         });
      }
   }

   private void pay(CommandSender sender, String[] args) {
      if (!(sender instanceof Player)) {
         this.send(sender, "only-player");
      } else if (this.currency.isPayEnabled() && this.allowed(sender, "pay")) {
         if (args.length < 3) {
            this.send(sender, "usage-pay");
         } else {
            Player p = (Player)sender;
            double amount = Amounts.parse(args[2]);
            if (!Double.isNaN(amount) && !(amount <= (double)0.0F)) {
               if (amount < this.currency.getMinPay()) {
                  this.send(sender, "min-pay", "amount", this.currency.format(this.currency.getMinPay()), "unit", this.currency.unit(this.currency.getMinPay()));
               } else if (args[1].equalsIgnoreCase(p.getName())) {
                  this.send(sender, "yourself");
               } else {
                  EconomyService service = this.plugin.getService();
                  this.withTarget(sender, args[1], !this.currency.isBlockOfflinePay(), (id, name) -> {
                     if (id.equals(p.getUniqueId())) {
                        this.send(p, "yourself");
                     } else {
                        EconomyService.Result r = service.tryTransfer(p.getUniqueId(), id, this.currency, amount);
                        if (r != EconomyService.Result.OK) {
                           this.send(p, r == EconomyService.Result.INSUFFICIENT ? "has" : "error");
                        } else {
                           this.send(p, "send", "player", name, "amount", this.currency.format(amount), "unit", this.currency.unit(amount));
                           Player target = Bukkit.getPlayer(id);
                           if (target != null) {
                              this.send(target, "received", "player", p.getName(), "amount", this.currency.format(amount), "unit", this.currency.unit(amount));
                           }

                        }
                     }
                  });
               }
            } else {
               this.send(sender, "number");
            }
         }
      } else {
         this.send(sender, "permission");
      }
   }

   private void admin(CommandSender sender, String action, String[] args) {
      if (!this.allowed(sender, action)) {
         this.send(sender, "permission");
      } else if (args.length < 3) {
         this.send(sender, "usage-" + action);
      } else {
         double amount;
         boolean var10000;
         label28: {
            label27: {
               amount = Amounts.parse(args[2]);
               if (!Double.isNaN(amount)) {
                  if (action.equals("set")) {
                     if (amount >= (double)0.0F) {
                        break label27;
                     }
                  } else if (amount > (double)0.0F) {
                     break label27;
                  }
               }

               var10000 = false;
               break label28;
            }

            var10000 = true;
         }

         boolean valid = var10000;
         if (!valid) {
            this.send(sender, "number");
         } else {
            EconomyService service = this.plugin.getService();
            this.withTarget(sender, args[1], true, (id, name) -> {
               EconomyService.Result r;
               if (action.equals("set")) {
                  r = service.set(id, this.currency, amount) ? EconomyService.Result.OK : EconomyService.Result.ERROR;
               } else if (action.equals("add")) {
                  r = service.add(id, this.currency, amount) ? EconomyService.Result.OK : EconomyService.Result.ERROR;
               } else {
                  r = service.tryRemove(id, this.currency, amount);
               }

               if (r != EconomyService.Result.OK) {
                  this.send(sender, r == EconomyService.Result.INSUFFICIENT ? "target-has" : "error");
               } else {
                  this.send(sender, action, "player", name, "amount", this.currency.format(amount), "unit", this.currency.unit(amount));
               }
            });
         }
      }
   }

   private void top(CommandSender sender) {
      if (!this.allowed(sender, "top")) {
         this.send(sender, "permission");
      } else {
         List<Storage.TopEntry> list = this.plugin.getTop().get(this.currency.getId());
         if (list.isEmpty()) {
            this.send(sender, "top-empty");
         } else if (this.currency.isTopGui() && sender instanceof Player && this.plugin.getTopMenu() != null) {
            this.plugin.getTopMenu().open((Player)sender, this.currency, list);
         } else {
            this.send(sender, "top-header");
            int pos = 1;

            for(Storage.TopEntry e : list) {
               this.send(sender, "top-line", "pos", String.valueOf(pos++), "player", e.name, "amount", this.currency.format(e.balance), "unit", this.currency.unit(e.balance));
            }

         }
      }
   }

   private void forceUpdate(CommandSender sender) {
      if (!this.allowed(sender, "forceupdate")) {
         this.send(sender, "permission");
      } else {
         Bukkit.getScheduler().runTaskAsynchronously(this.plugin.getLoader(), () -> {
            this.plugin.getTop().refresh();
            Bukkit.getScheduler().runTask(this.plugin.getLoader(), () -> this.send(sender, "force-update"));
         });
      }
   }

   private void sendHelp(CommandSender sender) {
      this.send(sender, this.allowed(sender, "add") ? "help-admin" : "help");
   }

   private void withTarget(CommandSender sender, String name, boolean allowOffline, TargetAction action) {
      Player online = Bukkit.getPlayerExact(name);
      if (online != null) {
         action.run(online.getUniqueId(), online.getName());
      } else if (!allowOffline) {
         this.send(sender, "offline-pay");
      } else {
         EconomyService service = this.plugin.getService();
         Bukkit.getScheduler().runTaskAsynchronously(this.plugin.getLoader(), () -> {
            Storage.PlayerRef ref = service.findPlayer(name);
            boolean ok = ref != null && service.preload(ref.uuid);
            Bukkit.getScheduler().runTask(this.plugin.getLoader(), () -> {
               if (!ok) {
                  this.send(sender, "target");
               } else {
                  action.run(ref.uuid, ref.name);
               }
            });
         });
      }
   }

   private boolean onCooldown(Player p) {
      int delay = this.currency.getCommandDelay();
      if (delay > 0 && !this.allowed(p, "add")) {
         long now = System.currentTimeMillis();
         Long last = (Long)this.lastUse.get(p.getUniqueId());
         long window = (long)delay * 1000L;
         if (last != null && now - last < window) {
            long remain = (window - (now - last) + 999L) / 1000L;
            this.send(p, "delay", "time", String.valueOf(remain));
            return true;
         } else {
            this.lastUse.put(p.getUniqueId(), now);
            return false;
         }
      } else {
         return false;
      }
   }

   private boolean allowed(CommandSender sender, String action) {
      String node = "coreeconomias." + this.currency.getId() + "." + action;
      if (sender.isPermissionSet(node)) {
         return sender.hasPermission(node);
      } else {
         return sender.hasPermission(node) || sender.hasPermission("coreeconomias.admin");
      }
   }

   public String currencyId() {
      return this.currency.getId();
   }

   private void send(CommandSender to, String key, String... placeholders) {
      String text = this.currency.message(key).replace("{command}", this.currency.getCommandName());

      for(int i = 0; i + 1 < placeholders.length; i += 2) {
         text = text.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
      }

      if (!text.isEmpty()) {
         for(String line : text.split("\n")) {
            to.sendMessage(ChatColor.translateAlternateColorCodes('&', line));
         }

      }
   }

   public List tabComplete(CommandSender sender, String alias, String[] args) {
      List<String> out = new ArrayList();
      if (!this.allowed(sender, "use")) {
         return out;
      } else {
         String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
         if (args.length == 1) {
            for(String action : Arrays.asList("pay", "top", "add", "remove", "set", "help")) {
               if (this.allowed(sender, action.equals("help") ? "use" : action)) {
                  out.add(this.currency.primarySub(action));
               }
            }

            this.addOnlineNames(out);
         } else if (args.length == 2) {
            String action = this.currency.actionOf(args[0]);
            if (action != null && TARGET_ACTIONS.contains(action)) {
               this.addOnlineNames(out);
            }
         }

         List<String> filtered = new ArrayList();

         for(String s : out) {
            if (s.toLowerCase(Locale.ROOT).startsWith(last)) {
               filtered.add(s);
            }
         }

         return filtered;
      }
   }

   private void addOnlineNames(List out) {
      for(Player p : Bukkit.getOnlinePlayers()) {
         out.add(p.getName());
      }

   }

   private interface TargetAction {
      void run(UUID var1, String var2);
   }
}
