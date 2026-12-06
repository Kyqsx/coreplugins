package br.com.coreplugins.api.velocity;

import com.velocitypowered.api.command.BrigadierCommand;
import com.velocitypowered.api.command.Command;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import com.velocitypowered.api.scheduler.Scheduler;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public abstract class VelocityProductPlugin {
   private static final Map<Class<?>, VelocityProductPlugin> INSTANCES = new ConcurrentHashMap<>();
   private Object loader;
   private ProxyServer server;
   private String id;
   private String name;
   private String version;
   private File dataFolder;
   private Logger logger;
   private final List<Object> listeners = new CopyOnWriteArrayList<>();
   private final List<CommandMeta> commands = new CopyOnWriteArrayList<>();
   private final List<ScheduledTask> tasks = new CopyOnWriteArrayList<>();
   private volatile boolean enabled;

   public void onLoad() {
   }

   public void onEnable() {
   }

   public void onDisable() {
   }

   public final void attach(Object loader, ProxyServer server, String id, String name, String version, File dataFolder) {
      if (this.loader != null) {
         throw new IllegalStateException("Produto jÃƒÆ’Ã‚Â¡ anexado ao loader");
      } else {
         this.loader = loader;
         this.server = server;
         this.id = id;
         this.name = name;
         this.version = version;
         this.dataFolder = dataFolder;
         this.logger = LoggerFactory.getLogger(name);
         INSTANCES.put(this.getClass(), this);
      }
   }

   public final void markEnabled(boolean enabled) {
      this.enabled = enabled;
   }

   public final void releaseResources() {
      for(ScheduledTask t : new ArrayList<ScheduledTask>(this.tasks)) {
         t.cancel();
      }

      this.tasks.clear();
      CommandManager cm = this.server.getCommandManager();

      for(CommandMeta meta : this.commands) {
         cm.unregister(meta);
      }

      this.commands.clear();

      for(Object l : this.listeners) {
         this.server.getEventManager().unregisterListener(this.loader, l);
      }

      this.listeners.clear();
      INSTANCES.remove(this.getClass());
   }

   public final Object getLoader() {
      return this.loader;
   }

   public final ProxyServer getServer() {
      return this.server;
   }

   public final Logger getLogger() {
      return this.logger;
   }

   public final File getDataFolder() {
      return this.dataFolder;
   }

   public final Path getDataDirectory() {
      return this.dataFolder.toPath();
   }

   public final String getId() {
      return this.id;
   }

   public final String getName() {
      return this.name;
   }

   public final String getVersion() {
      return this.version;
   }

   public final boolean isEnabled() {
      return this.enabled;
   }

   @SuppressWarnings("unchecked") public static <T extends VelocityProductPlugin> T getPlugin(Class<T> type) {
      T p = (T) INSTANCES.get(type);
      if (p == null) {
         throw new IllegalStateException(type.getName() + " nÃƒÆ’Ã‚Â£o estÃƒÆ’Ã‚Â¡ carregado");
      } else {
         return p;
      }
   }

   public final void registerListener(Object listener) {
      this.server.getEventManager().register(this.loader, listener);
      this.listeners.add(listener);
   }

   public final CommandMeta registerCommand(String name, Command command, String... aliases) {
      CommandMeta meta = this.server.getCommandManager().metaBuilder(name).aliases(aliases).plugin(this.loader).build();
      this.server.getCommandManager().register(meta, command);
      this.commands.add(meta);
      return meta;
   }

   public final CommandMeta registerCommand(BrigadierCommand command) {
      CommandMeta meta = this.server.getCommandManager().metaBuilder(command).plugin(this.loader).build();
      this.server.getCommandManager().register(meta, command);
      this.commands.add(meta);
      return meta;
   }

   public final ScheduledTask runAsync(Runnable task) {
      return this.track(task, 0L, 0L, (TimeUnit)null, false);
   }

   public final ScheduledTask schedule(Runnable task, long delay, TimeUnit unit) {
      return this.track(task, delay, 0L, unit, false);
   }

   public final ScheduledTask scheduleRepeating(Runnable task, long delay, long period, TimeUnit unit) {
      return this.track(task, delay, period, unit, true);
   }

   public final void cancel(ScheduledTask task) {
      task.cancel();
      this.tasks.remove(task);
   }

   private ScheduledTask track(final Runnable task, long delay, long period, TimeUnit unit, boolean repeating) {
      final AtomicReference<ScheduledTask> self = new AtomicReference();
      Runnable body = repeating ? task : new Runnable() {
         public void run() {
            try {
               task.run();
            } finally {
               ScheduledTask me = (ScheduledTask)self.get();
               if (me != null) {
                  VelocityProductPlugin.this.tasks.remove(me);
               }

            }

         }
      };
      Scheduler.TaskBuilder b = this.server.getScheduler().buildTask(this.loader, body);
      if (unit != null) {
         b.delay(delay, unit);
         if (repeating) {
            b.repeat(period, unit);
         }
      }

      ScheduledTask t = b.schedule();
      self.set(t);
      this.tasks.add(t);
      return t;
   }

   public InputStream getResource(String path) {
      return this.getClass().getClassLoader().getResourceAsStream(path);
   }

   public void saveResource(String path, boolean replace) {
      if (path != null && !path.isEmpty()) {
         path = path.replace('\\', '/');
         File out = new File(this.dataFolder, path);

         try {
            String var10000 = out.getCanonicalPath();
            String var10001 = this.dataFolder.getCanonicalPath();
            if (!var10000.startsWith(var10001 + File.separator)) {
               throw new IllegalArgumentException("path fora da pasta de dados: " + path);
            }
         } catch (IOException e) {
            throw new IllegalArgumentException(e);
         }

         if (!out.exists() || replace) {
            try {
               InputStream in = this.getResource(path);

               try {
                  if (in == null) {
                     throw new IllegalArgumentException("Resource '" + path + "' nÃƒÆ’Ã‚Â£o existe no jar do produto");
                  }

                  Files.createDirectories(out.toPath().getParent());
                  Files.copy(in, out.toPath(), new CopyOption[]{StandardCopyOption.REPLACE_EXISTING});
               } catch (Throwable var9) {
                  if (in != null) {
                     try {
                        in.close();
                     } catch (Throwable var7) {
                        var9.addSuppressed(var7);
                     }
                  }

                  throw var9;
               }

               if (in != null) {
                  in.close();
               }
            } catch (IOException e) {
               this.logger.error("NÃƒÆ’Ã‚Â£o foi possÃƒÆ’Ã‚Â­vel salvar {}", out, e);
            }

         }
      } else {
         throw new IllegalArgumentException("path vazio");
      }
   }
}
