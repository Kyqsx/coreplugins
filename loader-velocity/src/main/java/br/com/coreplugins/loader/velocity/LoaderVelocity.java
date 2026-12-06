package br.com.coreplugins.loader.velocity;

import br.com.coreplugins.loader.Cancellable;
import br.com.coreplugins.loader.LoaderCore;
import br.com.coreplugins.loader.LoaderPlatform;
import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.command.CommandExecuteEvent.CommandResult;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.scheduler.ScheduledTask;
import java.io.File;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;

@Plugin(
   id = "coreplugins",
   name = "corePlugins",
   version = "1.0.0",
   description = "Loader da CorePlugins. Autentica o IP:porta e carrega os produtos.",
   authors = {"CorePlugins"}
)
public final class LoaderVelocity implements LoaderPlatform {
   static final String VERSION = "1.0.0";
   private final ProxyServer server;
   private final Logger logger;
   private final Path dataDirectory;
   private LoaderCore core;

   @Inject
   public LoaderVelocity(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
      this.server = server;
      this.logger = logger;
      this.dataDirectory = dataDirectory;
   }

   @Subscribe
   public void onProxyInitialization(ProxyInitializeEvent event) {
      VelocityProductManager products = new VelocityProductManager(this, this.server, this.dataDirectory.getParent().toFile());
      this.core = new LoaderCore(this, products);
      if (!this.core.init()) {
         this.core = null;
      } else {
         CommandMeta meta = this.server.getCommandManager().metaBuilder("coreplugins").aliases(new String[]{"cpl"}).plugin(this).build();
         this.server.getCommandManager().register(meta, new LoaderCommand(this.core));
         this.core.start();
      }
   }

   @Subscribe
   public void onCommand(CommandExecuteEvent event) {
      if (event.getCommandSource() instanceof Player) {
         String line = event.getCommand().trim();
         int space = line.indexOf(32);
         String label = (space < 0 ? line : line.substring(0, space)).toLowerCase(Locale.ROOT);
         if (label.equals("coreplugins") || label.equals("cpl")) {
            event.setResult(CommandResult.forwardToServer());
         }

      }
   }

   @Subscribe
   public void onProxyShutdown(ProxyShutdownEvent event) {
      if (this.core != null) {
         this.core.stop();
      }

   }

   public String id() {
      return "velocity";
   }

   public String loaderVersion() {
      return "1.0.0";
   }

   public int port() {
      return this.server.getBoundAddress().getPort();
   }

   public File stateDir() {
      return this.dataDirectory.toFile();
   }

   public void info(String message) {
      this.logger.info(message);
   }

   public void warn(String message) {
      this.logger.warn(message);
   }

   public void severe(String message) {
      this.logger.error(message);
   }

   public void runAsync(Runnable task) {
      this.server.getScheduler().buildTask(this, task).schedule();
   }

   public Cancellable runLater(Runnable task, long delaySeconds) {
      return wrap(this.server.getScheduler().buildTask(this, task).delay(delaySeconds, TimeUnit.SECONDS).schedule());
   }

   public Cancellable runRepeatingAsync(Runnable task, long periodSeconds) {
      return wrap(this.server.getScheduler().buildTask(this, task).delay(periodSeconds, TimeUnit.SECONDS).repeat(periodSeconds, TimeUnit.SECONDS).schedule());
   }

   public void shutdown() {
      this.server.shutdown();
   }

   private static Cancellable wrap(final ScheduledTask task) {
      return new Cancellable() {
         public void cancel() {
            task.cancel();
         }
      };
   }
}
