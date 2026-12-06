package br.com.coreplugins.loader.product;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.util.LinkedHashSet;
import java.util.Set;

public final class InstalledProducts {
   private static final Charset UTF8 = Charset.forName("UTF-8");
   private final File stateDir;
   private final File pluginsDir;
   private final Set names = new LinkedHashSet();

   public InstalledProducts(File stateDir, File pluginsDir) {
      this.stateDir = stateDir;
      this.pluginsDir = pluginsDir;
      File file = new File(stateDir, "installed.txt");
      if (file.isFile()) {
         try {
            for(String line : Files.readAllLines(file.toPath(), UTF8)) {
               String n = line.trim();
               if (!n.isEmpty()) {
                  this.names.add(n);
               }
            }
         } catch (IOException var8) {
         }
      }

   }

   public synchronized void add(String folderName) {
      if (this.names.add(folderName)) {
         try {
            if (!this.stateDir.exists() && !this.stateDir.mkdirs()) {
               return;
            }

            StringBuilder sb = new StringBuilder();

            for(String n : (Iterable<String>)(this.names)) {
               sb.append(n).append('\n');
            }

            Files.write((new File(this.stateDir, "installed.txt")).toPath(), sb.toString().getBytes(UTF8), new OpenOption[0]);
         } catch (IOException var5) {
         }

      }
   }

   public synchronized boolean anyFolderExists() {
      for(String n : (Iterable<String>)(this.names)) {
         if ((new File(this.pluginsDir, n)).isDirectory()) {
            return true;
         }
      }

      return false;
   }
}
