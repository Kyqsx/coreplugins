package br.com.coreplugins.server.store.model;

import jakarta.persistence.*;

import java.time.Instant;

/** Report de bug enviado por um cliente logado. Os anexos ficam em {@link BugAttachment}. */
@Entity
@Table(name = "bug_reports", indexes = {
        @Index(name = "idx_bug_reports_customer", columnList = "customer_id"),
        @Index(name = "idx_bug_reports_status", columnList = "status")})
public class BugReport {

    public static final String OPEN = "OPEN";
    public static final String IN_REVIEW = "IN_REVIEW";
    public static final String RESOLVED = "RESOLVED";
    public static final String REJECTED = "REJECTED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "customer_id", nullable = false)
    private Long customerId;
    @Column(nullable = false, length = 120)
    private String title;
    @Column(nullable = false, columnDefinition = "text")
    private String description;
    /** Plugin afetado (opcional). Sem chave estrangeira: o report sobrevive se o produto for apagado. */
    @Column(name = "product_id", length = 64)
    private String productId;
    /** bukkit | bungee | velocity | site (opcional). */
    @Column(length = 16)
    private String platform;
    @Column(nullable = false, length = 16)
    private String status = OPEN;
    /** Resposta do admin, visível para o cliente. */
    @Column(name = "admin_note", columnDefinition = "text")
    private String adminNote;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    protected BugReport() {
    }

    public BugReport(Long customerId, String title, String description, String productId, String platform) {
        this.customerId = customerId;
        this.title = title;
        this.description = description;
        this.productId = productId;
        this.platform = platform;
    }

    public Long getId() { return id; }
    public Long getCustomerId() { return customerId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getProductId() { return productId; }
    public String getPlatform() { return platform; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getAdminNote() { return adminNote; }
    public void setAdminNote(String adminNote) { this.adminNote = adminNote; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void touch() { this.updatedAt = Instant.now(); }
}
