package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.model.Product;
import br.com.coreplugins.server.repo.CustomerRepository;
import br.com.coreplugins.server.repo.ProductRepository;
import br.com.coreplugins.server.store.model.PluginReview;
import br.com.coreplugins.server.store.repo.EntitlementRepository;
import br.com.coreplugins.server.store.repo.PluginReviewRepository;
import br.com.coreplugins.server.web.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Avaliações de plugins: só quem comprou avalia (1 a 5 estrelas + comentário opcional), a avaliação aparece na hora
 * na página do plugin, e o admin pode responder, ocultar/mostrar ou apagar.
 */
@Service
public class ReviewService {

    public static final int MAX_COMMENT = 2000;
    public static final int MAX_REPLY = 2000;

    /** Avaliação como aparece na página pública do plugin. O autor sai abreviado ("Maria S."): o e-mail nunca é exposto. */
    public record ReviewView(Long id, String authorName, int rating, String comment, String adminReply,
                             Instant adminReplyAt, Instant createdAt, Instant updatedAt) {
    }

    /** {@code distribution}: quantidade por nota, de 1 a 5 estrelas (índice 0 = 1 estrela). */
    public record ReviewsView(double average, int count, List<Integer> distribution, List<ReviewView> items) {
    }

    /** A avaliação do próprio cliente (inclui o estado "oculta", que só ele e o admin enxergam). */
    public record MineView(int rating, String comment, boolean hidden, String adminReply, Instant adminReplyAt,
                           Instant createdAt, Instant updatedAt) {
    }

    /** {@code canReview}: o cliente comprou o plugin. {@code review}: a avaliação dele, ou null se ainda não avaliou. */
    public record MyReviewView(boolean canReview, MineView review) {
    }

    public record AdminReviewView(Long id, String productId, String productName, Long customerId, String customerName,
                                  String customerEmail, int rating, String comment, boolean hidden, String adminReply,
                                  Instant adminReplyAt, Instant createdAt, Instant updatedAt) {
    }

    private final PluginReviewRepository reviews;
    private final EntitlementRepository entitlements;
    private final ProductRepository products;
    private final CustomerRepository customers;

    public ReviewService(PluginReviewRepository reviews, EntitlementRepository entitlements,
                         ProductRepository products, CustomerRepository customers) {
        this.reviews = reviews;
        this.entitlements = entitlements;
        this.products = products;
        this.customers = customers;
    }

    // ------------------------------------------------------------------ público

    @Transactional(readOnly = true)
    public ReviewsView list(String productId) {
        requireProduct(productId);
        int[] dist = new int[5];
        for (Object[] r : reviews.countByRating(productId)) {
            int stars = ((Number) r[0]).intValue();
            if (stars >= 1 && stars <= 5) {
                dist[stars - 1] = ((Number) r[1]).intValue();
            }
        }
        int count = 0;
        int sum = 0;
        List<Integer> distribution = new ArrayList<>(5);
        for (int i = 0; i < 5; i++) {
            count += dist[i];
            sum += dist[i] * (i + 1);
            distribution.add(dist[i]);
        }
        double average = count == 0 ? 0.0 : Math.round(sum * 10.0 / count) / 10.0;

        List<PluginReview> rows = reviews.findTop100ByProductIdAndHiddenFalseOrderByCreatedAtDesc(productId);
        Map<Long, Customer> authors = customersOf(rows);
        List<ReviewView> items = rows.stream().map(r -> new ReviewView(r.getId(), authorName(authors.get(r.getCustomerId())),
                r.getRating(), r.getComment(), r.getAdminReply(), r.getAdminReplyAt(), r.getCreatedAt(), r.getUpdatedAt())).toList();
        return new ReviewsView(average, count, distribution, items);
    }

    // ------------------------------------------------------------------ cliente

    @Transactional(readOnly = true)
    public MyReviewView mine(Long customerId, String productId) {
        requireProduct(productId);
        boolean owns = entitlements.existsByCustomerIdAndProductId(customerId, productId);
        MineView mine = reviews.findByCustomerIdAndProductId(customerId, productId).map(ReviewService::mineView).orElse(null);
        // Quem já avaliou continua vendo a própria avaliação mesmo que o admin tenha tirado o plugin dele depois.
        return new MyReviewView(owns, mine);
    }

    /** Cria a avaliação ou edita a que já existe. Edição mantém a resposta do admin e o estado oculto. */
    @Transactional(rollbackFor = Exception.class)
    public MineView save(Long customerId, String productId, int rating, String comment) {
        requireProduct(productId);
        if (!entitlements.existsByCustomerIdAndProductId(customerId, productId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Só quem comprou este plugin pode avaliá-lo.");
        }
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException("A nota precisa ser de 1 a 5 estrelas.");
        }
        String c = cleanComment(comment);
        PluginReview r = reviews.findByCustomerIdAndProductId(customerId, productId).orElse(null);
        try {
            if (r == null) {
                r = reviews.saveAndFlush(new PluginReview(productId, customerId, rating, c));
            } else {
                r.edit(rating, c);
                r = reviews.saveAndFlush(r);
            }
        } catch (DataIntegrityViolationException e) {
            // Dois envios ao mesmo tempo: o outro venceu. O cliente só precisa tentar de novo.
            throw new ApiException(HttpStatus.CONFLICT, "Sua avaliação já foi enviada. Recarregue a página para editá-la.");
        }
        return mineView(r);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteMine(Long customerId, String productId) {
        PluginReview r = reviews.findByCustomerIdAndProductId(customerId, productId)
                .orElseThrow(() -> ApiException.notFound("Você ainda não avaliou este plugin."));
        reviews.delete(r);
    }

    // ------------------------------------------------------------------ admin

    /** {@code visibility}: vazio = todas, {@code hidden} = só as ocultas, {@code visible} = só as públicas. */
    @Transactional(readOnly = true)
    public List<AdminReviewView> adminList(String productId, String visibility) {
        String pid = blankToNull(productId);
        String vis = blankToNull(visibility);
        if (vis != null && !vis.equals("hidden") && !vis.equals("visible")) {
            throw new IllegalArgumentException("Filtro inválido.");
        }
        List<PluginReview> rows;
        if (pid == null && vis == null) {
            rows = reviews.findTop300ByOrderByCreatedAtDesc();
        } else if (pid == null) {
            rows = reviews.findTop300ByHiddenOrderByCreatedAtDesc(vis.equals("hidden"));
        } else if (vis == null) {
            rows = reviews.findTop300ByProductIdOrderByCreatedAtDesc(pid);
        } else {
            rows = reviews.findTop300ByProductIdAndHiddenOrderByCreatedAtDesc(pid, vis.equals("hidden"));
        }
        return adminViews(rows);
    }

    /** Os dois campos são opcionais: manda só o que mudou. {@code reply} vazio apaga a resposta. */
    @Transactional(rollbackFor = Exception.class)
    public AdminReviewView adminUpdate(Long id, Boolean hidden, String reply) {
        PluginReview r = reviews.findById(id).orElseThrow(() -> ApiException.notFound("Avaliação não encontrada."));
        if (hidden != null) {
            r.setHidden(hidden);
        }
        if (reply != null) {
            String t = clean(reply, true).trim();
            if (t.length() > MAX_REPLY) {
                throw new IllegalArgumentException("A resposta passa de " + MAX_REPLY + " caracteres.");
            }
            // Só mexe na data se o texto mudou de verdade (salvar de novo a mesma resposta não "renova" ela).
            String current = r.getAdminReply() == null ? "" : r.getAdminReply();
            if (!t.equals(current)) {
                r.reply(t.isEmpty() ? null : t);
            }
        }
        return adminViews(List.of(reviews.save(r))).get(0);
    }

    @Transactional(rollbackFor = Exception.class)
    public void adminDelete(Long id) {
        if (!reviews.existsById(id)) {
            throw ApiException.notFound("Avaliação não encontrada.");
        }
        reviews.deleteById(id);
    }

    // ------------------------------------------------------------------ montagem

    private void requireProduct(String productId) {
        if (productId == null || !products.existsById(productId)) {
            throw ApiException.notFound("Plugin não encontrado.");
        }
    }

    private static MineView mineView(PluginReview r) {
        return new MineView(r.getRating(), r.getComment(), r.isHidden(), r.getAdminReply(), r.getAdminReplyAt(),
                r.getCreatedAt(), r.getUpdatedAt());
    }

    private Map<Long, Customer> customersOf(List<PluginReview> rows) {
        if (rows.isEmpty()) {
            return Map.of();
        }
        return customers.findAllById(rows.stream().map(PluginReview::getCustomerId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Customer::getId, c -> c));
    }

    private List<AdminReviewView> adminViews(List<PluginReview> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Customer> owners = customersOf(rows);
        Map<String, String> names = products.findAllById(rows.stream().map(PluginReview::getProductId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Product::getId, Product::getName));
        return rows.stream().map(r -> {
            Customer c = owners.get(r.getCustomerId());
            return new AdminReviewView(r.getId(), r.getProductId(), names.getOrDefault(r.getProductId(), r.getProductId()),
                    r.getCustomerId(), c == null ? "(conta apagada)" : c.getName(), c == null ? "" : c.getEmail(),
                    r.getRating(), r.getComment(), r.isHidden(), r.getAdminReply(), r.getAdminReplyAt(),
                    r.getCreatedAt(), r.getUpdatedAt());
        }).toList();
    }

    /** "Maria Souza" vira "Maria S."; um nome só fica como está. */
    static String authorName(Customer c) {
        if (c == null || c.getName() == null) {
            return "Cliente";
        }
        String[] parts = clean(c.getName(), false).trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return "Cliente";
        }
        String first = parts[0].length() > 24 ? parts[0].substring(0, 24) : parts[0];
        if (parts.length == 1) {
            return first;
        }
        String last = parts[parts.length - 1];
        return first + " " + last.substring(0, last.offsetByCodePoints(0, 1)).toUpperCase() + ".";
    }

    private static String cleanComment(String comment) {
        String t = clean(comment, true).trim();
        if (t.length() > MAX_COMMENT) {
            throw new IllegalArgumentException("O comentário passa de " + MAX_COMMENT + " caracteres.");
        }
        return t.isEmpty() ? null : t;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    /** Remove caracteres de controle (menos quebra de linha e tab, se permitido). */
    private static String clean(String s, boolean multiline) {
        if (s == null) {
            return "";
        }
        String t = s.replace("\r\n", "\n").replace('\r', '\n');
        if (!multiline) {
            t = t.replace('\n', ' ');
        }
        return t.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "");
    }
}
