package br.com.coreplugins.economias.command;

import br.com.coreplugins.economias.EconomiasProduct;
import br.com.coreplugins.economias.economy.Currency;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class MainCommand implements CommandExecutor, TabCompleter {
   private final EconomiasProduct plugin;

   public MainCommand(EconomiasProduct plugin) {
      this.plugin = plugin;
   }

   private static boolean isAdmin(CommandSender s) {
      return s.hasPermission("coreeconomias.admin");
   }

   private static boolean canMenu(CommandSender s) {
      return s.hasPermission("coreeconomias.menu") || isAdmin(s);
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
      boolean player = sender instanceof Player;
      if (!sub.equals("menu") && (!sub.isEmpty() || !player || !canMenu(sender))) {
         if (!isAdmin(sender)) {
            this.plugin.getMessages().send(sender, "permission");
            return true;
         } else {
            if (sub.equals("reload")) {
               this.plugin.reloadAll();
               this.plugin.getMessages().send(sender, "reloaded");
            } else if (sub.equals("list")) {
               this.plugin.getMessages().send(sender, "list-header");

               for(Currency c : this.plugin.getCurrencies().all()) {
                  this.plugin.getMessages().send(sender, "list-line", "id", c.getId(), "command", c.getCommandName(), "format", c.getFormat().name());
               }
            } else {
               this.plugin.getMessages().send(sender, "help");
            }

            return true;
         }
      } else {
         if (!canMenu(sender)) {
            this.plugin.getMessages().send(sender, "permission");
         } else if (!player) {
            this.plugin.getMessages().send(sender, "only-player");
         } else {
            this.plugin.getMenus().openMain((Player)sender, 0);
         }

         return true;
      }
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      List<String> out = new ArrayList();
      if (args.length != 1) {
         return out;
      } else {
         String last = args[0].toLowerCase(Locale.ROOT);
         List<String> options = new ArrayList();
         if (canMenu(sender)) {
            options.add("menu");
         }

         if (isAdmin(sender)) {
            options.add("list");
            options.add("reload");
            options.add("help");
         }

         for(String o : options) {
            if (o.startsWith(last)) {
               out.add(o);
            }
         }

         return out;
      }
   }
}
