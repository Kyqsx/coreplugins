package br.com.coreplugins.loader.product;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class ProductJar {
   private static final long MAX_TOTAL_BYTES = 536870912L;
   private static final int MAX_ENTRIES = 50000;
   private final Map entries;
   private final Set directories;

   private ProductJar(Map entries, Set directories) {
      this.entries = entries;
      this.directories = directories;
   }

   public static ProductJar parse(byte[] jar) throws IOException {
      Map<String, byte[]> map = new HashMap();
      Set<String> dirs = new LinkedHashSet();
      long total = 0L;
      ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar));

      ZipEntry e;
      try {
         while((e = zip.getNextEntry()) != null) {
            if (e.isDirectory()) {
               dirs.add(e.getName());
            } else {
               if (map.size() >= 50000) {
                  throw new IOException("Jar com entradas demais");
               }

               ByteArrayOutputStream out = new ByteArrayOutputStream();
               byte[] buf = new byte[8192];

               int n;
               while((n = zip.read(buf)) > 0) {
                  total += (long)n;
                  if (total > 536870912L) {
                     throw new IOException("Jar descomprimido grande demais");
                  }

                  out.write(buf, 0, n);
               }

               map.put(e.getName(), out.toByteArray());
            }
         }
      } finally {
         zip.close();
      }

      return new ProductJar(Collections.unmodifiableMap(map), Collections.unmodifiableSet(dirs));
   }

   public byte[] get(String path) {
      return (byte[])this.entries.get(path);
   }

   public byte[] classBytes(String className) {
      return (byte[])this.entries.get(className.replace('.', '/') + ".class");
   }

   public byte[] pluginYml() {
      return (byte[])this.entries.get("plugin.yml");
   }

   public InputStream open(String path) {
      byte[] b = (byte[])this.entries.get(path);
      return b == null ? null : new ByteArrayInputStream(b);
   }

   public Set<String> directories() {
      return this.directories;
   }

   public Set<String> paths() {
      return this.entries.keySet();
   }

   public int size() {
      return this.entries.size();
   }
}
