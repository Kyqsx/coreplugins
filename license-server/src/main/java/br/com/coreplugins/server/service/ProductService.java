package br.com.coreplugins.server.service;

import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.model.ProductImage;
import br.com.coreplugins.server.model.ProductJar;
import br.com.coreplugins.server.model.ProductVersion;
import br.com.coreplugins.server.repo.ProductImageRepository;
import br.com.coreplugins.server.repo.ProductJarRepository;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.repo.ProductVersionRepository;
import br.com.coreplugins.server.repo.ServerProductRepository;
import br.com.coreplugins.server.store.repo.EntitlementRepository;
import br.com.coreplugins.server.store.repo.PluginReviewRepository;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProductService {
   private static final Pattern SAFE = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");
   private final ProductRepository products;
   private final ProductVersionRepository versions;
   private final ServerProductRepository serverProducts;
   private final EntitlementRepository entitlements;
   private final ProductJarRepository jars;
   private final ProductImageRepository images;
   private final PluginReviewRepository reviews;
   public static final int MAX_IMAGE_BYTES = 5242880;
   public static final int MAX_IMAGES_PER_PRODUCT = 10;
   private static final Pattern YT_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");
   private static final Pattern YT_URL = Pattern.compile("^(?:https?://)?(?:www\\.|m\\.|music\\.)?(youtube\\.com|youtube-nocookie\\.com|youtu\\.be)/(.*)$", 2);
   private static final Pattern YT_SHORT = Pattern.compile("^([A-Za-z0-9_-]{11})(?:[/?#&].*)?$");
   private static final Pattern YT_PATH = Pattern.compile("^(?:embed/|shorts/|live/|v/)([A-Za-z0-9_-]{11})(?:[/?#&].*)?$");
   private static final Pattern YT_WATCH = Pattern.compile("^watch\\?(?:.*&)?v=([A-Za-z0-9_-]{11})(?:[&#].*)?$");

   public ProductService(ProductRepository products, ProductVersionRepository versions, ServerProductRepository serverProducts, EntitlementRepository entitlements, ProductJarRepository jars, ProductImageRepository images, PluginReviewRepository reviews) {
      this.products = products;
      this.versions = versions;
      this.serverProducts = serverProducts;
      this.entitlements = entitlements;
      this.jars = jars;
      this.images = images;
      this.reviews = reviews;
   }

   public static void requireSafe(String value, String what) {
      if (value == null || !SAFE.matcher(value).matches() || value.contains("..")) {
         throw new IllegalArgumentException(what + " inválido (use letras, números, ponto, hífen e sublinhado)");
      }
   }

   @Transactional
   public Product create(String id, String name, String description, Integer priceCents, String category, String command) {
      requireSafe(id, "id");
      if (this.products.existsById(id)) {
         throw new IllegalArgumentException("Produto '" + id + "' já existe");
      } else {
         Product p = new Product(id, name, description);
         p.setPriceCents(priceCents);
         p.setCategory(category);
         p.setCommand(command);
         return (Product)this.products.save(p);
      }
   }

   @Transactional
   public ProductVersion addVersion(String productId, String version, MultipartFile file, boolean makeLatest) throws IOException {
      return this.addVersion(productId, version, file, makeLatest, (String)null);
   }

   @Transactional
   public ProductVersion addVersion(String productId, String version, MultipartFile file, boolean makeLatest, String changelog) throws IOException {
      requireSafe(version, "version");
      String notes = cleanChangelog(changelog);
      Product product = (Product)this.products.findById(productId).orElseThrow(() -> new IllegalArgumentException("Produto '" + productId + "' não existe"));
      if (this.versions.findByProductIdAndVersion(productId, version).isPresent()) {
         throw new IllegalArgumentException("Versão " + version + " já existe (versões são imutáveis)");
      } else {
         byte[] bytes = file.getBytes();
         String platforms = detectPlatforms(bytes);
         ProductVersion pv = new ProductVersion(productId, version, sha256(bytes), (long)bytes.length);
         pv.setPlatforms(platforms);
         pv.setChangelog(notes);
         pv = (ProductVersion)this.versions.save(pv);
         this.jars.save(new ProductJar(pv, bytes));
         if (makeLatest) {
            product.setLatestVersion(version);
         }

         return pv;
      }
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public ProductVersion updateVersion(String productId, String oldVersion, String newVersion, MultipartFile file) throws IOException {
      requireSafe(oldVersion, "version");
      Product product = (Product)this.products.findById(productId).orElseThrow(() -> new IllegalArgumentException("Produto '" + productId + "' não existe"));
      ProductVersion pv = (ProductVersion)this.versions.findByProductIdAndVersion(productId, oldVersion).orElseThrow(() -> new IllegalArgumentException("Versão " + oldVersion + " não existe"));
      String target = newVersion != null && !newVersion.isBlank() ? newVersion.trim() : oldVersion;
      requireSafe(target, "version");
      boolean rename = !target.equals(oldVersion);
      boolean replaceJar = file != null && !file.isEmpty();
      if (!rename && !replaceJar) {
         throw new IllegalArgumentException("Nada para alterar: informe um novo número de versão e/ou um novo jar");
      } else if (rename && this.versions.findByProductIdAndVersion(productId, target).isPresent()) {
         throw new IllegalArgumentException("Já existe a versão " + target);
      } else {
         byte[] bytes = null;
         String platforms = null;
         if (replaceJar) {
            bytes = file.getBytes();
            platforms = detectPlatforms(bytes);
         }

         if (rename) {
            pv.setVersion(target);
            if (oldVersion.equals(product.getLatestVersion())) {
               product.setLatestVersion(target);
            }

            this.serverProducts.repinVersion(productId, oldVersion, target);
         }

         if (replaceJar) {
            pv.setSha256(sha256(bytes));
            pv.setSizeBytes((long)bytes.length);
            pv.setPlatforms(platforms);
         }

         this.versions.saveAndFlush(pv);
         if (replaceJar) {
            ProductJar jar = (ProductJar)this.jars.findById(pv.getId()).orElseGet(() -> new ProductJar(pv, (byte[])null));
            jar.setData(bytes);
            this.jars.save(jar);
         }

         return pv;
      }
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public void deleteVersion(String productId, String version) throws IOException {
      requireSafe(version, "version");
      Product product = (Product)this.products.findById(productId).orElseThrow(() -> new IllegalArgumentException("Produto '" + productId + "' não existe"));
      ProductVersion pv = (ProductVersion)this.versions.findByProductIdAndVersion(productId, version).orElseThrow(() -> new IllegalArgumentException("Versão " + version + " não existe"));
      this.versions.delete(pv);
      this.versions.flush();
      if (version.equals(product.getLatestVersion())) {
         product.setLatestVersion(this.versions.findByProductIdOrderByCreatedAtDesc(productId).stream().map(ProductVersion::getVersion).findFirst().orElse(null));
      }

      this.serverProducts.repinVersion(productId, version, (String)null);
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public void deleteProduct(String productId) throws IOException {
      requireSafe(productId, "id");
      Product product = (Product)this.products.findById(productId).orElseThrow(() -> new IllegalArgumentException("Produto '" + productId + "' não existe"));
      this.serverProducts.deleteByProductId(productId);
      this.entitlements.deleteByProductId(productId);
      this.images.deleteByProductId(productId);
      this.reviews.deleteByProductId(productId);
      this.versions.deleteAll(this.versions.findByProductIdOrderByCreatedAtDesc(productId));
      this.products.delete(product);
      this.products.flush();
   }

   @Transactional
   public ProductVersion setChangelog(String productId, String version, String changelog) {
      ProductVersion pv = (ProductVersion)this.versions.findByProductIdAndVersion(productId, version).orElseThrow(() -> new IllegalArgumentException("Versão " + version + " não existe"));
      pv.setChangelog(cleanChangelog(changelog));
      return pv;
   }

   static String cleanChangelog(String text) {
      if (text != null && !text.isBlank()) {
         String t = text.strip();
         if (t.length() > 4000) {
            throw new IllegalArgumentException("Notas da versão longas demais (máximo 4000 caracteres)");
         } else {
            return t;
         }
      } else {
         return null;
      }
   }

   @Transactional(
      readOnly = true
   )
   public Optional<byte[]> jarBytes(Long versionId) {
      return this.jars.findData(versionId);
   }

   public static String parseYoutubeId(String input) {
      if (input != null && !input.isBlank()) {
         String t = input.trim();
         if (YT_ID.matcher(t).matches()) {
            return t;
         } else {
            Matcher m = YT_URL.matcher(t);
            if (m.matches()) {
               String host = m.group(1).toLowerCase();
               String rest = m.group(2);
               Matcher id = host.equals("youtu.be") ? YT_SHORT.matcher(rest) : YT_PATH.matcher(rest);
               if (id.matches()) {
                  return id.group(1);
               }

               if (!host.equals("youtu.be")) {
                  Matcher w = YT_WATCH.matcher(rest);
                  if (w.matches()) {
                     return w.group(1);
                  }
               }
            }

            throw new IllegalArgumentException("Link do YouTube inválido. Cole o endereço do vídeo (youtube.com/watch?v=… ou youtu.be/…).");
         }
      } else {
         return null;
      }
   }

   static String detectImageType(byte[] b) {
      if (b.length >= 8 && (b[0] & 255) == 137 && b[1] == 80 && b[2] == 78 && b[3] == 71 && b[4] == 13 && b[5] == 10 && b[6] == 26 && b[7] == 10) {
         return "image/png";
      } else if (b.length >= 3 && (b[0] & 255) == 255 && (b[1] & 255) == 216 && (b[2] & 255) == 255) {
         return "image/jpeg";
      } else if (b.length >= 6 && b[0] == 71 && b[1] == 73 && b[2] == 70 && b[3] == 56 && (b[4] == 55 || b[4] == 57) && b[5] == 97) {
         return "image/gif";
      } else {
         return b.length >= 12 && b[0] == 82 && b[1] == 73 && b[2] == 70 && b[3] == 70 && b[8] == 87 && b[9] == 69 && b[10] == 66 && b[11] == 80 ? "image/webp" : null;
      }
   }

   private Product requireProduct(String productId) {
      return (Product)this.products.findById(productId).orElseThrow(() -> new IllegalArgumentException("Produto '" + productId + "' não existe"));
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public ImageMeta addImage(String productId, MultipartFile file) throws IOException {
      this.requireProduct(productId);
      if (file != null && !file.isEmpty()) {
         if (file.getSize() > 5242880L) {
            throw new IllegalArgumentException("Imagem grande demais (máximo 5 MB).");
         } else if (this.images.countByProduct(productId) >= 10L) {
            throw new IllegalArgumentException("Limite de 10 imagens por plugin. Apague alguma antes.");
         } else {
            byte[] bytes = file.getBytes();
            String type = detectImageType(bytes);
            if (type == null) {
               throw new IllegalArgumentException("Formato não aceito. Envie PNG, JPG, WebP ou GIF.");
            } else {
               ProductImage saved = (ProductImage)this.images.save(new ProductImage(productId, this.images.maxPosition(productId) + 1, type, bytes));
               return new ImageMeta(saved.getId(), saved.getPosition(), saved.getContentType(), saved.getSizeBytes());
            }
         }
      } else {
         throw new IllegalArgumentException("Escolha uma imagem.");
      }
   }

   @Transactional(
      readOnly = true
   )
   public List<ImageMeta> listImages(String productId) {
      this.requireProduct(productId);
      return this.images.findMeta(productId).stream().map((r) -> new ImageMeta((Long)r[0], ((Number)r[1]).intValue(), (String)r[2], ((Number)r[3]).intValue())).toList();
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public void deleteImage(String productId, Long imageId) {
      this.requireProduct(productId);
      if (this.images.findIdIfOwned(productId, imageId).isEmpty()) {
         throw new IllegalArgumentException("Imagem não existe neste plugin.");
      } else {
         this.images.deleteById(imageId);
         this.images.flush();
         this.renumber(productId, this.images.findIds(productId));
      }
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public void reorderImages(String productId, List<Long> orderedIds) {
      this.requireProduct(productId);
      List<Long> current = this.images.findIds(productId);
      Set<Long> want = orderedIds == null ? Set.of() : new HashSet<>(orderedIds);
      if (orderedIds != null && want.size() == orderedIds.size() && want.equals(new HashSet<>(current))) {
         this.renumber(productId, orderedIds);
      } else {
         throw new IllegalArgumentException("A ordem precisa conter exatamente as imagens do plugin.");
      }
   }

   private void renumber(String productId, List<Long> ordered) {
      int pos = 0;

      for(Long id : ordered) {
         this.images.updatePosition(id, pos++);
      }

   }

   @Transactional(
      readOnly = true
   )
   public Map<String, List<Long>> imageIdsByProduct() {
      Map<String, List<Long>> out = new HashMap<>();

      for(Object[] r : this.images.findAllRefs()) {
         out.computeIfAbsent((String)r[0], (k) -> new ArrayList<>()).add((Long)r[1]);
      }

      return out;
   }

   @Transactional(
      readOnly = true
   )
   public List<Long> imageIds(String productId) {
      return this.images.findIds(productId);
   }

   @Transactional(
      readOnly = true
   )
   public Optional<ImageContent> imageContent(String productId, Long imageId) {
      List<Object[]> rows = this.images.findContent(productId, imageId);
      return rows.isEmpty() ? Optional.empty() : Optional.of(new ImageContent((String)rows.get(0)[0], (byte[])rows.get(0)[1]));
   }

   static String detectPlatforms(byte[] jar) throws IOException {
      boolean bukkit = false;
      boolean bungee = false;
      boolean velocity = false;
      ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar));

      ZipEntry e;
      try {
         while((e = zip.getNextEntry()) != null) {
            switch (e.getName()) {
               case "plugin.yml":
                  bukkit = true;
                  break;
               case "bungee.yml":
                  bungee = true;
                  break;
               case "velocity-plugin.json":
                  velocity = true;
            }
         }
      } catch (Throwable var9) {
         try {
            zip.close();
         } catch (Throwable var8) {
            var9.addSuppressed(var8);
         }

         throw var9;
      }

      zip.close();
      ArrayList found = new ArrayList();
      if (bukkit) {
         found.add("bukkit");
      }

      if (bungee) {
         found.add("bungee");
      }

      if (velocity) {
         found.add("velocity");
      }

      if (found.isEmpty()) {
         throw new IllegalArgumentException("O jar precisa conter plugin.yml (Bukkit), bungee.yml (BungeeCord) ou velocity-plugin.json (Velocity) na raiz");
      } else {
         return String.join(",", found);
      }
   }

   static String sha256(byte[] data) {
      try {
         return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
      } catch (NoSuchAlgorithmException e) {
         throw new IllegalStateException(e);
      }
   }

   public static record ImageMeta(Long id, int position, String contentType, int sizeBytes) {
   }

   public static record ImageContent(String contentType, byte[] data) {
   }
}
