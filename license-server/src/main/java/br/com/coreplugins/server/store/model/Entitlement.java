package br.com.coreplugins.server.store.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(
   name = "entitlements",
   uniqueConstraints = {@UniqueConstraint(
   columnNames = {"customer_id", "product_id"}
)}
)
public class Entitlement {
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
      name = "product_id",
      nullable = false,
      length = 64
   )
   private String productId;
   @Column(
      name = "order_id"
   )
   private Long orderId;
   @Column(
      name = "created_at",
      nullable = false
   )
   private Instant createdAt = Instant.now();

   protected Entitlement() {
   }

   public Entitlement(Long customerId, String productId, Long orderId) {
      this.customerId = customerId;
      this.productId = productId;
      this.orderId = orderId;
   }

   public Long getCustomerId() {
      return this.customerId;
   }

   public String getProductId() {
      return this.productId;
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }
}
