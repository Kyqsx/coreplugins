package br.com.coreplugins.economias.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.file.YamlConfiguration;

public final class Yml {
   private Yml() {
   }

   public static YamlConfiguration load(File file) {
      YamlConfiguration yaml = new YamlConfiguration();
      if (!file.isFile()) {
         return yaml;
      } else {
         Reader reader = null;

         try {
            reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8);
            yaml.load(reader);
         } catch (Exception e) {
            throw new IllegalStateException("Falha ao ler " + file.getName() + ": " + e.getMessage(), e);
         } finally {
            if (reader != null) {
               try {
                  reader.close();
               } catch (IOException var10) {
               }
            }

         }

         return yaml;
      }
   }
}
