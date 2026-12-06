package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.store.model.BugAttachment;
import br.com.coreplugins.server.store.model.BugReport;
import br.com.coreplugins.server.store.repo.BugAttachmentRepository;
import br.com.coreplugins.server.store.repo.BugReportRepository;
import br.com.coreplugins.server.web.ApiException;
import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class BugReportService {
   public static final int MAX_FILES = 5;
   public static final int MAX_FILE_BYTES = 5242880;
   public static final int MAX_TOTAL_BYTES = 15728640;
   private static final int MAX_PER_HOUR = 5;
   private static final Set<String> PLATFORMS = Set.of("bukkit", "bungee", "velocity", "site");
   private static final Set<String> STATUSES = Set.of("OPEN", "IN_REVIEW", "RESOLVED", "REJECTED");
   private final BugReportRepository bugs;
   private final BugAttachmentRepository attachments;
   private final ProductRepository products;
   private final CustomerRepository customers;

   public BugReportService(BugReportRepository bugs, BugAttachmentRepository attachments, ProductRepository products, CustomerRepository customers) {
      this.bugs = bugs;
      this.attachments = attachments;
      this.products = products;
      this.customers = customers;
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public BugView create(Customer customer, String title, String description, String productId, String platform, List<MultipartFile> files) throws IOException {
      String t = text(title, false).trim();
      String d = text(description, true).trim();
      if (t.length() >= 5 && t.length() <= 120) {
         if (d.length() >= 10 && d.length() <= 4000) {
            String pid = blankToNull(productId);
            if (pid != null && !this.products.existsById(pid)) {
               throw new IllegalArgumentException("Plugin não encontrado.");
            } else {
               String plat = blankToNull(platform);
               if (plat != null && !PLATFORMS.contains(plat)) {
                  throw new IllegalArgumentException("Plataforma inválida.");
               } else if (this.bugs.countByCustomerIdAndCreatedAtAfter(customer.getId(), Instant.now().minus(1L, ChronoUnit.HOURS)) >= 5L) {
                  throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Você enviou muitos reports em pouco tempo. Tente de novo daqui a pouco.");
               } else {
                  List<MultipartFile> real = files == null ? List.of() : files.stream().filter((fx) -> fx != null && !fx.isEmpty()).toList();
                  if (real.size() > 5) {
                     throw new IllegalArgumentException("Envie no máximo 5 anexos.");
                  } else {
                     List<Object[]> checked = new ArrayList();
                     long total = 0L;

                     for(MultipartFile f : real) {
                        if (f.getSize() > 5242880L) {
                           throw new IllegalArgumentException("O arquivo \"" + safeName(f.getOriginalFilename()) + "\" passa de 5 MB.");
                        }

                        byte[] bytes = f.getBytes();
                        total += (long)bytes.length;
                        if (total > 15728640L) {
                           throw new IllegalArgumentException("Os anexos passam de 15 MB no total.");
                        }

                        String name = safeName(f.getOriginalFilename());
                        String type = detectType(bytes, name);
                        if (type == null) {
                           throw new IllegalArgumentException("Formato não aceito em \"" + name + "\". Envie PNG, JPG, WebP, GIF, .log ou .txt.");
                        }

                        checked.add(new Object[]{withExtension(name, type), type, bytes});
                     }

                     BugReport saved = (BugReport)this.bugs.save(new BugReport(customer.getId(), t, d, pid, plat));

                     for(Object[] c : checked) {
                        this.attachments.save(new BugAttachment(saved.getId(), (String)c[0], (String)c[1], (byte[])c[2]));
                     }

                     return (BugView)this.clientViews(List.of(saved)).get(0);
                  }
               }
            }
         } else {
            throw new IllegalArgumentException("A descrição precisa ter de 10 a 4000 caracteres.");
         }
      } else {
         throw new IllegalArgumentException("O título precisa ter de 5 a 120 caracteres.");
      }
   }

   @Transactional(
      readOnly = true
   )
   public List<BugView> mine(Long customerId) {
      return this.clientViews(this.bugs.findTop100ByCustomerIdOrderByCreatedAtDesc(customerId));
   }

   @Transactional(
      readOnly = true
   )
   public Download mineAttachment(Long customerId, Long reportId, Long attachmentId) {
      if (!this.bugs.existsByIdAndCustomerId(reportId, customerId)) {
         throw ApiException.notFound("Anexo não encontrado.");
      } else {
         return this.content(reportId, attachmentId);
      }
   }

   @Transactional(
      readOnly = true
   )
   public List<AdminBugView> adminList(String status) {
      String s = blankToNull(status);
      if (s != null && !STATUSES.contains(s)) {
         throw new IllegalArgumentException("Status inválido.");
      } else {
         List<BugReport> rows = s == null ? this.bugs.findTop200ByOrderByCreatedAtDesc() : this.bugs.findTop200ByStatusOrderByCreatedAtDesc(s);
         return this.adminViews(rows);
      }
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public AdminBugView adminUpdate(Long id, String status, String note) {
      BugReport r = this.bugs.findById(id).orElseThrow(() -> ApiException.notFound("Report não encontrado."));
      if (status != null && !status.isBlank()) {
         if (!STATUSES.contains(status)) {
            throw new IllegalArgumentException("Status inválido.");
         }

         r.setStatus(status);
      }

      if (note != null) {
         String n = text(note, true).trim();
         if (n.length() > 2000) {
            throw new IllegalArgumentException("A resposta passa de 2000 caracteres.");
         }

         r.setAdminNote(n.isEmpty() ? null : n);
      }

      r.touch();
      return this.adminViews(List.of(this.bugs.save(r))).get(0);
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public void adminDelete(Long id) {
      if (!this.bugs.existsById(id)) {
         throw ApiException.notFound("Report não encontrado.");
      } else {
         this.attachments.deleteByReportId(id);
         this.bugs.deleteById(id);
      }
   }

   @Transactional(
      readOnly = true
   )
   public Download adminAttachment(Long reportId, Long attachmentId) {
      return this.content(reportId, attachmentId);
   }

   private Download content(Long reportId, Long attachmentId) {
      List<Object[]> rows = this.attachments.findContent(reportId, attachmentId);
      if (rows.isEmpty()) {
         throw ApiException.notFound("Anexo não encontrado.");
      } else {
         Object[] r = rows.get(0);
         return new Download((String)r[0], (String)r[1], (byte[])r[2]);
      }
   }

   private Map<Long, List<AttachmentView>> attachmentsOf(List<BugReport> rows) {
      if (rows.isEmpty()) {
         return Map.of();
      } else {
         Map<Long, List<AttachmentView>> out = new HashMap<>();

         for(Object[] r : this.attachments.findMeta(rows.stream().map(BugReport::getId).toList())) {
            out.computeIfAbsent((Long)r[0], (k) -> new ArrayList<>()).add(new AttachmentView((Long)r[1], (String)r[2], (String)r[3], ((Number)r[4]).intValue()));
         }

         return out;
      }
   }

   private Map<String, String> productNames(List<BugReport> rows) {
      Set<String> ids = rows.stream().map(BugReport::getProductId).filter(Objects::nonNull).collect(Collectors.toSet());
      return ids.isEmpty() ? Map.of() : this.products.findAllById(ids).stream().collect(Collectors.toMap(Product::getId, Product::getName));
   }

   private List<BugView> clientViews(List<BugReport> rows) {
      Map<Long, List<AttachmentView>> att = this.attachmentsOf(rows);
      Map<String, String> names = this.productNames(rows);
      return rows.stream().map((r) -> new BugView(r.getId(), r.getTitle(), r.getDescription(), r.getProductId(), r.getProductId() == null ? null : names.get(r.getProductId()), r.getPlatform(), r.getStatus(), r.getAdminNote(), r.getCreatedAt(), r.getUpdatedAt(), att.getOrDefault(r.getId(), List.of()))).toList();
   }

   private List<AdminBugView> adminViews(List<BugReport> rows) {
      Map<Long, List<AttachmentView>> att = this.attachmentsOf(rows);
      Map<String, String> names = this.productNames(rows);
      Map<Long, Customer> owners = this.customers.findAllById(rows.stream().map(BugReport::getCustomerId).collect(Collectors.toSet())).stream().collect(Collectors.toMap(Customer::getId, (c) -> c));
      return rows.stream().map((r) -> {
         Customer c = owners.get(r.getCustomerId());
         return new AdminBugView(r.getId(), r.getCustomerId(), c == null ? "(conta apagada)" : c.getName(), c == null ? "" : c.getEmail(), r.getTitle(), r.getDescription(), r.getProductId(), r.getProductId() == null ? null : names.get(r.getProductId()), r.getPlatform(), r.getStatus(), r.getAdminNote(), r.getCreatedAt(), r.getUpdatedAt(), att.getOrDefault(r.getId(), List.of()));
      }).toList();
   }

   private static String blankToNull(String s) {
      return s != null && !s.isBlank() ? s.trim() : null;
   }

   private static String text(String s, boolean multiline) {
      if (s == null) {
         return "";
      } else {
         String clean = s.replace("\r\n", "\n").replace('\r', '\n');
         if (!multiline) {
            clean = clean.replace('\n', ' ');
         }

         return clean.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "");
      }
   }

   static String safeName(String original) {
      String n = original == null ? "" : original.replace('\\', '/');
      n = n.substring(n.lastIndexOf(47) + 1).replaceAll("[^A-Za-z0-9._ -]", "_").trim();
      if (n.isEmpty()) {
         n = "arquivo";
      }

      return n.length() > 80 ? n.substring(n.length() - 80) : n;
   }

   private static String withExtension(String name, String type) {
      String var10000;
      switch (type) {
         case "image/png" -> var10000 = ".png";
         case "image/jpeg" -> var10000 = ".jpg";
         case "image/gif" -> var10000 = ".gif";
         case "image/webp" -> var10000 = ".webp";
         default -> var10000 = null;
      }

      String ext = var10000;
      if (ext == null) {
         return name;
      } else {
         String lower = name.toLowerCase(Locale.ROOT);
         boolean ok = lower.endsWith(ext) || ext.equals(".jpg") && lower.endsWith(".jpeg");
         return ok ? name : name + ext;
      }
   }

   static String detectType(byte[] b, String name) {
      if (b.length >= 8 && (b[0] & 255) == 137 && b[1] == 80 && b[2] == 78 && b[3] == 71) {
         return "image/png";
      } else if (b.length >= 3 && (b[0] & 255) == 255 && (b[1] & 255) == 216 && (b[2] & 255) == 255) {
         return "image/jpeg";
      } else if (b.length >= 6 && b[0] == 71 && b[1] == 73 && b[2] == 70 && b[3] == 56) {
         return "image/gif";
      } else if (b.length >= 12 && b[0] == 82 && b[1] == 73 && b[2] == 70 && b[3] == 70 && b[8] == 87 && b[9] == 69 && b[10] == 66 && b[11] == 80) {
         return "image/webp";
      } else {
         String lower = name.toLowerCase(Locale.ROOT);
         return (lower.endsWith(".log") || lower.endsWith(".txt")) && looksLikeText(b) ? "text/plain" : null;
      }
   }

   private static boolean looksLikeText(byte[] b) {
      int n = Math.min(b.length, 16384);

      for(int i = 0; i < n; ++i) {
         if (b[i] == 0) {
            return false;
         }
      }

      return true;
   }

   public static record AttachmentView(Long id, String fileName, String contentType, int sizeBytes) {
   }

   public static record BugView(Long id, String title, String description, String productId, String productName, String platform, String status, String adminNote, Instant createdAt, Instant updatedAt, List attachments) {
   }

   public static record AdminBugView(Long id, Long customerId, String customerName, String customerEmail, String title, String description, String productId, String productName, String platform, String status, String adminNote, Instant createdAt, Instant updatedAt, List attachments) {
   }

   public static record Download(String fileName, String contentType, byte[] data) {
   }
}
