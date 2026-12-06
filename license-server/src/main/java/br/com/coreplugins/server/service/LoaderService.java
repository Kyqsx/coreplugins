package br.com.coreplugins.server.service;

import br.com.coreplugins.server.model.LoaderJar;
import br.com.coreplugins.server.repo.LoaderJarRepository;
import br.com.coreplugins.server.store.StoreProperties;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class LoaderService {
   private final LoaderJarRepository repo;
   private final StoreProperties props;

   public LoaderService(LoaderJarRepository repo, StoreProperties props) {
      this.repo = repo;
      this.props = props;
   }

   public Info info() {
      Optional<LoaderJarRepository.Meta> m = this.repo.findMetaById(1L);
      if (m.isPresent()) {
         return new Info(true, ((LoaderJarRepository.Meta)m.get()).getSizeBytes(), ((LoaderJarRepository.Meta)m.get()).getSha256(), ((LoaderJarRepository.Meta)m.get()).getUpdatedAt(), "database");
      } else {
         Path f = this.diskJar();
         if (f == null) {
            return LoaderService.Info.none();
         } else {
            try {
               return new Info(true, Files.size(f), (String)null, Files.getLastModifiedTime(f).toInstant(), "disk");
            } catch (IOException var4) {
               return LoaderService.Info.none();
            }
         }
      }
   }

   public Optional<byte[]> bytes() throws IOException {
      Optional<byte[]> db = this.repo.findData();
      if (db.isPresent()) {
         return db;
      } else {
         Path f = this.diskJar();
         return f == null ? Optional.empty() : Optional.of(Files.readAllBytes(f));
      }
   }

   @Transactional
   public Info upload(MultipartFile file) throws IOException {
      if (file != null && !file.isEmpty()) {
         byte[] bytes = file.getBytes();
         if (!hasPluginYml(bytes)) {
            throw new IllegalArgumentException("O arquivo precisa ser um .jar com plugin.yml na raiz");
         } else {
            String sha = sha256(bytes);
            LoaderJar row = this.repo.findById(1L).orElse(null);
            if (row == null) {
               this.repo.save(new LoaderJar(bytes, sha));
            } else {
               row.replace(bytes, sha);
            }

            return new Info(true, (long)bytes.length, sha, Instant.now(), "database");
         }
      } else {
         throw new IllegalArgumentException("Escolha o arquivo corePlugins.jar");
      }
   }

   private Path diskJar() {
      List<String> candidates = new ArrayList();
      if (!this.props.loaderJarPath().isBlank()) {
         candidates.add(this.props.loaderJarPath().trim());
      }

      candidates.add("loader/target/corePlugins.jar");
      candidates.add("../loader/target/corePlugins.jar");

      for(String c : candidates) {
         Path p = Path.of(c);
         if (Files.isRegularFile(p, new LinkOption[0])) {
            return p;
         }
      }

      return null;
   }

   private static boolean hasPluginYml(byte[] jar) throws IOException {
      ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar));

      boolean var3;
      label31: {
         ZipEntry e;
         try {
            while((e = zip.getNextEntry()) != null) {
               if (e.getName().equals("plugin.yml")) {
                  var3 = true;
                  break label31;
               }
            }
         } catch (Throwable var5) {
            try {
               zip.close();
            } catch (Throwable var4) {
               var5.addSuppressed(var4);
            }

            throw var5;
         }

         zip.close();
         return false;
      }

      zip.close();
      return var3;
   }

   private static String sha256(byte[] data) {
      try {
         return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
      } catch (NoSuchAlgorithmException e) {
         throw new IllegalStateException(e);
      }
   }

   public static record Info(boolean available, long sizeBytes, String sha256, Instant updatedAt, String source) {
      static Info none() {
         return new Info(false, 0L, (String)null, (Instant)null, (String)null);
      }
   }
}
