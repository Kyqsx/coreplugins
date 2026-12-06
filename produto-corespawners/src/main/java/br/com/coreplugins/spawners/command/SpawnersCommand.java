package br.com.coreplugins.spawners.command;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.economy.EconomyProvider;
import br.com.coreplugins.spawners.manager.StatsManager;
import br.com.coreplugins.spawners.model.BoosterType;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.util.Amounts;
import br.com.coreplugins.spawners.util.BuildInfo;
import br.com.coreplugins.spawners.util.RecentErrors;
import br.com.coreplugins.spawners.util.Text;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class SpawnersCommand implements CommandExecutor, TabCompleter {
   private final SpawnersProduct plugin;

   public SpawnersCommand(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
      String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
      if (sub.equals("top")) {
         if (!sender.hasPermission("corespawners.top")) {
            this.plugin.messages().send(sender, "general.no-permission", Text.vars("permission", "corespawners.top"));
            return true;
         } else {
            this.top(sender, args);
            return true;
         }
      } else if (sub.equals("debug")) {
         if (!sender.hasPermission("corespawners.debug")) {
            this.plugin.messages().send(sender, "general.no-permission", Text.vars("permission", "corespawners.debug"));
            return true;
         } else {
            this.debug(sender);
            return true;
         }
      } else if (this.isAdminSub(sub) || sender.hasPermission("corespawners.admin")) {
         String need = this.nodeOf(sub);
         if (need != null && !sender.hasPermission(need)) {
            this.plugin.messages().send(sender, "general.no-permission", Text.vars("permission", need));
            return true;
         }

         switch (sub) {
            case "give":
               this.give(sender, args);
               break;
            case "booster":
               this.booster(sender, args);
               break;
            case "list":
               this.plugin.messages().send(sender, "give.list", Text.vars("list", String.join(", ", this.plugin.types().ids())));
               break;
            case "economies":
            case "economias":
               this.economies(sender);
               break;
            case "reload":
               this.plugin.reloadAll();
               this.plugin.messages().send(sender, "general.reloaded", Text.vars("types", String.valueOf(this.plugin.types().all().size()), "economies", String.valueOf(this.plugin.economy().all().size())));
               break;
            default:
               this.plugin.messages().send(sender, "general.help");
         }

         return true;
      } else {
         if (sub.equals("help") && sender.hasPermission("corespawners.top")) {
            this.plugin.messages().send(sender, "general.help-player");
         } else {
            this.plugin.messages().send(sender, "general.no-permission", Text.vars("permission", "corespawners.admin"));
         }

         return true;
      }
   }

   private boolean isAdminSub(String sub) {
      return this.nodeOf(sub) != null;
   }

   private String nodeOf(String sub) {
      switch (sub) {
         case "give":
            return "corespawners.give";
         case "booster":
            return "corespawners.booster.give";
         case "list":
            return "corespawners.list";
         case "economies":
         case "economias":
            return "corespawners.economies";
         case "reload":
            return "corespawners.reload";
         default:
            return null;
      }
   }

   private void top(CommandSender sender, String[] args) {
      String cat = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "stack";
      if (cat.equals("vendas")) {
         cat = "sales";
      } else if (cat.equals("mortos") || cat.equals("mobs")) {
         cat = "kills";
      }

      if (!StatsManager.isCategory(cat)) {
         this.plugin.messages().send(sender, "top.usage");
      } else {
         StatsManager st = this.plugin.stats();
         this.plugin.messages().send(sender, "top.header", Text.vars("category", this.plugin.messages().text("top.categories." + cat)));
         List<StatsManager.Entry> list = st.top(cat);
         if (list.isEmpty()) {
            this.plugin.messages().send(sender, "top.empty");
         }

         int pos = 1;

         for(StatsManager.Entry e : list) {
            this.plugin.messages().send(sender, "top.line", Text.vars("pos", String.valueOf(pos++), "name", e.name, "value", Amounts.letter(e.value)));
         }

         if (sender instanceof Player) {
            Player p = (Player)sender;
            int mine = st.position(cat, p.getUniqueId());
            if (mine > 0) {
               this.plugin.messages().send(sender, "top.you", Text.vars("pos", String.valueOf(mine), "value", Amounts.letter(st.valueOf(cat, p.getUniqueId()))));
            }
         }

      }
   }

   private void debug(CommandSender sender) {
      SimpleDateFormat day = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss");
      SimpleDateFormat hour = new SimpleDateFormat("HH:mm:ss");
      BuildInfo b = this.plugin.buildInfo();
      long now = System.currentTimeMillis();
      this.plugin.messages().send(sender, "debug.header");
      this.plugin.messages().send(sender, "debug.build", Text.vars("version", b.version, "built", b.built));
      this.plugin.messages().send(sender, "debug.jar", Text.vars("name", b.jarName, "sha", b.jarSha, "size", b.jarSize < 0L ? "?" : Amounts.number((double)b.jarSize / (double)1024.0F) + " KB", "modified", b.jarModified < 0L ? "?" : day.format(new Date(b.jarModified))));
      this.plugin.messages().send(sender, "debug.path", Text.vars("path", b.jarPath));
      this.plugin.messages().send(sender, "debug.server", Text.vars("server", Bukkit.getVersion(), "java", System.getProperty("java.version", "?")));
      this.plugin.messages().send(sender, "debug.uptime", Text.vars("time", Text.duration((now - this.plugin.startedAt()) / 1000L)));
      long[] g = this.plugin.spawners().globalTotals();
      this.plugin.messages().send(sender, "debug.spawners", Text.vars("blocks", Amounts.number((double)this.plugin.spawners().count()), "stack", Amounts.number((double)g[0]), "mobs", Amounts.number((double)g[1]), "types", String.valueOf(this.plugin.types().all().size())));
      this.plugin.messages().send(sender, "debug.database", Text.vars("type", this.plugin.database().describe(), "dirty", String.valueOf(this.plugin.spawners().dirtyCount()), "deleted", String.valueOf(this.plugin.spawners().deletedCount()), "stats", String.valueOf(this.plugin.stats().dirtyCount()), "queued", String.valueOf(this.plugin.dbQueued()), "active", String.valueOf(this.plugin.dbActive())));
      if (this.plugin.lastFlushAt() == 0L) {
         this.plugin.messages().send(sender, "debug.last-write-none");
      } else {
         String err = this.plugin.lastFlushError();
         this.plugin.messages().send(sender, err == null ? "debug.last-write" : "debug.last-write-error", Text.vars("ago", Text.duration((now - this.plugin.lastFlushAt()) / 1000L), "ms", String.valueOf(this.plugin.lastFlushMs()), "items", String.valueOf(this.plugin.lastFlushItems()), "error", err == null ? "" : err));
      }

      EconomyProvider d = this.plugin.economy().defaultProvider();
      this.plugin.messages().send(sender, "debug.economy", Text.vars("count", String.valueOf(this.plugin.economy().all().size()), "default", d == null ? "-" : d.id()));
      this.plugin.messages().send(sender, "debug.hooks", Text.vars("papi", this.plugin.messages().on(this.plugin.papiRegistered()), "protection", this.plugin.messages().on(this.plugin.getConfig().getBoolean("protection.enabled", true))));
      List<RecentErrors.Item> errors = this.plugin.recentErrors().recent();
      if (errors.isEmpty()) {
         this.plugin.messages().send(sender, "debug.no-errors");
      } else {
         this.plugin.messages().send(sender, "debug.errors-header", Text.vars("count", String.valueOf(errors.size())));
         int shown = 0;

         for(RecentErrors.Item it : errors) {
            if (shown++ >= 8) {
               break;
            }

            this.plugin.messages().send(sender, "debug.error-line", Text.vars("time", hour.format(new Date(it.time)), "level", it.level.getName(), "text", it.text));
         }

      }
   }

   private void give(CommandSender sender, String[] args) {
      if (args.length < 3) {
         this.plugin.messages().send(sender, "general.help");
      } else {
         Player target = Bukkit.getPlayerExact(args[1]);
         if (target == null) {
            this.plugin.messages().send(sender, "general.player-not-found", Text.vars("player", args[1]));
         } else {
            SpawnerType t = this.plugin.types().get(args[2]);
            if (t == null) {
               this.plugin.messages().send(sender, "give.type-not-found", Text.vars("list", String.join(", ", this.plugin.types().ids())));
            } else {
               int amount = this.parse(sender, args, 3, 1);
               int stack = this.parse(sender, args, 4, 1);
               if (amount >= 1 && stack >= 1) {
                  ItemStack item = this.plugin.createItem(t, stack, amount, false);

                  for(ItemStack left : target.getInventory().addItem(new ItemStack[]{item}).values()) {
                     target.getWorld().dropItemNaturally(target.getLocation(), left);
                  }

                  this.plugin.messages().send(sender, "give.given", Text.vars("amount", String.valueOf(amount), "type", Text.color(t.display), "stack", String.valueOf(stack), "player", target.getName()));
                  this.plugin.messages().send(target, "give.received", Text.vars("amount", String.valueOf(amount), "type", Text.color(t.display)));
               }
            }
         }
      }
   }

   private void booster(CommandSender sender, String[] args) {
      if (args.length < 3) {
         this.plugin.messages().send(sender, "general.help");
      } else {
         Player target = Bukkit.getPlayerExact(args[1]);
         if (target == null) {
            this.plugin.messages().send(sender, "general.player-not-found", Text.vars("player", args[1]));
         } else {
            BoosterType b = this.plugin.boosters().get(args[2]);
            if (b == null) {
               this.plugin.messages().send(sender, "booster.not-found", Text.vars("list", String.join(", ", this.plugin.boosters().ids())));
            } else {
               int amount = this.parse(sender, args, 3, 1);
               if (amount >= 1) {
                  for(ItemStack left : target.getInventory().addItem(new ItemStack[]{this.plugin.boosters().createItem(b, amount)}).values()) {
                     target.getWorld().dropItemNaturally(target.getLocation(), left);
                  }

                  this.plugin.messages().send(sender, "booster.given", Text.vars("amount", String.valueOf(amount), "booster", Text.color(b.display), "player", target.getName()));
                  this.plugin.messages().send(target, "booster.received", Text.vars("amount", String.valueOf(amount), "booster", Text.color(b.display)));
               }
            }
         }
      }
   }

   private int parse(CommandSender sender, String[] args, int index, int def) {
      if (args.length <= index) {
         return def;
      } else {
         try {
            int v = Integer.parseInt(args[index]);
            if (v >= 1 && v <= 100000) {
               return v;
            } else {
               throw new NumberFormatException();
            }
         } catch (NumberFormatException var6) {
            this.plugin.messages().send(sender, "general.invalid-number", Text.vars("value", args[index]));
            return -1;
         }
      }
   }

   private void economies(CommandSender sender) {
      this.plugin.economy().rescan();
      List<EconomyProvider> all = this.plugin.economy().all();
      this.plugin.messages().send(sender, "economies.header");
      if (all.isEmpty()) {
         this.plugin.messages().send(sender, "economies.none");
      } else {
         EconomyProvider d = this.plugin.economy().defaultProvider();
         if (d != null) {
            this.plugin.messages().send(sender, "economies.default", Text.vars("name", d.id()));
         }

         for(EconomyProvider p : all) {
            this.plugin.messages().send(sender, "economies.line", Text.vars("name", p.id(), "source", p.source(), "state", this.plugin.messages().text(p.isAvailable() ? "economies.available" : "economies.unavailable")));
         }

      }
   }

   public List onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
      List<String> out = new ArrayList();
      boolean admin = sender.hasPermission("corespawners.admin");
      if (args.length == 1) {
         for(String s : new String[]{"give", "booster", "list", "economies", "reload", "top", "debug", "help"}) {
            String node = this.nodeOf(s);
            boolean allowed = s.equals("top") ? sender.hasPermission("corespawners.top") : (s.equals("debug") ? sender.hasPermission("corespawners.debug") : (node != null ? sender.hasPermission(node) : admin));
            if (allowed && s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
               out.add(s);
            }
         }

         return out;
      } else if (args.length == 2 && args[0].equalsIgnoreCase("top") && sender.hasPermission("corespawners.top")) {
         for(String c : new String[]{"stack", "kills", "sales"}) {
            if (c.startsWith(args[1].toLowerCase(Locale.ROOT))) {
               out.add(c);
            }
         }

         return out;
      } else if (!admin) {
         return out;
      } else {
         if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("booster"))) {
            for(Player p : Bukkit.getOnlinePlayers()) {
               if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                  out.add(p.getName());
               }
            }
         } else if (args.length == 3 && args[0].equalsIgnoreCase("booster")) {
            for(String id : this.plugin.boosters().ids()) {
               if (id.startsWith(args[2].toLowerCase(Locale.ROOT))) {
                  out.add(id);
               }
            }
         } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            for(String id : this.plugin.types().ids()) {
               if (id.startsWith(args[2].toLowerCase(Locale.ROOT))) {
                  out.add(id);
               }
            }
         }

         return out;
      }
   }
}
