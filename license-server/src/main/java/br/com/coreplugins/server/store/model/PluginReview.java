package br.com.coreplugins.server.store.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(
   name = "plugin_reviews",
   uniqueConstraints = {@UniqueConstraint(
   name = "uq_plugin_reviews_customer_product",
   columnNames = {"customer_id", "product_id"}
)},
   indexes = {@Index(
   name = "idx_plugin_reviews_product",
   columnList = "product_id"
), @Index(
   name = "idx_plugin_reviews_created",
   columnList = "created_at"
)}
)
public class PluginReview {
   @Id
   @GeneratedValue(
      strategy = GenerationType.IDENTITY
   )
   private Long id;
   @Column(
      name = "product_id",
      nullable = false,
      length = 64
   )
   private String productId;
   @Column(
      name = "customer_id",
      nullable = false
   )
   private Long customerId;
   @Column(
      nullable = false
   )
   private int rating;
   @Column(
      columnDefinition = "text"
   )
   private String comment;
   @Column(
      name = "is_hidden",
      nullable = false
   )
   private boolean hidden;
   @Column(
      name = "admin_reply",
      columnDefinition = "text"
   )
   private String adminReply;
   @Column(
      name = "admin_reply_at"
   )
   private Instant adminReplyAt;
   @Column(
      name = "created_at",
      nullable = false
   )
   private Instant createdAt = Instant.now();
   @Column(
      name = "updated_at",
      nullable = false
   )
   private Instant updatedAt = Instant.now();

   protected PluginReview() {
   }

   public PluginReview(String productId, Long customerId, int rating, String comment) {
      this.productId = productId;
      this.customerId = customerId;
      this.rating = rating;
      this.comment = comment;
      this.updatedAt = this.createdAt;
   }

   public Long getId() {
      return this.id;
   }

   public String getProductId() {
      return this.productId;
   }

   public Long getCustomerId() {
      return this.customerId;
   }

   public int getRating() {
      return this.rating;
   }

   public String getComment() {
      return this.comment;
   }

   public boolean isHidden() {
      return this.hidden;
   }

   public void setHidden(boolean hidden) {
      this.hidden = hidden;
   }

   public String getAdminReply() {
      return this.adminReply;
   }

   public Instant getAdminReplyAt() {
      return this.adminReplyAt;
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }

   public Instant getUpdatedAt() {
      return this.updatedAt;
   }

   public void edit(int rating, String comment) {
      this.rating = rating;
      this.comment = comment;
      this.updatedAt = Instant.now();
   }

   public void reply(String text) {
      this.adminReply = text;
      this.adminReplyAt = text == null ? null : Instant.now();
   }
}
