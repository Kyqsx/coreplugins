package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.store.model.PluginReview;
import br.com.coreplugins.server.store.repo.EntitlementRepository;
import br.com.coreplugins.server.store.repo.PluginReviewRepository;
import br.com.coreplugins.server.web.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {
   public static final int MAX_COMMENT = 2000;
   public static final int MAX_REPLY = 2000;
   private final PluginReviewRepository reviews;
   private final EntitlementRepository entitlements;
   private final ProductRepository products;
   private final CustomerRepository customers;

   public ReviewService(PluginReviewRepository reviews, EntitlementRepository entitlements, ProductRepository products, CustomerRepository customers) {
      this.reviews = reviews;
      this.entitlements = entitlements;
      this.products = products;
      this.customers = customers;
   }

   @Transactional(
      readOnly = true
   )
   public ReviewsView list(String productId) {
      this.requireProduct(productId);
      int[] dist = new int[5];

      for(Object[] r : this.reviews.countByRating(productId)) {
         int stars = ((Number)r[0]).intValue();
         if (stars >= 1 && stars <= 5) {
            dist[stars - 1] = ((Number)r[1]).intValue();
         }
      }

      int count = 0;
      int sum = 0;
      List<Integer> distribution = new ArrayList<>(5);

      for(int i = 0; i < 5; ++i) {
         count += dist[i];
         sum += dist[i] * (i + 1);
         distribution.add(dist[i]);
      }

      double average = count == 0 ? (double)0.0F : (double)Math.round((double)sum * (double)10.0F / (double)count) / (double)10.0F;
      List<PluginReview> rows = this.reviews.findTop100ByProductIdAndHiddenFalseOrderByCreatedAtDesc(productId);
      Map<Long, Customer> authors = this.customersOf(rows);
      List<ReviewView> items = rows.stream().map((rx) -> new ReviewView(rx.getId(), authorName(authors.get(rx.getCustomerId())), rx.getRating(), rx.getComment(), rx.getAdminReply(), rx.getAdminReplyAt(), rx.getCreatedAt(), rx.getUpdatedAt())).toList();
      return new ReviewsView(average, count, distribution, items);
   }

   @Transactional(
      readOnly = true
   )
   public MyReviewView mine(Long customerId, String productId) {
      this.requireProduct(productId);
      boolean owns = this.entitlements.existsByCustomerIdAndProductId(customerId, productId);
      MineView mine = this.reviews.findByCustomerIdAndProductId(customerId, productId).map(ReviewService::mineView).orElse(null);
      return new MyReviewView(owns, mine);
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public MineView save(Long customerId, String productId, int rating, String comment) {
      this.requireProduct(productId);
      if (!this.entitlements.existsByCustomerIdAndProductId(customerId, productId)) {
         throw new ApiException(HttpStatus.FORBIDDEN, "Só quem comprou este plugin pode avaliá-lo.");
      } else if (rating >= 1 && rating <= 5) {
         String c = cleanComment(comment);
         PluginReview r = this.reviews.findByCustomerIdAndProductId(customerId, productId).orElse(null);

         try {
            if (r == null) {
               r = (PluginReview)this.reviews.saveAndFlush(new PluginReview(productId, customerId, rating, c));
            } else {
               r.edit(rating, c);
               r = (PluginReview)this.reviews.saveAndFlush(r);
            }
         } catch (DataIntegrityViolationException var8) {
            throw new ApiException(HttpStatus.CONFLICT, "Sua avaliação já foi enviada. Recarregue a página para editá-la.");
         }

         return mineView(r);
      } else {
         throw new IllegalArgumentException("A nota precisa ser de 1 a 5 estrelas.");
      }
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public void deleteMine(Long customerId, String productId) {
      PluginReview r = (PluginReview)this.reviews.findByCustomerIdAndProductId(customerId, productId).orElseThrow(() -> ApiException.notFound("Você ainda não avaliou este plugin."));
      this.reviews.delete(r);
   }

   @Transactional(
      readOnly = true
   )
   public List<AdminReviewView> adminList(String productId, String visibility) {
      String pid = blankToNull(productId);
      String vis = blankToNull(visibility);
      if (vis != null && !vis.equals("hidden") && !vis.equals("visible")) {
         throw new IllegalArgumentException("Filtro inválido.");
      } else {
         List<PluginReview> rows;
         if (pid == null && vis == null) {
            rows = this.reviews.findTop300ByOrderByCreatedAtDesc();
         } else if (pid == null) {
            rows = this.reviews.findTop300ByHiddenOrderByCreatedAtDesc(vis.equals("hidden"));
         } else if (vis == null) {
            rows = this.reviews.findTop300ByProductIdOrderByCreatedAtDesc(pid);
         } else {
            rows = this.reviews.findTop300ByProductIdAndHiddenOrderByCreatedAtDesc(pid, vis.equals("hidden"));
         }

         return this.adminViews(rows);
      }
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public AdminReviewView adminUpdate(Long id, Boolean hidden, String reply) {
      PluginReview r = (PluginReview)this.reviews.findById(id).orElseThrow(() -> ApiException.notFound("Avaliação não encontrada."));
      if (hidden != null) {
         r.setHidden(hidden);
      }

      if (reply != null) {
         String t = clean(reply, true).trim();
         if (t.length() > 2000) {
            throw new IllegalArgumentException("A resposta passa de 2000 caracteres.");
         }

         String current = r.getAdminReply() == null ? "" : r.getAdminReply();
         if (!t.equals(current)) {
            r.reply(t.isEmpty() ? null : t);
         }
      }

      return (AdminReviewView)this.adminViews(List.of((PluginReview)this.reviews.save(r))).get(0);
   }

   @Transactional(
      rollbackFor = {Exception.class}
   )
   public void adminDelete(Long id) {
      if (!this.reviews.existsById(id)) {
         throw ApiException.notFound("Avaliação não encontrada.");
      } else {
         this.reviews.deleteById(id);
      }
   }

   private void requireProduct(String productId) {
      if (productId == null || !this.products.existsById(productId)) {
         throw ApiException.notFound("Plugin não encontrado.");
      }
   }

   private static MineView mineView(PluginReview r) {
      return new MineView(r.getRating(), r.getComment(), r.isHidden(), r.getAdminReply(), r.getAdminReplyAt(), r.getCreatedAt(), r.getUpdatedAt());
   }

   private Map<Long, Customer> customersOf(List<PluginReview> rows) {
      return rows.isEmpty() ? Map.of() : this.customers.findAllById(rows.stream().map(PluginReview::getCustomerId).collect(Collectors.toSet())).stream().collect(Collectors.toMap(Customer::getId, (c) -> c));
   }

   private List<AdminReviewView> adminViews(List<PluginReview> rows) {
      if (rows.isEmpty()) {
         return List.of();
      } else {
         Map<Long, Customer> owners = this.customersOf(rows);
         Map<String, String> names = this.products.findAllById(rows.stream().map(PluginReview::getProductId).collect(Collectors.toSet())).stream().collect(Collectors.toMap(Product::getId, Product::getName));
         return rows.stream().map((r) -> {
            Customer c = owners.get(r.getCustomerId());
            return new AdminReviewView(r.getId(), r.getProductId(), names.getOrDefault(r.getProductId(), r.getProductId()), r.getCustomerId(), c == null ? "(conta apagada)" : c.getName(), c == null ? "" : c.getEmail(), r.getRating(), r.getComment(), r.isHidden(), r.getAdminReply(), r.getAdminReplyAt(), r.getCreatedAt(), r.getUpdatedAt());
         }).toList();
      }
   }

   static String authorName(Customer c) {
      if (c != null && c.getName() != null) {
         String[] parts = clean(c.getName(), false).trim().split("\\s+");
         if (parts.length != 0 && !parts[0].isEmpty()) {
            String first = parts[0].length() > 24 ? parts[0].substring(0, 24) : parts[0];
            if (parts.length == 1) {
               return first;
            } else {
               String last = parts[parts.length - 1];
               return first + " " + last.substring(0, last.offsetByCodePoints(0, 1)).toUpperCase() + ".";
            }
         } else {
            return "Cliente";
         }
      } else {
         return "Cliente";
      }
   }

   private static String cleanComment(String comment) {
      String t = clean(comment, true).trim();
      if (t.length() > 2000) {
         throw new IllegalArgumentException("O comentário passa de 2000 caracteres.");
      } else {
         return t.isEmpty() ? null : t;
      }
   }

   private static String blankToNull(String s) {
      return s != null && !s.isBlank() ? s.trim() : null;
   }

   private static String clean(String s, boolean multiline) {
      if (s == null) {
         return "";
      } else {
         String t = s.replace("\r\n", "\n").replace('\r', '\n');
         if (!multiline) {
            t = t.replace('\n', ' ');
         }

         return t.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "");
      }
   }

   public static record ReviewView(Long id, String authorName, int rating, String comment, String adminReply, Instant adminReplyAt, Instant createdAt, Instant updatedAt) {
   }

   public static record ReviewsView(double average, int count, List distribution, List items) {
   }

   public static record MineView(int rating, String comment, boolean hidden, String adminReply, Instant adminReplyAt, Instant createdAt, Instant updatedAt) {
   }

   public static record MyReviewView(boolean canReview, MineView review) {
   }

   public static record AdminReviewView(Long id, String productId, String productName, Long customerId, String customerName, String customerEmail, int rating, String comment, boolean hidden, String adminReply, Instant adminReplyAt, Instant createdAt, Instant updatedAt) {
   }
}
