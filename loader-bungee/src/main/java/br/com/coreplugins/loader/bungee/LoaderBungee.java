package br.com.coreplugins.loader.bungee;

import br.com.coreplugins.loader.Cancellable;
import br.com.coreplugins.loader.LoaderCore;
import br.com.coreplugins.loader.LoaderPlatform;
import java.io.File;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.TimeUnit;
import net.md_5.bungee.api.config.ListenerInfo;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.scheduler.ScheduledTask;

public final class LoaderBungee extends Plugin implements LoaderPlatform {
   private static final int FALLBACK_PORT = 25577;
   private LoaderCore core;

   public void onEnable() {
      BungeeProductManager products = new BungeeProductManager(this, this.getDataFolder().getParentFile());
      this.core = new LoaderCore(this, products);
      if (!this.core.init()) {
         this.core = null;
      } else {
         this.getProxy().getPluginManager().registerCommand(this, new LoaderCommand(this.core, "coreplugins", "", new String[]{"cpl"}));
         this.core.start();
      }
   }

   public void onDisable() {
      if (this.core != null) {
         this.core.stop();
      }

   }

   public String id() {
      return "bungee";
   }

   public String loaderVersion() {
      return this.getDescription().getVersion();
   }

   public int port() {
      for(ListenerInfo l : this.getProxy().getConfig().getListeners()) {
         SocketAddress a = l.getSocketAddress();
         if (a instanceof InetSocketAddress) {
            return ((InetSocketAddress)a).getPort();
         }
      }

      return 25577;
   }

   public File stateDir() {
      return this.getDataFolder();
   }

   public void info(String message) {
      this.getLogger().info(message);
   }

   public void warn(String message) {
      this.getLogger().warning(message);
   }

   public void severe(String message) {
      this.getLogger().severe(message);
   }

   public void runAsync(Runnable task) {
      this.getProxy().getScheduler().runAsync(this, task);
   }

   public Cancellable runLater(Runnable task, long delaySeconds) {
      return wrap(this.getProxy().getScheduler().schedule(this, task, delaySeconds, TimeUnit.SECONDS));
   }

   public Cancellable runRepeatingAsync(Runnable task, long periodSeconds) {
      return wrap(this.getProxy().getScheduler().schedule(this, task, periodSeconds, periodSeconds, TimeUnit.SECONDS));
   }

   public void shutdown() {
      this.getProxy().stop();
   }

   private static Cancellable wrap(final ScheduledTask task) {
      return new Cancellable() {
         public void cancel() {
            task.cancel();
         }
      };
   }
}
