package br.com.coreplugins.server.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(
   name = "customers"
)
public class Customer {
   @Id
   @GeneratedValue(
      strategy = GenerationType.IDENTITY
   )
   private Long id;
   @Column(
      nullable = false
   )
   private String name;
   @Column(
      nullable = false,
      unique = true
   )
   private String email;
   @Column(
      nullable = false
   )
   private Instant createdAt = Instant.now();
   private String passwordHash;
   public static final String ROLE_ADMIN = "ADMIN";
   public static final String ROLE_CUSTOMER = "CUSTOMER";
   @Column(
      length = 16
   )
   private String role;
   private String totpSecret;
   private Boolean totpEnabled;
   private Long totpLastStep;
   private Integer sessionVersion;
   private Boolean emailVerified;
   private Long balanceCents;

   protected Customer() {
   }

   public Customer(String name, String email) {
      this.name = name;
      this.email = email;
   }

   public Long getId() {
      return this.id;
   }

   @JsonIgnore
   public int getSessionVersion() {
      return this.sessionVersion == null ? 0 : this.sessionVersion;
   }

   public void revokeSessions() {
      this.sessionVersion = this.getSessionVersion() + 1;
   }

   public long getBalanceCents() {
      return this.balanceCents == null ? 0L : this.balanceCents;
   }

   public String getName() {
      return this.name;
   }

   public void setName(String name) {
      this.name = name;
   }

   public String getEmail() {
      return this.email;
   }

   public void setEmail(String email) {
      this.email = email;
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }

   @JsonIgnore
   public String getPasswordHash() {
      return this.passwordHash;
   }

   public void setPasswordHash(String passwordHash) {
      this.passwordHash = passwordHash;
   }

   public boolean isEmailVerified() {
      return this.emailVerified == null || this.emailVerified;
   }

   public void setEmailVerified(boolean emailVerified) {
      this.emailVerified = emailVerified;
   }

   public String getRole() {
      return this.role == null ? "CUSTOMER" : this.role;
   }

   public void setRole(String role) {
      this.role = role;
   }

   @JsonIgnore
   public boolean isAdmin() {
      return "ADMIN".equals(this.role);
   }

   @JsonIgnore
   public String getTotpSecret() {
      return this.totpSecret;
   }

   public void setTotpSecret(String totpSecret) {
      this.totpSecret = totpSecret;
   }

   @JsonIgnore
   public boolean isTotpEnabled() {
      return Boolean.TRUE.equals(this.totpEnabled);
   }

   public void setTotpEnabled(boolean totpEnabled) {
      this.totpEnabled = totpEnabled;
   }

   @JsonIgnore
   public Long getTotpLastStep() {
      return this.totpLastStep;
   }

   public void setTotpLastStep(Long totpLastStep) {
      this.totpLastStep = totpLastStep;
   }
}
