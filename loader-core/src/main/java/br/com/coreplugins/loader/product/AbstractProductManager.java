package br.com.coreplugins.loader.product;

import br.com.coreplugins.loader.LoaderPlatform;
import br.com.coreplugins.loader.ProductRuntime;
import br.com.coreplugins.protocol.Protocol;
import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public abstract class AbstractProductManager implements ProductRuntime {
   protected final LoaderPlatform platform;
   protected final File pluginsDir;
   private final InstalledProducts installed;
   private final Map<String, Loaded> loaded = new ConcurrentHashMap<>();
   private final Set<String> notified = new HashSet<>();

   protected AbstractProductManager(LoaderPlatform platform, File pluginsDir) {
      this.platform = platform;
      this.pluginsDir = pluginsDir;
      this.installed = new InstalledProducts(platform.stateDir(), pluginsDir);
   }

   protected abstract Loaded enable(Protocol.Grant var1, byte[] var2) throws Exception;

   protected abstract void disable(Loaded var1) throws Exception;

   protected final File prepareDataFolder(ProductJar jar, String name) {
      File dataFolder = new File(this.pluginsDir, name);
      if (!dataFolder.exists() && !dataFolder.mkdirs()) {
         throw new IllegalStateException("nÃƒÂ£o foi possÃƒÂ­vel criar " + dataFolder);
      } else {
         DataFolderSeeder.seed(jar, dataFolder, new DataFolderSeeder.Warn() {
            public void warn(String message) {
               AbstractProductManager.this.platform.warn(message);
            }
         });
         this.installed.add(name);
         return dataFolder;
      }
   }

   public boolean hasGeneratedFolders() {
      return this.installed.anyFolderExists();
   }

   public void reconcile(List grants, Map jars) {
      Set<String> granted = new HashSet();

      for(Protocol.Grant g : (Iterable<Protocol.Grant>)(grants)) {
         granted.add(g.getId());
      }

      for(String id : new ArrayList<String>(this.loaded.keySet())) {
         if (!granted.contains(id)) {
            this.disableById(id, "licenÃƒÂ§a revogada ou expirada");
         }
      }

      for(Protocol.Grant g : (Iterable<Protocol.Grant>)(grants)) {
         Loaded current = (Loaded)this.loaded.get(g.getId());
         if (current != null) {
            if (!current.sha256.equalsIgnoreCase(g.getSha256())) {
               byte[] newJar = (byte[])jars.get(g.getId());
               if (newJar != null) {
                  this.platform.info("Trocando " + g.getId() + " " + current.version + " -> " + g.getVersion() + " sem reiniciar o servidor.");
                  this.disableById(g.getId(), "troca de versÃƒÂ£o");
                  this.enableSafely(g, newJar);
               } else if (this.notified.add(g.getId() + ":" + g.getSha256())) {
                  this.platform.info("VersÃƒÂ£o escolhida para " + g.getId() + ": " + g.getVersion() + " (rodando " + current.version + "). Aplique com /coreplugins reload ou reinicie o servidor.");
               }
            }
         } else {
            byte[] jar = (byte[])jars.get(g.getId());
            if (jar == null) {
               this.platform.warn("Jar de " + g.getId() + " nÃƒÂ£o foi baixado; tentarei de novo na prÃƒÂ³xima verificaÃƒÂ§ÃƒÂ£o.");
            } else {
               this.enableSafely(g, jar);
            }
         }
      }

   }

   private void enableSafely(Protocol.Grant grant, byte[] jar) {
      try {
         Loaded p = this.enable(grant, jar);
         this.loaded.put(grant.getId(), p);
         this.platform.info("Produto habilitado: " + p.name + " v" + p.version);
      } catch (Throwable t) {
         this.platform.severe("Falha ao habilitar o produto '" + grant.getId() + "': " + describeError(t));
         t.printStackTrace();
      }

   }

   private void disableById(String id, String reason) {
      Loaded p = (Loaded)this.loaded.remove(id);
      if (p != null) {
         this.platform.warn("Desabilitando " + p.name + ": " + reason);
         ClassLoader previous = Thread.currentThread().getContextClassLoader();
         Thread.currentThread().setContextClassLoader(p.classLoader);

         try {
            this.disable(p);
         } catch (Throwable t) {
            this.platform.severe("Erro ao desabilitar " + p.name + ": " + describeError(t));
            t.printStackTrace();
         } finally {
            Thread.currentThread().setContextClassLoader(previous);
            p.classLoader.close();
         }

      }
   }

   public boolean isLoaded(String id) {
      return this.loaded.containsKey(id);
   }

   public boolean isSameVersion(Protocol.Grant g) {
      Loaded p = (Loaded)this.loaded.get(g.getId());
      return p != null && p.sha256.equalsIgnoreCase(g.getSha256());
   }

   public Collection describe() {
      List<String> out = new ArrayList();

      for(Loaded p : this.loaded.values()) {
         out.add(p.name + " v" + p.version);
      }

      return out;
   }

   public void disableAll(String reason) {
      for(String id : new ArrayList<String>(this.loaded.keySet())) {
         this.disableById(id, reason);
      }

   }

   private static String describeError(Throwable t) {
      return t.getClass().getSimpleName() + (t.getMessage() == null ? "" : ": " + t.getMessage());
   }

   protected static final class Loaded {
      public final String id;
      public final String name;
      public final String version;
      public final String sha256;
      public final ProductClassLoader classLoader;
      public final Object state;

      public Loaded(String id, String name, String version, String sha256, ProductClassLoader classLoader, Object state) {
         this.id = id;
         this.name = name;
         this.version = version;
         this.sha256 = sha256;
         this.classLoader = classLoader;
         this.state = state;
      }
   }
}
