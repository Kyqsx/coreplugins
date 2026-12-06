package br.com.coreplugins.loader.product;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;

public final class ProductClassLoader extends ClassLoader {
   private static final String[] PARENT_ONLY;
   private final ProductJar jar;
   private final String productName;
   private final String[] extraParentOnly;
   private volatile boolean closed;

   public ProductClassLoader(ClassLoader parent, ProductJar jar, String productName) {
      this(parent, jar, productName, new String[0]);
   }

   public ProductClassLoader(ClassLoader parent, ProductJar jar, String productName, String[] extraParentOnly) {
      super(parent);
      this.jar = jar;
      this.productName = productName;
      this.extraParentOnly = extraParentOnly == null ? new String[0] : extraParentOnly.clone();
   }

   private boolean parentOnly(String name) {
      for(String prefix : PARENT_ONLY) {
         if (name.startsWith(prefix)) {
            return true;
         }
      }

      for(String prefix : this.extraParentOnly) {
         if (name.startsWith(prefix)) {
            return true;
         }
      }

      return false;
   }

   protected Class loadClass(String name, boolean resolve) throws ClassNotFoundException {
      synchronized(this.getClassLoadingLock(name)) {
         Class<?> c = this.findLoadedClass(name);
         if (c == null) {
            if (this.parentOnly(name)) {
               return super.loadClass(name, resolve);
            }

            try {
               c = this.findClass(name);
            } catch (ClassNotFoundException var7) {
               return super.loadClass(name, resolve);
            }
         }

         if (resolve) {
            this.resolveClass(c);
         }

         return c;
      }
   }

   protected Class findClass(String name) throws ClassNotFoundException {
      if (this.closed) {
         throw new ClassNotFoundException(name + " (produto " + this.productName + " descarregado)");
      } else {
         byte[] bytes = this.jar.classBytes(name);
         if (bytes == null) {
            throw new ClassNotFoundException(name);
         } else {
            return this.defineClass(name, bytes, 0, bytes.length);
         }
      }
   }

   public InputStream getResourceAsStream(String name) {
      InputStream own = this.closed ? null : this.jar.open(normalize(name));
      return own != null ? own : super.getResourceAsStream(name);
   }

   public URL getResource(String name) {
      URL own = this.findResource(name);
      return own != null ? own : super.getResource(name);
   }

   protected URL findResource(String name) {
      if (this.closed) {
         return null;
      } else {
         final byte[] data = this.jar.get(normalize(name));
         if (data == null) {
            return null;
         } else {
            try {
               return new URL("pstore-mem", "", -1, "/" + this.productName + "/" + normalize(name), new URLStreamHandler() {
                  protected URLConnection openConnection(URL u) {
                     return new URLConnection(u) {
                        public void connect() {
                        }

                        public InputStream getInputStream() throws IOException {
                           return new ByteArrayInputStream(data);
                        }
                     };
                  }
               });
            } catch (MalformedURLException var4) {
               return null;
            }
         }
      }
   }

   private static String normalize(String name) {
      return name.startsWith("/") ? name.substring(1) : name;
   }

   public void close() {
      this.closed = true;
   }

   static {
      ClassLoader.registerAsParallelCapable();
      PARENT_ONLY = new String[]{"java.", "javax.", "jdk.", "sun.", "org.bukkit.", "org.spigotmc.", "net.md_5.", "net.minecraft.", "com.mojang.", "io.papermc.", "com.destroystokyo.", "net.kyori.", "org.slf4j.", "br.com.coreplugins.api.", "br.com.coreplugins.protocol.", "br.com.coreplugins.loader."};
   }
}
