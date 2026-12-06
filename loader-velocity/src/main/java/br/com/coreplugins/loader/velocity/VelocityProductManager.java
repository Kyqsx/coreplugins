package br.com.coreplugins.loader.velocity;

import br.com.coreplugins.api.velocity.VelocityProductPlugin;
import br.com.coreplugins.loader.product.AbstractProductManager;
import br.com.coreplugins.loader.product.ProductClassLoader;
import br.com.coreplugins.loader.product.ProductJar;
import br.com.coreplugins.protocol.Protocol;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.velocitypowered.api.proxy.ProxyServer;
import java.io.File;
import java.nio.charset.StandardCharsets;

final class VelocityProductManager extends AbstractProductManager {
   private static final String[] PARENT_ONLY = new String[]{"com.velocitypowered.", "com.google.inject.", "javax.inject.", "com.google.common.", "com.google.gson.", "io.netty.", "org.slf4j.", "org.apache.logging."};
   private final LoaderVelocity loader;
   private final ProxyServer server;

   VelocityProductManager(LoaderVelocity loader, ProxyServer server, File pluginsDir) {
      super(loader, pluginsDir);
      this.loader = loader;
      this.server = server;
   }

   protected AbstractProductManager.Loaded enable(Protocol.Grant grant, byte[] jarBytes) throws Exception {
      ProductClassLoader cl = null;
      VelocityProductPlugin plugin = null;

      try {
         ProductJar jar = ProductJar.parse(jarBytes);
         byte[] json = jar.get("velocity-plugin.json");
         if (json == null) {
            throw new IllegalStateException("jar sem velocity-plugin.json");
         } else {
            JsonObject d = parse(json);
            String id = string(d, "id");
            String main = string(d, "main");
            if (id != null && main != null) {
               String name = string(d, "name") == null ? id : string(d, "name");
               String version = string(d, "version") == null ? "1.0" : string(d, "version");
               if (d.has("dependencies") && d.get("dependencies").isJsonArray()) {
                  for(JsonElement el : d.getAsJsonArray("dependencies")) {
                     JsonObject dep = el.getAsJsonObject();
                     String depId = string(dep, "id");
                     boolean optional = dep.has("optional") && dep.get("optional").getAsBoolean();
                     if (depId != null && !optional && !this.server.getPluginManager().isLoaded(depId)) {
                        throw new IllegalStateException("depende do plugin '" + depId + "', que não está instalado");
                     }
                  }
               }

               cl = new ProductClassLoader(this.loader.getClass().getClassLoader(), jar, name, PARENT_ONLY);
               Class<?> mainClass = Class.forName(main, true, cl);
               if (!VelocityProductPlugin.class.isAssignableFrom(mainClass)) {
                  throw new IllegalStateException(main + " precisa estender VelocityProductPlugin");
               } else {
                  plugin = (VelocityProductPlugin)mainClass.getDeclaredConstructor().newInstance();
                  File dataFolder = this.prepareDataFolder(jar, name);
                  plugin.attach(this.loader, this.server, id, name, version, dataFolder);
                  ClassLoader previous = Thread.currentThread().getContextClassLoader();
                  Thread.currentThread().setContextClassLoader(cl);

                  try {
                     plugin.onLoad();
                     plugin.onEnable();
                  } finally {
                     Thread.currentThread().setContextClassLoader(previous);
                  }

                  plugin.markEnabled(true);
                  return new AbstractProductManager.Loaded(grant.getId(), name, version, grant.getSha256(), cl, plugin);
               }
            } else {
               throw new IllegalStateException("velocity-plugin.json precisa de 'id' e 'main'");
            }
         }
      } catch (Throwable t) {
         try {
            if (plugin != null && plugin.getLoader() != null) {
               plugin.markEnabled(false);
               plugin.releaseResources();
            }
         } catch (Throwable var22) {
         }

         if (cl != null) {
            cl.close();
         }

         if (t instanceof Exception) {
            throw (Exception)t;
         } else {
            throw new RuntimeException(t);
         }
      }
   }

   protected void disable(AbstractProductManager.Loaded product) {
      VelocityProductPlugin plugin = (VelocityProductPlugin)product.state;

      try {
         plugin.onDisable();
      } finally {
         plugin.markEnabled(false);
         plugin.releaseResources();
      }

   }

   private static JsonObject parse(byte[] json) {
      JsonElement el = (new JsonParser()).parse(new String(json, StandardCharsets.UTF_8));
      if (!el.isJsonObject()) {
         throw new IllegalStateException("velocity-plugin.json inválido");
      } else {
         return el.getAsJsonObject();
      }
   }

   private static String string(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e != null && !e.isJsonNull() ? e.getAsString() : null;
   }
}
