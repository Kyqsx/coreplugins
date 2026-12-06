package br.com.coreplugins.loader.product;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.SimpleCommandMap;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;

final class CommandRegistrar {
   private CommandRegistrar() {
   }

   static Map<String, PluginCommand> register(Plugin owner, PluginDescriptionFile desc) throws ReflectiveOperationException {
      Map<String, PluginCommand> result = new HashMap();
      Map<String, Map<String, Object>> declared = desc.getCommands();
      if (declared != null && !declared.isEmpty()) {
         CommandMap map = commandMap();
         Constructor<PluginCommand> ctor = PluginCommand.class.getDeclaredConstructor(String.class, Plugin.class);
         ctor.setAccessible(true);

         for(Map.Entry e : declared.entrySet()) {
            String name = (String)e.getKey();
            Map<String, Object> meta = (Map)e.getValue();
            PluginCommand cmd = (PluginCommand)ctor.newInstance(name, owner);
            if (meta != null) {
               Object description = meta.get("description");
               if (description != null) {
                  cmd.setDescription(description.toString());
               }

               Object usage = meta.get("usage");
               if (usage != null) {
                  cmd.setUsage(usage.toString());
               }

               Object permission = meta.get("permission");
               if (permission != null) {
                  cmd.setPermission(permission.toString());
               }

               Object permMessage = meta.get("permission-message");
               if (permMessage != null) {
                  cmd.setPermissionMessage(permMessage.toString());
               }

               cmd.setAliases(aliases(meta.get("aliases")));
            }

            map.register(desc.getName().toLowerCase(Locale.ROOT), cmd);
            result.put(name.toLowerCase(Locale.ROOT), cmd);
         }

         return result;
      } else {
         return result;
      }
   }

   static void unregister(Collection<PluginCommand> commands) {
      if (!commands.isEmpty()) {
         try {
            CommandMap map = commandMap();
            Map<String, Command> known = knownCommands(map);

            for(PluginCommand cmd : commands) {
               if (known != null) {
                  Iterator<Map.Entry<String, Command>> it = known.entrySet().iterator();

                  while(it.hasNext()) {
                     if (((Map.Entry)it.next()).getValue() == cmd) {
                        it.remove();
                     }
                  }
               }

               cmd.unregister(map);
            }
         } catch (ReflectiveOperationException var6) {
         }

      }
   }

   private static List aliases(Object raw) {
      if (raw == null) {
         return Collections.emptyList();
      } else {
         List<String> out = new ArrayList();
         if (raw instanceof Collection) {
            for(Object o : (Collection)raw) {
               out.add(String.valueOf(o));
            }
         } else {
            out.add(raw.toString());
         }

         return out;
      }
   }

   private static CommandMap commandMap() throws ReflectiveOperationException {
      Object server = Bukkit.getServer();
      Method m = server.getClass().getMethod("getCommandMap");
      return (CommandMap)m.invoke(server);
   }

   private static Map knownCommands(CommandMap map) throws ReflectiveOperationException {
      try {
         Method m = map.getClass().getMethod("getKnownCommands");
         return (Map)m.invoke(map);
      } catch (NoSuchMethodException var3) {
         Field f = SimpleCommandMap.class.getDeclaredField("knownCommands");
         f.setAccessible(true);
         return (Map)f.get(map);
      }
   }
}
