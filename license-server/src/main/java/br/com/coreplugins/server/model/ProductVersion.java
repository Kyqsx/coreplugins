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
   name = "product_versions",
   uniqueConstraints = {@UniqueConstraint(
   columnNames = {"product_id", "version"}
)}
)
public class ProductVersion {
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
      nullable = false,
      length = 64
   )
   private String version;
   @Column(
      nullable = false,
      length = 64
   )
   private String sha256;
   @Column(
      nullable = false
   )
   private long sizeBytes;
   @Column(
      nullable = false
   )
   private Instant createdAt = Instant.now();
   @Column(
      length = 4000
   )
   private String changelog;
   @Column(
      length = 64
   )
   private String platforms;

   protected ProductVersion() {
   }

   public ProductVersion(String productId, String version, String sha256, long sizeBytes) {
      this.productId = productId;
      this.version = version;
      this.sha256 = sha256;
      this.sizeBytes = sizeBytes;
   }

   public Long getId() {
      return this.id;
   }

   public String getProductId() {
      return this.productId;
   }

   public String getVersion() {
      return this.version;
   }

   public String getSha256() {
      return this.sha256;
   }

   public long getSizeBytes() {
      return this.sizeBytes;
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }

   public String getChangelog() {
      return this.changelog;
   }

   public void setChangelog(String changelog) {
      this.changelog = changelog;
   }

   public String getPlatforms() {
      return this.platforms != null && !this.platforms.isBlank() ? this.platforms : "bukkit";
   }

   public void setPlatforms(String platforms) {
      this.platforms = platforms;
   }

   public boolean supportsPlatform(String platform) {
      for(String p : this.getPlatforms().split(",")) {
         if (p.trim().equals(platform)) {
            return true;
         }
      }

      return false;
   }

   public void setVersion(String version) {
      this.version = version;
   }

   public void setSha256(String sha256) {
      this.sha256 = sha256;
   }

   public void setSizeBytes(long sizeBytes) {
      this.sizeBytes = sizeBytes;
   }
}
