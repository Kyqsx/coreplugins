package br.com.coreplugins.spawners;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.file.YamlConfiguration;

public final class Defaults {
   private Defaults() {
   }

   public static YamlConfiguration load(SpawnersProduct plugin, String resource) {
      InputStream in = plugin.getResource(resource);
      if (in == null) {
         return null;
      } else {
         YamlConfiguration var3;
         try {
            var3 = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
         } finally {
            try {
               in.close();
            } catch (IOException var10) {
            }

         }

         return var3;
      }
   }
}
