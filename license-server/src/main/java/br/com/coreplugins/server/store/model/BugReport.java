package br.com.coreplugins.server.store.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(
   name = "bug_reports",
   indexes = {@Index(
   name = "idx_bug_reports_customer",
   columnList = "customer_id"
), @Index(
   name = "idx_bug_reports_status",
   columnList = "status"
)}
)
public class BugReport {
   public static final String OPEN = "OPEN";
   public static final String IN_REVIEW = "IN_REVIEW";
   public static final String RESOLVED = "RESOLVED";
   public static final String REJECTED = "REJECTED";
   @Id
   @GeneratedValue(
      strategy = GenerationType.IDENTITY
   )
   private Long id;
   @Column(
      name = "customer_id",
      nullable = false
   )
   private Long customerId;
   @Column(
      nullable = false,
      length = 120
   )
   private String title;
   @Column(
      nullable = false,
      columnDefinition = "text"
   )
   private String description;
   @Column(
      name = "product_id",
      length = 64
   )
   private String productId;
   @Column(
      length = 16
   )
   private String platform;
   @Column(
      nullable = false,
      length = 16
   )
   private String status = "OPEN";
   @Column(
      name = "admin_note",
      columnDefinition = "text"
   )
   private String adminNote;
   @Column(
      nullable = false
   )
   private Instant createdAt = Instant.now();
   @Column(
      nullable = false
   )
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

   public Long getId() {
      return this.id;
   }

   public Long getCustomerId() {
      return this.customerId;
   }

   public String getTitle() {
      return this.title;
   }

   public String getDescription() {
      return this.description;
   }

   public String getProductId() {
      return this.productId;
   }

   public String getPlatform() {
      return this.platform;
   }

   public String getStatus() {
      return this.status;
   }

   public void setStatus(String status) {
      this.status = status;
   }

   public String getAdminNote() {
      return this.adminNote;
   }

   public void setAdminNote(String adminNote) {
      this.adminNote = adminNote;
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }

   public Instant getUpdatedAt() {
      return this.updatedAt;
   }

   public void touch() {
      this.updatedAt = Instant.now();
   }
}
