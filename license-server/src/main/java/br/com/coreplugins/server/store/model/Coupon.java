package br.com.coreplugins.server.store.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(
   name = "coupons"
)
public class Coupon {
   public static final String DISCOUNT = "DISCOUNT";
   public static final String DEPOSIT_BONUS = "DEPOSIT_BONUS";
   public static final String PERCENT = "PERCENT";
   public static final String FIXED = "FIXED";
   @Id
   @GeneratedValue(
      strategy = GenerationType.IDENTITY
   )
   private Long id;
   @Column(
      nullable = false,
      unique = true,
      length = 32
   )
   private String code;
   @Column(
      nullable = false,
      length = 16
   )
   private String kind;
   @Column(
      name = "value_type",
      nullable = false,
      length = 8
   )
   private String valueType;
   @Column(
      nullable = false
   )
   private int value;
   @Column(
      name = "min_cents",
      nullable = false
   )
   private int minCents;
   @Column(
      name = "cap_cents"
   )
   private Integer capCents;
   @Column(
      name = "max_uses"
   )
   private Integer maxUses;
   @Column(
      name = "max_uses_per_customer"
   )
   private Integer maxUsesPerCustomer;
   @Column(
      name = "used_count",
      nullable = false
   )
   private int usedCount;
   @Column(
      name = "expires_at"
   )
   private Instant expiresAt;
   @Column(
      nullable = false
   )
   private boolean active = true;
   @Column(
      name = "created_at",
      nullable = false
   )
   private Instant createdAt = Instant.now();

   protected Coupon() {
   }

   public Coupon(String code, String kind, String valueType, int value, int minCents, Integer capCents, Integer maxUses, Integer maxUsesPerCustomer, Instant expiresAt) {
      this.code = code;
      this.kind = kind;
      this.valueType = valueType;
      this.value = value;
      this.minCents = minCents;
      this.capCents = capCents;
      this.maxUses = maxUses;
      this.maxUsesPerCustomer = maxUsesPerCustomer;
      this.expiresAt = expiresAt;
   }

   public int compute(int baseCents) {
      long raw = "PERCENT".equals(this.valueType) ? (long)baseCents * (long)this.value / 100L : (long)this.value;
      if (this.capCents != null && raw > (long)this.capCents) {
         raw = (long)this.capCents;
      }

      if ("DISCOUNT".equals(this.kind) && raw > (long)baseCents) {
         raw = (long)baseCents;
      }

      return (int)Math.max(0L, raw);
   }

   public Long getId() {
      return this.id;
   }

   public String getCode() {
      return this.code;
   }

   public String getKind() {
      return this.kind;
   }

   public String getValueType() {
      return this.valueType;
   }

   public int getValue() {
      return this.value;
   }

   public int getMinCents() {
      return this.minCents;
   }

   public Integer getCapCents() {
      return this.capCents;
   }

   public Integer getMaxUses() {
      return this.maxUses;
   }

   public Integer getMaxUsesPerCustomer() {
      return this.maxUsesPerCustomer;
   }

   public int getUsedCount() {
      return this.usedCount;
   }

   public Instant getExpiresAt() {
      return this.expiresAt;
   }

   public boolean isActive() {
      return this.active;
   }

   public void setActive(boolean active) {
      this.active = active;
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }
}
