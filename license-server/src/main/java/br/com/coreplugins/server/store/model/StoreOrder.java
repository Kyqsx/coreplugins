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
   name = "store_orders"
)
public class StoreOrder {
   public static final String PENDING = "PENDING";
   public static final String PAID = "PAID";
   public static final String EXPIRED = "EXPIRED";
   public static final String CANCELLED = "CANCELLED";
   public static final String CREDITED = "CREDITED";
   public static final String KIND_PURCHASE = "PURCHASE";
   public static final String KIND_DEPOSIT = "DEPOSIT";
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
      length = 16
   )
   private String status = "PENDING";
   @Column(
      name = "total_cents",
      nullable = false
   )
   private int totalCents;
   @Column(
      name = "payment_id",
      length = 64
   )
   private String paymentId;
   @Column(
      name = "pix_code",
      length = 2048
   )
   private String pixCode;
   @Column(
      name = "pix_qr_base64",
      length = 16384
   )
   private String pixQrBase64;
   @Column(
      name = "created_at",
      nullable = false
   )
   private Instant createdAt = Instant.now();
   @Column(
      name = "expires_at",
      nullable = false
   )
   private Instant expiresAt;
   @Column(
      name = "paid_at"
   )
   private Instant paidAt;
   @Column(
      length = 16
   )
   private String kind;
   @Column(
      name = "subtotal_cents"
   )
   private Integer subtotalCents;
   @Column(
      name = "discount_cents"
   )
   private Integer discountCents;
   @Column(
      name = "bonus_cents"
   )
   private Integer bonusCents;
   @Column(
      name = "coupon_id"
   )
   private Long couponId;
   @Column(
      name = "coupon_code",
      length = 32
   )
   private String couponCode;
   @Column(
      name = "paid_with_balance"
   )
   private Boolean paidWithBalance;
   @Column(
      name = "balance_cents"
   )
   private Integer balanceCents;
   @Column(
      name = "balance_refunded"
   )
   private Boolean balanceRefunded;

   protected StoreOrder() {
   }

   public StoreOrder(Long customerId, int totalCents, Instant expiresAt) {
      this.customerId = customerId;
      this.totalCents = totalCents;
      this.expiresAt = expiresAt;
   }

   public Long getId() {
      return this.id;
   }

   public Long getCustomerId() {
      return this.customerId;
   }

   public String getStatus() {
      return this.status;
   }

   public void setStatus(String status) {
      this.status = status;
   }

   public int getTotalCents() {
      return this.totalCents;
   }

   public String getPaymentId() {
      return this.paymentId;
   }

   public void setPaymentId(String paymentId) {
      this.paymentId = paymentId;
   }

   public String getPixCode() {
      return this.pixCode;
   }

   public void setPixCode(String pixCode) {
      this.pixCode = pixCode;
   }

   public String getPixQrBase64() {
      return this.pixQrBase64;
   }

   public void setPixQrBase64(String pixQrBase64) {
      this.pixQrBase64 = pixQrBase64;
   }

   public Instant getCreatedAt() {
      return this.createdAt;
   }

   public Instant getExpiresAt() {
      return this.expiresAt;
   }

   public Instant getPaidAt() {
      return this.paidAt;
   }

   public void setPaidAt(Instant paidAt) {
      this.paidAt = paidAt;
   }

   public String getKind() {
      return this.kind == null ? "PURCHASE" : this.kind;
   }

   public boolean isDeposit() {
      return "DEPOSIT".equals(this.kind);
   }

   public int getSubtotalCents() {
      return this.subtotalCents == null ? this.totalCents : this.subtotalCents;
   }

   public int getDiscountCents() {
      return this.discountCents == null ? 0 : this.discountCents;
   }

   public int getBonusCents() {
      return this.bonusCents == null ? 0 : this.bonusCents;
   }

   public Long getCouponId() {
      return this.couponId;
   }

   public String getCouponCode() {
      return this.couponCode;
   }

   public boolean isPaidWithBalance() {
      return Boolean.TRUE.equals(this.paidWithBalance);
   }

   public int getBalanceCents() {
      return this.isPaidWithBalance() ? this.totalCents : (this.balanceCents == null ? 0 : this.balanceCents);
   }

   public int getPartialBalanceCents() {
      return this.balanceCents == null ? 0 : this.balanceCents;
   }

   public boolean isBalanceRefunded() {
      return Boolean.TRUE.equals(this.balanceRefunded);
   }

   public void setBalanceRefunded(boolean v) {
      this.balanceRefunded = v;
   }

   public void setPartialBalance(int cents) {
      this.balanceCents = cents;
   }

   public void setPurchase(int subtotalCents, int discountCents, Long couponId, String couponCode, boolean paidWithBalance) {
      this.kind = "PURCHASE";
      this.subtotalCents = subtotalCents;
      this.discountCents = discountCents;
      this.couponId = couponId;
      this.couponCode = couponCode;
      this.paidWithBalance = paidWithBalance;
   }

   public void setDeposit(int bonusCents, Long couponId, String couponCode) {
      this.kind = "DEPOSIT";
      this.bonusCents = bonusCents;
      this.couponId = couponId;
      this.couponCode = couponCode;
   }
}
