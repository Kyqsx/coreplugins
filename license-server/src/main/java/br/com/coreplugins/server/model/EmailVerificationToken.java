package br.com.coreplugins.server.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(
   name = "email_verification_tokens"
)
public class EmailVerificationToken {
   @Id
   @GeneratedValue(
      strategy = GenerationType.IDENTITY
   )
   private Long id;
   @Column(
      nullable = false
   )
   private Long customerId;
   @Column(
      nullable = false,
      unique = true,
      length = 64
   )
   private String tokenHash;
   @Column(
      nullable = false
   )
   private Instant expiresAt;
   private Instant usedAt;
   @Column(
      nullable = false
   )
   private Instant createdAt = Instant.now();

   protected EmailVerificationToken() {
   }

   public EmailVerificationToken(Long customerId, String tokenHash, Instant expiresAt) {
      this.customerId = customerId;
      this.tokenHash = tokenHash;
      this.expiresAt = expiresAt;
   }

   public Long getId() {
      return this.id;
   }

   public Long getCustomerId() {
      return this.customerId;
   }

   public String getTokenHash() {
      return this.tokenHash;
   }

   public Instant getExpiresAt() {
      return this.expiresAt;
   }

   public Instant getUsedAt() {
      return this.usedAt;
   }

   public void markUsed() {
      this.usedAt = Instant.now();
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }

   public boolean isValid(Instant now) {
      return this.usedAt == null && now.isBefore(this.expiresAt);
   }
}
