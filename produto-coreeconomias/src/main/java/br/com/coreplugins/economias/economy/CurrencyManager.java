package br.com.coreplugins.economias.economy;

import br.com.coreplugins.economias.EconomiasProduct;
import br.com.coreplugins.economias.command.CurrencyCommand;
import br.com.coreplugins.economias.util.Yml;
import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;

public final class CurrencyManager {
   private static final String PLAYER_PACK = "coreeconomias.player";
   private static final List<String> PLAYER_ACTIONS = Arrays.asList("use", "look", "pay", "top");
   private static final List<String> ADMIN_ACTIONS = Arrays.asList("add", "remove", "set", "forceupdate");
   private final EconomiasProduct plugin;
   private final Map<String, Currency> currencies = new LinkedHashMap<>();
   private final List<CurrencyCommand> commands = new ArrayList<>();
   private final List<String> permissions = new ArrayList<>();

   public CurrencyManager(EconomiasProduct plugin) {
      this.plugin = plugin;
   }

   public void load() {
      this.currencies.clear();
      File dir = new File(this.plugin.getDataFolder(), "economies");
      if (!dir.isDirectory() && !dir.mkdirs()) {
         this.plugin.getLogger().warning("Não foi possível criar a pasta economies/.");
      } else {
         File[] files = dir.listFiles();
         if (files != null) {
            Arrays.sort(files, new Comparator<File>() {
               public int compare(File a, File b) {
                  return a.getName().compareToIgnoreCase(b.getName());
               }
            });

            for(File f : files) {
               String fileName = f.getName();
               if (f.isFile() && fileName.toLowerCase(Locale.ROOT).endsWith(".yml")) {
                  String id = fileName.substring(0, fileName.length() - 4).toLowerCase(Locale.ROOT);

                  try {
                     this.currencies.put(id, new Currency(id, Yml.load(f)));
                  } catch (Exception e) {
                     this.plugin.getLogger().warning("Economia '" + id + "' ignorada: " + e.getMessage());
                  }
               }
            }

            if (this.currencies.isEmpty()) {
               this.plugin.getLogger().warning("Nenhuma economia encontrada em economies/.");
            }

         }
      }
   }

   public void registerAll() {
      CommandMap map = this.commandMap();

      for(Currency c : this.currencies.values()) {
         this.registerPermissions(c);
         if (map != null) {
            CurrencyCommand cmd = new CurrencyCommand(this.plugin, c);
            map.register("economias", cmd);
            this.commands.add(cmd);
         }
      }

      if (map == null) {
         this.plugin.getLogger().severe("CommandMap não encontrado: os comandos das economias não foram registrados.");
      }

      this.syncCommands();
   }

   public void unregisterAll() {
      CommandMap map = this.commandMap();
      if (map != null) {
         for(CurrencyCommand cmd : this.commands) {
            try {
               Field f = SimpleCommandMap.class.getDeclaredField("knownCommands");
               f.setAccessible(true);
               Map<?, ?> known = (Map<?, ?>)f.get(map);
               Iterator<? extends Map.Entry<?, ?>> it = known.entrySet().iterator();

               while(it.hasNext()) {
                  if (it.next().getValue() == cmd) {
                     it.remove();
                  }
               }
            } catch (Exception e) {
               this.plugin.getLogger().warning("Não foi possível remover o comando /" + cmd.getName() + ": " + e.getMessage());
            }

            cmd.unregister(map);
         }
      }

      this.commands.clear();
      Permission star = Bukkit.getPluginManager().getPermission("coreeconomias.*");
      Permission players = Bukkit.getPluginManager().getPermission("coreeconomias.player");

      for(String node : this.permissions) {
         if (star != null) {
            star.getChildren().remove(node);
         }

         if (players != null) {
            players.getChildren().remove(node);
         }

         Bukkit.getPluginManager().removePermission(node);
      }

      if (star != null) {
         star.recalculatePermissibles();
      }

      if (players != null) {
         players.recalculatePermissibles();
      }

      this.permissions.clear();
      this.syncCommands();
   }

   public void reload() {
      this.unregisterAll();
      this.load();
      this.registerAll();
   }

   public Currency get(String id) {
      return id == null ? null : (Currency)this.currencies.get(id.toLowerCase(Locale.ROOT));
   }

   public Collection<Currency> all() {
      return Collections.unmodifiableCollection(this.currencies.values());
   }

   private void registerPermissions(Currency c) {
      String all = "coreeconomias." + c.getId() + ".*";
      Permission parent = Bukkit.getPluginManager().getPermission(all);
      if (parent == null) {
         parent = new Permission(all, "Todas as permissões da economia " + c.getId(), PermissionDefault.OP);
         Bukkit.getPluginManager().addPermission(parent);
         this.permissions.add(all);
      }

      String pack = "coreeconomias." + c.getId() + ".player";
      Permission packPerm = Bukkit.getPluginManager().getPermission(pack);
      if (packPerm == null) {
         packPerm = new Permission(pack, "Comandos de jogador da economia " + c.getId() + " (use, look, pay, top)", PermissionDefault.FALSE);
         Bukkit.getPluginManager().addPermission(packPerm);
         this.permissions.add(pack);
      }

      for(String action : PLAYER_ACTIONS) {
         String node = "coreeconomias." + c.getId() + "." + action;
         this.addPermission(node, PermissionDefault.FALSE, all);
         Permission perm = Bukkit.getPluginManager().getPermission(node);
         if (perm != null) {
            perm.addParent(pack, true);
         }
      }

      for(String action : ADMIN_ACTIONS) {
         this.addPermission("coreeconomias." + c.getId() + "." + action, PermissionDefault.OP, all);
      }

      packPerm.addParent("coreeconomias.player", true);
      parent.addParent("coreeconomias.*", true);
      packPerm.recalculatePermissibles();
      parent.recalculatePermissibles();
   }

   private void addPermission(String node, PermissionDefault def, String parentNode) {
      Permission perm = Bukkit.getPluginManager().getPermission(node);
      if (perm == null) {
         perm = new Permission(node, def);
         Bukkit.getPluginManager().addPermission(perm);
         this.permissions.add(node);
      }

      perm.addParent(parentNode, true);
   }

   public boolean commandNameTaken(String name, String selfId) {
      CommandMap map = this.commandMap();
      if (map == null) {
         return false;
      } else {
         Command existing = map.getCommand(name.toLowerCase(Locale.ROOT));
         if (existing == null) {
            return false;
         } else {
            return !(existing instanceof CurrencyCommand) || !((CurrencyCommand)existing).currencyId().equals(selfId);
         }
      }
   }

   private CommandMap commandMap() {
      Object server = Bukkit.getServer();

      try {
         return (CommandMap)server.getClass().getMethod("getCommandMap").invoke(server);
      } catch (Exception var4) {
         try {
            Field f = server.getClass().getDeclaredField("commandMap");
            f.setAccessible(true);
            return (CommandMap)f.get(server);
         } catch (Exception var3) {
            return null;
         }
      }
   }

   private void syncCommands() {
      try {
         Object server = Bukkit.getServer();
         server.getClass().getMethod("syncCommands").invoke(server);
      } catch (Exception var2) {
      }

   }
}
