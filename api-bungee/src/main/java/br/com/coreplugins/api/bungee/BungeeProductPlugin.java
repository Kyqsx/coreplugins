package br.com.coreplugins.api.bungee;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.md_5.bungee.api.ProxyServer;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.plugin.PluginDescription;
import net.md_5.bungee.api.scheduler.ScheduledTask;
import net.md_5.bungee.config.Configuration;
import net.md_5.bungee.config.ConfigurationProvider;
import net.md_5.bungee.config.YamlConfiguration;

public abstract class BungeeProductPlugin {
   private static final Map<Class<?>, BungeeProductPlugin> INSTANCES = new ConcurrentHashMap<>();
   private Plugin loader;
   private PluginDescription description;
   private File dataFolder;
   private Logger logger;
   private final List<Command> commands = new CopyOnWriteArrayList<>();
   private final List<Listener> listeners = new CopyOnWriteArrayList<>();
   private final List<ScheduledTask> tasks = new CopyOnWriteArrayList<>();
   private File configFile;
   private Configuration config;
   private volatile boolean enabled;

   public void onLoad() {
   }

   public void onEnable() {
   }

   public void onDisable() {
   }

   public final void attach(Plugin loader, PluginDescription description, File dataFolder) {
      if (this.loader != null) {
         throw new IllegalStateException("Produto jÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â¡ anexado ao loader");
      } else {
         this.loader = loader;
         this.description = description;
         this.dataFolder = dataFolder;
         this.logger = new ProductLogger(description.getName(), loader.getLogger());
         INSTANCES.put(this.getClass(), this);
      }
   }

   public final void markEnabled(boolean enabled) {
      this.enabled = enabled;
   }

   public final void releaseResources() {
      ProxyServer proxy = ProxyServer.getInstance();

      for(ScheduledTask t : new ArrayList<ScheduledTask>(this.tasks)) {
         t.cancel();
      }

      this.tasks.clear();

      for(Command c : this.commands) {
         proxy.getPluginManager().unregisterCommand(c);
      }

      this.commands.clear();

      for(Listener l : this.listeners) {
         proxy.getPluginManager().unregisterListener(l);
      }

      this.listeners.clear();
      INSTANCES.remove(this.getClass());
   }

   public final Plugin getLoader() {
      return this.loader;
   }

   public final ProxyServer getProxy() {
      return ProxyServer.getInstance();
   }

   public final File getDataFolder() {
      return this.dataFolder;
   }

   public final Logger getLogger() {
      return this.logger;
   }

   public final PluginDescription getDescription() {
      return this.description;
   }

   public final String getName() {
      return this.description.getName();
   }

   public final String getVersion() {
      return this.description.getVersion();
   }

   public final boolean isEnabled() {
      return this.enabled;
   }

   @SuppressWarnings("unchecked") public static <T extends BungeeProductPlugin> T getPlugin(Class<T> type) {
      T p = (T) INSTANCES.get(type);
      if (p == null) {
         throw new IllegalStateException(type.getName() + " nÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â£o estÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â¡ carregado");
      } else {
         return p;
      }
   }

   public final void registerCommand(Command command) {
      this.getProxy().getPluginManager().registerCommand(this.loader, command);
      this.commands.add(command);
   }

   public final void registerListener(Listener listener) {
      this.getProxy().getPluginManager().registerListener(this.loader, listener);
      this.listeners.add(listener);
   }

   public final ScheduledTask runAsync(Runnable task) {
      AtomicReference<ScheduledTask> self = new AtomicReference();
      ScheduledTask t = this.getProxy().getScheduler().runAsync(this.loader, this.oneShot(task, self));
      self.set(t);
      this.tasks.add(t);
      return t;
   }

   public final ScheduledTask schedule(Runnable task, long delay, TimeUnit unit) {
      AtomicReference<ScheduledTask> self = new AtomicReference();
      ScheduledTask t = this.getProxy().getScheduler().schedule(this.loader, this.oneShot(task, self), delay, unit);
      self.set(t);
      this.tasks.add(t);
      return t;
   }

   public final ScheduledTask schedule(Runnable task, long delay, long period, TimeUnit unit) {
      ScheduledTask t = this.getProxy().getScheduler().schedule(this.loader, task, delay, period, unit);
      this.tasks.add(t);
      return t;
   }

   public final void cancel(ScheduledTask task) {
      task.cancel();
      this.tasks.remove(task);
   }

   private Runnable oneShot(final Runnable task, final AtomicReference self) {
      return new Runnable() {
         public void run() {
            try {
               task.run();
            } finally {
               ScheduledTask me = (ScheduledTask)self.get();
               if (me != null) {
                  BungeeProductPlugin.this.tasks.remove(me);
               }

            }

         }
      };
   }

   public Configuration getConfig() {
      if (this.config == null) {
         this.reloadConfig();
      }

      return this.config;
   }

   public void reloadConfig() {
      this.configFile = new File(this.dataFolder, "config.yml");
      ConfigurationProvider provider = ConfigurationProvider.getProvider(YamlConfiguration.class);

      try {
         Configuration defaults = null;
         InputStream def = this.getResource("config.yml");
         if (def != null) {
            try {
               defaults = provider.load(def);
            } finally {
               def.close();
            }
         }

         if (this.configFile.isFile()) {
            this.config = defaults == null ? provider.load(this.configFile) : provider.load(this.configFile, defaults);
         } else {
            this.config = defaults != null ? defaults : new Configuration();
         }
      } catch (IOException e) {
         this.logger.log(Level.SEVERE, "NÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â£o foi possÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â­vel ler " + this.configFile, e);
         this.config = new Configuration();
      }

   }

   public void saveConfig() {
      try {
         ConfigurationProvider.getProvider(YamlConfiguration.class).save(this.getConfig(), this.configFile);
      } catch (IOException e) {
         this.logger.log(Level.SEVERE, "NÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â£o foi possÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â­vel salvar " + this.configFile, e);
      }

   }

   public void saveDefaultConfig() {
      if (!(new File(this.dataFolder, "config.yml")).exists()) {
         this.saveResource("config.yml", false);
      }

   }

   public InputStream getResource(String path) {
      return this.getClass().getClassLoader().getResourceAsStream(path);
   }

   public void saveResource(String path, boolean replace) {
      if (path != null && !path.isEmpty()) {
         path = path.replace('\\', '/');
         File out = new File(this.dataFolder, path);

         try {
            if (!out.getCanonicalPath().startsWith(this.dataFolder.getCanonicalPath() + File.separator)) {
               throw new IllegalArgumentException("path fora da pasta de dados: " + path);
            }
         } catch (IOException e) {
            throw new IllegalArgumentException(e);
         }

         if (!out.exists() || replace) {
            InputStream in = this.getResource(path);
            if (in == null) {
               throw new IllegalArgumentException("Resource '" + path + "' nÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â£o existe no jar do produto");
            } else {
               File parent = out.getParentFile();
               if (parent != null && !parent.exists() && !parent.mkdirs()) {
                  throw new IllegalStateException("NÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â£o foi possÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â­vel criar " + parent);
               } else {
                  try {
                     OutputStream os = new FileOutputStream(out);

                     try {
                        byte[] buf = new byte[8192];

                        int n;
                        while((n = in.read(buf)) > 0) {
                           os.write(buf, 0, n);
                        }
                     } finally {
                        os.close();
                        in.close();
                     }
                  } catch (IOException e) {
                     this.logger.log(Level.SEVERE, "NÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â£o foi possÃƒÆ’Ã†â€™Ãƒâ€šÃ‚Â­vel salvar " + out, e);
                  }

               }
            }
         }
      } else {
         throw new IllegalArgumentException("path vazio");
      }
   }

   private static final class ProductLogger extends Logger {
      ProductLogger(String name, Logger parent) {
         super(name, (String)null);
         this.setParent(parent);
         this.setLevel(Level.ALL);
      }
   }
}
