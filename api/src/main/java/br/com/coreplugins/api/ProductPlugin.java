package br.com.coreplugins.api;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;

public abstract class ProductPlugin {
   public static final String LOADER_CLASSLOADER_PREFIX = "br.com.coreplugins.loader";
   private static final Map<Class<?>, ProductPlugin> INSTANCES = new ConcurrentHashMap<>();
   private JavaPlugin loader;
   private PluginDescriptionFile description;
   private File dataFolder;
   private Logger logger;
   private Map<String, PluginCommand> commands = Collections.emptyMap();
   private final List<Listener> listeners = new ArrayList<>();
   private File configFile;
   private FileConfiguration config;
   private volatile boolean enabled;

   public void onLoad() {
   }

   public void onEnable() {
   }

   public void onDisable() {
   }

   public final void attach(JavaPlugin loader, PluginDescriptionFile description, File dataFolder, Map<String, PluginCommand> commands) {
      if (this.loader != null) {
         throw new IllegalStateException("Produto jÃ¡ anexado ao loader");
      } else {
         this.loader = loader;
         this.description = description;
         this.dataFolder = dataFolder;
         this.commands = new HashMap<>(commands);
         this.logger = new ProductLogger(description.getName(), loader.getLogger());
         INSTANCES.put(this.getClass(), this);
      }
   }

   public final void markEnabled(boolean enabled) {
      this.enabled = enabled;
   }

   public final void releaseResources() {
      for(Listener l : this.listeners) {
         HandlerList.unregisterAll(l);
      }

      this.listeners.clear();
      INSTANCES.remove(this.getClass());
   }

   public final JavaPlugin getLoader() {
      return this.loader;
   }

   public final File getDataFolder() {
      return this.dataFolder;
   }

   public final Logger getLogger() {
      return this.logger;
   }

   public final Server getServer() {
      return Bukkit.getServer();
   }

   public final String getName() {
      return this.description.getName();
   }

   public final String getVersion() {
      return this.description.getVersion();
   }

   public final PluginDescriptionFile getDescription() {
      return this.description;
   }

   public final boolean isEnabled() {
      return this.enabled;
   }

   public final PluginCommand getCommand(String name) {
      return (PluginCommand)this.commands.get(name.toLowerCase(Locale.ROOT));
   }

   public final void registerEvents(Listener listener) {
      Bukkit.getPluginManager().registerEvents(listener, this.loader);
      this.listeners.add(listener);
   }

   public final boolean isLoadedByLoader() {
      String cl = this.getClass().getClassLoader().getClass().getName();
      return cl.startsWith("br.com.coreplugins.loader");
   }

   @SuppressWarnings("unchecked") public static <T extends ProductPlugin> T getPlugin(Class<T> type) {
      T p = (T) INSTANCES.get(type);
      if (p == null) {
         throw new IllegalStateException(type.getName() + " nÃ£o estÃ¡ carregado");
      } else {
         return p;
      }
   }

   public FileConfiguration getConfig() {
      if (this.config == null) {
         this.reloadConfig();
      }

      return this.config;
   }

   public void reloadConfig() {
      this.configFile = new File(this.dataFolder, "config.yml");
      this.config = YamlConfiguration.loadConfiguration(this.configFile);
      InputStream def = this.getResource("config.yml");
      if (def != null) {
         try {
            this.config.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(def, StandardCharsets.UTF_8)));
         } finally {
            try {
               def.close();
            } catch (IOException var8) {
            }

         }
      }

   }

   public void saveConfig() {
      try {
         this.getConfig().save(this.configFile);
      } catch (IOException e) {
         this.logger.log(Level.SEVERE, "NÃ£o foi possÃ­vel salvar " + this.configFile, e);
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
               throw new IllegalArgumentException("Resource '" + path + "' nÃ£o existe no jar do produto");
            } else {
               File parent = out.getParentFile();
               if (parent != null && !parent.exists() && !parent.mkdirs()) {
                  throw new IllegalStateException("NÃ£o foi possÃ­vel criar " + parent);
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
                     this.logger.log(Level.SEVERE, "NÃ£o foi possÃ­vel salvar " + out, e);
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
