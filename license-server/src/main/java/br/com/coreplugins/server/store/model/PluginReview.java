package br.com.coreplugins.server.store.model;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Avaliação de um plugin por quem comprou (1 a 5 estrelas + comentário opcional). Uma por cliente e por plugin.
 * Sem chave estrangeira (como os reports de bug): o histórico não impede apagar o plugin; quem apaga o plugin
 * apaga as avaliações dele junto (ProductService.deleteProduct).
 */
@Entity
@Table(name = "plugin_reviews",
        uniqueConstraints = @UniqueConstraint(name = "uq_plugin_reviews_customer_product", columnNames = {"customer_id", "product_id"}),
        indexes = {@Index(name = "idx_plugin_reviews_product", columnList = "product_id"),
                @Index(name = "idx_plugin_reviews_created", columnList = "created_at")})
public class PluginReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "product_id", nullable = false, length = 64)
    private String productId;
    @Column(name = "customer_id", nullable = false)
    private Long customerId;
    @Column(nullable = false)
    private int rating;
    @Column(columnDefinition = "text")
    private String comment;
    /** Oculta pelo admin: some da página pública, mas o autor continua vendo a própria avaliação (marcada como oculta). */
    @Column(name = "is_hidden", nullable = false)
    private boolean hidden;
    /** Resposta pública do admin. */
    @Column(name = "admin_reply", columnDefinition = "text")
    private String adminReply;
    @Column(name = "admin_reply_at")
    private Instant adminReplyAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected PluginReview() {
    }

    public PluginReview(String productId, Long customerId, int rating, String comment) {
        this.productId = productId;
        this.customerId = customerId;
        this.rating = rating;
        this.comment = comment;
        this.updatedAt = this.createdAt; // "editada" só aparece se o cliente de fato editar depois
    }

    public Long getId() { return id; }
    public String getProductId() { return productId; }
    public Long getCustomerId() { return customerId; }
    public int getRating() { return rating; }
    public String getComment() { return comment; }
    public boolean isHidden() { return hidden; }
    public void setHidden(boolean hidden) { this.hidden = hidden; }
    public String getAdminReply() { return adminReply; }
    public Instant getAdminReplyAt() { return adminReplyAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    /** O cliente editou a própria avaliação. A resposta do admin e o estado oculto continuam como estavam. */
    public void edit(int rating, String comment) {
        this.rating = rating;
        this.comment = comment;
        this.updatedAt = Instant.now();
    }

    /** Texto vazio/nulo apaga a resposta. */
    public void reply(String text) {
        this.adminReply = text;
        this.adminReplyAt = text == null ? null : Instant.now();
    }
}
