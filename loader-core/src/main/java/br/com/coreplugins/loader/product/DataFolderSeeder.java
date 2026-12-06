package br.com.coreplugins.loader.product;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.logging.Logger;

public final class DataFolderSeeder {
   public static final String INTERNAL_PREFIX = "ky-internal/";

   private DataFolderSeeder() {
   }

   public static void seed(ProductJar jar, File dataFolder, final Logger log) {
      seed(jar, dataFolder, new Warn() {
         public void warn(String message) {
            log.warning(message);
         }
      });
   }

   public static void seed(ProductJar jar, File dataFolder, Warn log) {
      for(String dir : jar.directories()) {
         if (shouldExtract(dir + "x")) {
            File d = safe(dataFolder, dir);
            if (d != null && !d.exists() && !d.mkdirs()) {
               log.warn("NÃ£o foi possÃ­vel criar a pasta " + d);
            }
         }
      }

      for(String path : jar.paths()) {
         if (shouldExtract(path)) {
            File out = safe(dataFolder, path);
            if (out != null && !out.exists()) {
               try {
                  File parent = out.getParentFile();
                  if (parent != null && !parent.exists() && !parent.mkdirs()) {
                     throw new IOException("nÃ£o foi possÃ­vel criar " + parent);
                  }

                  OutputStream os = new FileOutputStream(out);

                  try {
                     os.write(jar.get(path));
                  } finally {
                     os.close();
                  }
               } catch (IOException e) {
                  log.warn("NÃ£o foi possÃ­vel gerar " + out + ": " + e.getMessage());
               }
            }
         }
      }

   }

   static boolean shouldExtract(String path) {
      if (!path.endsWith(".class") && !path.startsWith("META-INF/") && !path.startsWith("ky-internal/")) {
         return !path.equals("plugin.yml") && !path.equals("paper-plugin.yml") && !path.equals("bungee.yml") && !path.equals("velocity-plugin.json");
      } else {
         return false;
      }
   }

   private static File safe(File dataFolder, String path) {
      if (!path.startsWith("/") && !path.contains("..") && !path.contains("\\") && path.indexOf(58) < 0) {
         File out = new File(dataFolder, path);

         try {
            String base = dataFolder.getCanonicalPath() + File.separator;
            return out.getCanonicalPath().startsWith(base) ? out : null;
         } catch (IOException var4) {
            return null;
         }
      } else {
         return null;
      }
   }

   public interface Warn {
      void warn(String var1);
   }
}
