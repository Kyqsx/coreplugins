package br.com.coreplugins.loader.product;

import br.com.coreplugins.api.ProductPlugin;
import br.com.coreplugins.protocol.Protocol;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;

public final class ProductManager {
   private final JavaPlugin loader;
   private final Map<String, LoadedProduct> loaded = new ConcurrentHashMap<>();
   private final Set<String> notified = new HashSet<>();
   private final InstalledProducts installed;
   private static final Map<String, String> LEGACY_FOLDERS = new HashMap<>();

   public ProductManager(JavaPlugin loader) {
      this.loader = loader;
      this.installed = new InstalledProducts(loader.getDataFolder(), loader.getDataFolder().getParentFile());
   }

   public boolean hasGeneratedFolders() {
      return this.installed.anyFolderExists();
   }

   public void reconcile(List<Protocol.Grant> grants, Map<String, byte[]> jars) {
      Set<String> granted = new HashSet();

      for(Protocol.Grant g : grants) {
         granted.add(g.getId());
      }

      for(String id : new ArrayList<String>(this.loaded.keySet())) {
         if (!granted.contains(id)) {
            this.disable(id, "licenÃ§a revogada ou expirada");
         }
      }

      for(Protocol.Grant g : grants) {
         LoadedProduct current = (LoadedProduct)this.loaded.get(g.getId());
         if (current != null) {
            if (!current.sha256.equalsIgnoreCase(g.getSha256())) {
               byte[] newJar = (byte[])jars.get(g.getId());
               if (newJar != null) {
                  this.loader.getLogger().info("Trocando " + g.getId() + " " + current.version + " -> " + g.getVersion() + " sem reiniciar o servidor.");
                  this.disable(g.getId(), "troca de versÃ£o");
                  this.enable(g, newJar);
               } else if (this.notified.add(g.getId() + ":" + g.getSha256())) {
                  this.loader.getLogger().info("VersÃ£o escolhida para " + g.getId() + ": " + g.getVersion() + " (rodando " + current.version + "). Aplique com /coreplugins reload ou reinicie o servidor.");
               }
            }
         } else {
            byte[] jar = (byte[])jars.get(g.getId());
            if (jar == null) {
               this.loader.getLogger().warning("Jar de " + g.getId() + " nÃ£o foi baixado; tentarei de novo na prÃ³xima verificaÃ§Ã£o.");
            } else {
               this.enable(g, jar);
            }
         }
      }

   }

   public boolean isLoaded(String id) {
      return this.loaded.containsKey(id);
   }

   public boolean isSameVersion(Protocol.Grant g) {
      LoadedProduct p = (LoadedProduct)this.loaded.get(g.getId());
      return p != null && p.sha256.equalsIgnoreCase(g.getSha256());
   }

   public Collection describe() {
      List<String> out = new ArrayList();

      for(LoadedProduct p : this.loaded.values()) {
         out.add(p.description.getName() + " v" + p.version + (p.plugin.isEnabled() ? "" : " (desabilitado)"));
      }

      return out;
   }

   private void enable(Protocol.Grant grant, byte[] jarBytes) {
      ProductClassLoader cl = null;
      ProductPlugin plugin = null;
      Map<String, PluginCommand> commands = new LinkedHashMap();
      List<Permission> permissions = new ArrayList();

      try {
         ProductJar jar = ProductJar.parse(jarBytes);
         byte[] yml = jar.pluginYml();
         if (yml == null) {
            throw new IllegalStateException("jar sem plugin.yml");
         }

         PluginDescriptionFile desc = new PluginDescriptionFile(new ByteArrayInputStream(yml));

         for(String dep : desc.getDepend()) {
            if (Bukkit.getPluginManager().getPlugin(dep) == null) {
               throw new IllegalStateException("depende do plugin '" + dep + "', que nÃ£o estÃ¡ instalado");
            }
         }

         cl = new ProductClassLoader(this.loader.getClass().getClassLoader(), jar, desc.getName());
         Class<?> main = Class.forName(desc.getMain(), true, cl);
         if (!ProductPlugin.class.isAssignableFrom(main)) {
            throw new IllegalStateException(desc.getMain() + " precisa estender ProductPlugin");
         }

         plugin = (ProductPlugin)main.getDeclaredConstructor().newInstance();
         File dataFolder = new File(this.loader.getDataFolder().getParentFile(), desc.getName());
         this.migrateLegacyDataFolder(dataFolder, desc.getName());
         if (!dataFolder.exists() && !dataFolder.mkdirs()) {
            throw new IllegalStateException("nÃ£o foi possÃ­vel criar " + dataFolder);
         }

         DataFolderSeeder.seed(jar, dataFolder, this.loader.getLogger());
         this.installed.add(desc.getName());
         commands.putAll(CommandRegistrar.register(this.loader, desc));

         for(Permission p : desc.getPermissions()) {
            if (Bukkit.getPluginManager().getPermission(p.getName()) == null) {
               Bukkit.getPluginManager().addPermission(p);
               permissions.add(p);
            }
         }

         plugin.attach(this.loader, desc, dataFolder, commands);
         ClassLoader previous = Thread.currentThread().getContextClassLoader();
         Thread.currentThread().setContextClassLoader(cl);

         try {
            plugin.onLoad();
            plugin.onEnable();
         } finally {
            Thread.currentThread().setContextClassLoader(previous);
         }

         plugin.markEnabled(true);
         this.bindDefaultExecutor(plugin, commands.values());
         this.loaded.put(grant.getId(), new LoadedProduct(grant.getId(), desc.getVersion(), grant.getSha256(), plugin, cl, desc, commands, permissions));
         this.loader.getLogger().info("Produto habilitado: " + desc.getName() + " v" + desc.getVersion());
      } catch (Throwable t) {
         this.loader.getLogger().log(Level.SEVERE, "Falha ao habilitar o produto '" + grant.getId() + "'", t);
         this.cleanupFailed(plugin, cl, commands.values(), permissions);
      }

   }

   private void bindDefaultExecutor(ProductPlugin plugin, Collection<PluginCommand> commands) {
      for(PluginCommand cmd : commands) {
         if (cmd.getExecutor() == this.loader && plugin instanceof CommandExecutor) {
            cmd.setExecutor((CommandExecutor)plugin);
         }

         if (cmd.getTabCompleter() == null && plugin instanceof TabCompleter) {
            cmd.setTabCompleter((TabCompleter)plugin);
         }
      }

   }

   private void cleanupFailed(ProductPlugin plugin, ProductClassLoader cl, Collection<PluginCommand> commands, List<Permission> permissions) {
      try {
         if (plugin != null && plugin.getLoader() != null) {
            plugin.markEnabled(false);
            plugin.releaseResources();
         }
      } catch (Throwable var7) {
      }

      CommandRegistrar.unregister(commands);

      for(Permission p : permissions) {
         Bukkit.getPluginManager().removePermission(p);
      }

      if (cl != null) {
         cl.close();
      }

   }

   public void disable(String id, String reason) {
      LoadedProduct p = (LoadedProduct)this.loaded.remove(id);
      if (p != null) {
         this.loader.getLogger().warning("Desabilitando " + p.description.getName() + ": " + reason);
         ClassLoader previous = Thread.currentThread().getContextClassLoader();
         Thread.currentThread().setContextClassLoader(p.classLoader);

         try {
            p.plugin.onDisable();
         } catch (Throwable t) {
            this.loader.getLogger().log(Level.SEVERE, "Erro no onDisable de " + p.description.getName(), t);
         } finally {
            Thread.currentThread().setContextClassLoader(previous);
         }

         this.cleanupFailed(p.plugin, p.classLoader, p.commands.values(), p.permissions);
      }
   }

   public void disableAll(String reason) {
      for(String id : new ArrayList<String>(this.loaded.keySet())) {
         this.disable(id, reason);
      }

   }

   private void migrateLegacyDataFolder(File dataFolder, String name) {
      String legacyName = (String)LEGACY_FOLDERS.get(name);
      if (legacyName != null && !dataFolder.exists()) {
         File legacy = new File(dataFolder.getParentFile(), legacyName);
         if (legacy.isDirectory()) {
            if (legacy.renameTo(dataFolder)) {
               this.loader.getLogger().info("Pasta de dados migrada: plugins/" + legacyName + " -> plugins/" + name);
            } else {
               this.loader.getLogger().warning("NÃ£o foi possÃ­vel renomear plugins/" + legacyName + " para plugins/" + name + ". Mova a pasta manualmente para manter a configuraÃ§Ã£o.");
            }

         }
      }
   }

   static {
      LEGACY_FOLDERS.put("coreEconomias", "kyEconomias");
   }
}
