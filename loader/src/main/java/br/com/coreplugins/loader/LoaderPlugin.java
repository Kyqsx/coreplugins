package br.com.coreplugins.loader;

import br.com.coreplugins.loader.command.LoaderCommand;
import br.com.coreplugins.loader.license.AuthResult;
import br.com.coreplugins.loader.license.LicenseClient;
import br.com.coreplugins.loader.license.SignatureVerifier;
import br.com.coreplugins.loader.product.ProductManager;
import br.com.coreplugins.protocol.Protocol;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class LoaderPlugin extends JavaPlugin {
   private LoaderConfig cfg;
   private LicenseClient client;
   private ProductManager products;
   private int port;
   private BukkitTask timer;
   private BukkitTask pendingShutdown;
   private volatile String lastAddress = "(ainda não verificado)";
   private volatile String lastStatus = "não verificado";
   private volatile long lastCheckMillis;
   private final AtomicBoolean refreshing = new AtomicBoolean(false);
   private volatile boolean wasOk;

   public void onEnable() {
      this.migrateLegacyFolder();

      try {
         this.cfg = LoaderConfig.load();
      } catch (IOException e) {
         this.getLogger().severe("Jar do loader corrompido: " + e.getMessage());
         this.getServer().getPluginManager().disablePlugin(this);
         return;
      }

      this.port = this.getServer().getPort();
      if (!this.cfg.isConfigured()) {
         this.getLogger().severe("Este corePlugins.jar foi compilado sem a URL do license-server. Recompile com -Dlicense.api.url=https://sua-api.");
         this.getServer().getPluginManager().disablePlugin(this);
      } else {
         SignatureVerifier verifier;
         try {
            verifier = SignatureVerifier.fromResource();
         } catch (Exception e) {
            this.getLogger().severe("Chave pública do license-server inválida: " + e.getMessage());
            this.getServer().getPluginManager().disablePlugin(this);
            return;
         }

         this.client = new LicenseClient(this.cfg.getApiUrl(), verifier, this.cfg.getTimeoutSeconds() * 1000, this.getDescription().getVersion(), "bukkit");
         this.products = new ProductManager(this);
         if (this.getCommand("coreplugins") != null) {
            this.getCommand("coreplugins").setExecutor(new LoaderCommand(this));
         }

         try {
            final Fetched f = this.fetch(false);
            this.getServer().getScheduler().runTask(this, new Runnable() {
               public void run() {
                  LoaderPlugin.this.apply(f, true);
               }
            });
         } catch (IOException e) {
            this.getLogger().warning("License-server indisponível (" + e.getMessage() + "). Tentando de novo em " + this.cfg.getRetryIntervalSeconds() + "s. O servidor continua ligado.");
            this.scheduleStartupRetry();
         }

         long period = (long)this.cfg.getCheckIntervalMinutes() * 60L * 20L;
         this.timer = this.getServer().getScheduler().runTaskTimerAsynchronously(this, new Runnable() {
            public void run() {
               LoaderPlugin.this.refreshAsync(false, false);
            }
         }, period, period);
      }
   }

   public void onDisable() {
      if (this.timer != null) {
         this.timer.cancel();
      }

      if (this.pendingShutdown != null) {
         this.pendingShutdown.cancel();
      }

      if (this.products != null) {
         this.products.disableAll("servidor desligando");
      }

   }

   private void migrateLegacyFolder() {
      File dir = this.getDataFolder();
      File legacy = new File(dir.getParentFile(), "kyPlugins");
      if (!dir.exists() && legacy.isDirectory()) {
         if (legacy.renameTo(dir)) {
            this.getLogger().info("Pasta migrada: plugins/kyPlugins -> plugins/" + dir.getName());
         } else {
            this.getLogger().warning("Não foi possível renomear plugins/kyPlugins para plugins/" + dir.getName() + ". Mova a pasta manualmente para manter os dados.");
         }
      }

   }

   private Fetched fetch(boolean manual) throws IOException {
      AuthResult r = this.client.authenticate(this.port);
      this.lastAddress = r.getAddress();
      this.lastStatus = r.getStatus();
      this.lastCheckMillis = System.currentTimeMillis();
      Map<String, byte[]> jars = new HashMap();
      if (r.isOk()) {
         for(Protocol.Grant g : r.getProducts()) {
            boolean needsJar = !this.products.isLoaded(g.getId()) || manual && !this.products.isSameVersion(g);
            if (needsJar) {
               try {
                  jars.put(g.getId(), this.client.download(g, this.port));
               } catch (IOException e) {
                  this.getLogger().warning("Não foi possível baixar " + g.getId() + ": " + e.getMessage());
               }
            }
         }
      }

      return new Fetched(r, jars);
   }

   private void apply(Fetched f, boolean startup) {
      AuthResult r = f.result;
      if (!r.isOk()) {
         boolean fresh = !this.products.hasGeneratedFolders();
         boolean shutdownNow = startup && this.cfg.isShutdownOnDenied() && !fresh;
         if (fresh) {
            this.getLogger().warning("Autenticação negada (" + r.getStatus() + ": " + r.getAddress() + "). Nenhum plugin da loja foi instalado neste servidor ainda, então ele continua ligado.");
         } else {
            this.getLogger().severe("Falha na autenticação (" + r.getStatus() + ": " + r.getAddress() + ")" + (shutdownNow ? ", desligando servidor...." : ""));
         }

         String hint = "revoked".equals(r.getStatus()) ? "A licença deste servidor está suspensa. Fale com o suporte da loja." : "Cadastre " + r.getAddress() + " na Área do Cliente e marque os plugins desse servidor.";
         if (fresh) {
            this.getLogger().warning(hint);
         } else {
            this.getLogger().severe(hint);
         }

         this.products.disableAll("autenticação negada (" + r.getStatus() + ")");
         this.wasOk = false;
         if (shutdownNow) {
            this.getServer().shutdown();
         } else if (!startup && this.cfg.isShutdownOnDenied() && !fresh) {
            this.scheduleGraceShutdown();
         }

      } else {
         this.cancelGraceShutdown();
         if (!this.wasOk) {
            this.getLogger().info("Servidor autenticado: " + r.getAddress() + " (" + r.getProducts().size() + " produto(s) liberado(s))");
            this.wasOk = true;
         }

         this.products.reconcile(r.getProducts(), f.jars);
      }
   }

   private void scheduleGraceShutdown() {
      if (this.pendingShutdown == null) {
         int minutes = this.cfg.getDeniedGraceMinutes();
         if (minutes <= 0) {
            this.getLogger().severe("Desligando servidor....");
            this.getServer().shutdown();
         } else {
            this.getLogger().severe("O servidor será desligado em " + minutes + " minuto(s) se a licença não for regularizada.");
            this.pendingShutdown = this.getServer().getScheduler().runTaskLater(this, new Runnable() {
               public void run() {
                  LoaderPlugin.this.getLogger().severe("Carência encerrada, desligando servidor....");
                  LoaderPlugin.this.getServer().shutdown();
               }
            }, (long)minutes * 60L * 20L);
         }
      }
   }

   private void cancelGraceShutdown() {
      if (this.pendingShutdown != null) {
         this.pendingShutdown.cancel();
         this.pendingShutdown = null;
         this.getLogger().info("Licença regularizada. Desligamento cancelado.");
      }

   }

   public void refreshAsync(final boolean startup, final boolean manual) {
      if (this.refreshing.compareAndSet(false, true)) {
         this.getServer().getScheduler().runTaskAsynchronously(this, new Runnable() {
            public void run() {
               try {
                  final Fetched f = LoaderPlugin.this.fetch(manual);
                  LoaderPlugin.this.getServer().getScheduler().runTask(LoaderPlugin.this, new Runnable() {
                     public void run() {
                        LoaderPlugin.this.apply(f, startup);
                     }
                  });
               } catch (IOException e) {
                  if (LoaderPlugin.this.cfg.isDebug()) {
                     LoaderPlugin.this.getLogger().warning("Verificação falhou: " + e);
                  } else {
                     LoaderPlugin.this.getLogger().warning("Não foi possível verificar a licença agora (" + e.getMessage() + "). Mantendo o estado atual.");
                  }
               } finally {
                  LoaderPlugin.this.refreshing.set(false);
               }

            }
         });
      }
   }

   private void scheduleStartupRetry() {
      this.getServer().getScheduler().runTaskLaterAsynchronously(this, new Runnable() {
         public void run() {
            try {
               final Fetched f = LoaderPlugin.this.fetch(false);
               LoaderPlugin.this.getServer().getScheduler().runTask(LoaderPlugin.this, new Runnable() {
                  public void run() {
                     LoaderPlugin.this.apply(f, true);
                  }
               });
            } catch (IOException e) {
               LoaderPlugin.this.getLogger().warning("License-server ainda indisponível (" + e.getMessage() + ").");
               LoaderPlugin.this.scheduleStartupRetry();
            }

         }
      }, (long)this.cfg.getRetryIntervalSeconds() * 20L);
   }

   public ProductManager getProducts() {
      return this.products;
   }

   public String getLastAddress() {
      return this.lastAddress;
   }

   public String getLastStatus() {
      return this.lastStatus;
   }

   public long getLastCheckMillis() {
      return this.lastCheckMillis;
   }

   public LoaderConfig getLoaderConfig() {
      return this.cfg;
   }

   private static final class Fetched {
      final AuthResult result;
      final Map jars;

      Fetched(AuthResult result, Map jars) {
         this.result = result;
         this.jars = jars;
      }
   }
}
