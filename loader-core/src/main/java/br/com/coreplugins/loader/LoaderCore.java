package br.com.coreplugins.loader;

import br.com.coreplugins.loader.license.AuthResult;
import br.com.coreplugins.loader.license.LicenseClient;
import br.com.coreplugins.loader.license.SignatureVerifier;
import br.com.coreplugins.protocol.Protocol;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LoaderCore {
   private final LoaderPlatform platform;
   private final ProductRuntime products;
   private final Object applyLock = new Object();
   private final AtomicBoolean refreshing = new AtomicBoolean(false);
   private LoaderConfig cfg;
   private LicenseClient client;
   private int port;
   private Cancellable timer;
   private Cancellable pendingShutdown;
   private volatile String lastAddress = "(ainda nÃ£o verificado)";
   private volatile String lastStatus = "nÃ£o verificado";
   private volatile long lastCheckMillis;
   private volatile boolean wasOk;

   public LoaderCore(LoaderPlatform platform, ProductRuntime products) {
      this.platform = platform;
      this.products = products;
   }

   public boolean init() {
      try {
         this.cfg = LoaderConfig.load();
      } catch (IOException e) {
         this.platform.severe("Jar do loader corrompido: " + e.getMessage());
         return false;
      }

      if (!this.cfg.isConfigured()) {
         this.platform.severe("Este corePlugins.jar foi compilado sem a URL do license-server. Recompile com -Dlicense.api.url=https://sua-api.");
         return false;
      } else {
         SignatureVerifier verifier;
         try {
            verifier = SignatureVerifier.fromResource();
         } catch (Exception e) {
            this.platform.severe("Chave pÃºblica do license-server invÃ¡lida: " + e.getMessage());
            return false;
         }

         this.port = this.platform.port();
         this.client = new LicenseClient(this.cfg.getApiUrl(), verifier, this.cfg.getTimeoutSeconds() * 1000, this.platform.loaderVersion(), this.platform.id());
         return true;
      }
   }

   public void start() {
      try {
         final Fetched f = this.fetch(false);
         this.platform.runLater(new Runnable() {
            public void run() {
               LoaderCore.this.apply(f, true);
            }
         }, 1L);
      } catch (IOException e) {
         this.platform.warn("License-server indisponÃ­vel (" + e.getMessage() + "). Tentando de novo em " + this.cfg.getRetryIntervalSeconds() + "s. O servidor continua ligado.");
         this.scheduleStartupRetry();
      }

      long period = (long)this.cfg.getCheckIntervalMinutes() * 60L;
      this.timer = this.platform.runRepeatingAsync(new Runnable() {
         public void run() {
            LoaderCore.this.refreshAsync(false, false);
         }
      }, period);
   }

   public void stop() {
      if (this.timer != null) {
         this.timer.cancel();
      }

      if (this.pendingShutdown != null) {
         this.pendingShutdown.cancel();
      }

      synchronized(this.applyLock) {
         this.products.disableAll("servidor desligando");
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
                  this.platform.warn("NÃ£o foi possÃ­vel baixar " + g.getId() + ": " + e.getMessage());
               }
            }
         }
      }

      return new Fetched(r, jars);
   }

   private void apply(Fetched f, boolean startup) {
      synchronized(this.applyLock) {
         AuthResult r = f.result;
         if (!r.isOk()) {
            boolean fresh = !this.products.hasGeneratedFolders();
            boolean shutdownNow = startup && this.cfg.isShutdownOnDenied() && !fresh;
            if (fresh) {
               this.platform.warn("AutenticaÃ§Ã£o negada (" + r.getStatus() + ": " + r.getAddress() + "). Nenhum plugin da loja foi instalado neste servidor ainda, entÃ£o ele continua ligado.");
            } else {
               this.platform.severe("Falha na autenticaÃ§Ã£o (" + r.getStatus() + ": " + r.getAddress() + ")" + (shutdownNow ? ", desligando servidor...." : ""));
            }

            String hint = "revoked".equals(r.getStatus()) ? "A licenÃ§a deste servidor estÃ¡ suspensa. Fale com o suporte da loja." : "Cadastre " + r.getAddress() + " na Ãrea do Cliente e marque os plugins desse servidor.";
            if (fresh) {
               this.platform.warn(hint);
            } else {
               this.platform.severe(hint);
            }

            this.products.disableAll("autenticaÃ§Ã£o negada (" + r.getStatus() + ")");
            this.wasOk = false;
            if (shutdownNow) {
               this.platform.shutdown();
            } else if (!startup && this.cfg.isShutdownOnDenied() && !fresh) {
               this.scheduleGraceShutdown();
            }

         } else {
            this.cancelGraceShutdown();
            if (!this.wasOk) {
               this.platform.info("Servidor autenticado: " + r.getAddress() + " (" + r.getProducts().size() + " produto(s) liberado(s))");
               this.wasOk = true;
            }

            this.products.reconcile(r.getProducts(), f.jars);
         }
      }
   }

   private void scheduleGraceShutdown() {
      if (this.pendingShutdown == null) {
         int minutes = this.cfg.getDeniedGraceMinutes();
         if (minutes <= 0) {
            this.platform.severe("Desligando servidor....");
            this.platform.shutdown();
         } else {
            this.platform.severe("O servidor serÃ¡ desligado em " + minutes + " minuto(s) se a licenÃ§a nÃ£o for regularizada.");
            this.pendingShutdown = this.platform.runLater(new Runnable() {
               public void run() {
                  LoaderCore.this.platform.severe("CarÃªncia encerrada, desligando servidor....");
                  LoaderCore.this.platform.shutdown();
               }
            }, (long)minutes * 60L);
         }
      }
   }

   private void cancelGraceShutdown() {
      if (this.pendingShutdown != null) {
         this.pendingShutdown.cancel();
         this.pendingShutdown = null;
         this.platform.info("LicenÃ§a regularizada. Desligamento cancelado.");
      }

   }

   public void refreshAsync(final boolean startup, final boolean manual) {
      if (this.refreshing.compareAndSet(false, true)) {
         this.platform.runAsync(new Runnable() {
            public void run() {
               try {
                  LoaderCore.this.apply(LoaderCore.this.fetch(manual), startup);
               } catch (IOException e) {
                  if (LoaderCore.this.cfg.isDebug()) {
                     LoaderCore.this.platform.warn("VerificaÃ§Ã£o falhou: " + e);
                  } else {
                     LoaderCore.this.platform.warn("NÃ£o foi possÃ­vel verificar a licenÃ§a agora (" + e.getMessage() + "). Mantendo o estado atual.");
                  }
               } finally {
                  LoaderCore.this.refreshing.set(false);
               }

            }
         });
      }
   }

   private void scheduleStartupRetry() {
      this.platform.runLater(new Runnable() {
         public void run() {
            try {
               LoaderCore.this.apply(LoaderCore.this.fetch(false), true);
            } catch (IOException e) {
               LoaderCore.this.platform.warn("License-server ainda indisponÃ­vel (" + e.getMessage() + ").");
               LoaderCore.this.scheduleStartupRetry();
            }

         }
      }, (long)this.cfg.getRetryIntervalSeconds());
   }

   public ProductRuntime getProducts() {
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

   private static final class Fetched {
      final AuthResult result;
      final Map jars;

      Fetched(AuthResult result, Map jars) {
         this.result = result;
         this.jars = jars;
      }
   }
}
