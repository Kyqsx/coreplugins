package br.com.coreplugins.server.model;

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
   name = "server_products",
   uniqueConstraints = {@UniqueConstraint(
   columnNames = {"server_id", "product_id"}
)}
)
public class ServerProduct {
   @Id
   @GeneratedValue(
      strategy = GenerationType.IDENTITY
   )
   private Long id;
   @Column(
      name = "server_id",
      nullable = false
   )
   private Long serverId;
   @Column(
      name = "product_id",
      nullable = false,
      length = 64
   )
   private String productId;
   private Instant expiresAt;
   @Column(
      name = "version",
      length = 64
   )
   private String version;

   protected ServerProduct() {
   }

   public ServerProduct(Long serverId, String productId, Instant expiresAt, String version) {
      this.serverId = serverId;
      this.productId = productId;
      this.expiresAt = expiresAt;
      this.version = version;
   }

   public Long getId() {
      return this.id;
   }

   public Long getServerId() {
      return this.serverId;
   }

   public String getProductId() {
      return this.productId;
   }

   public Instant getExpiresAt() {
      return this.expiresAt;
   }

   public void setExpiresAt(Instant expiresAt) {
      this.expiresAt = expiresAt;
   }

   public String getVersion() {
      return this.version;
   }

   public void setVersion(String version) {
      this.version = version;
   }
}
