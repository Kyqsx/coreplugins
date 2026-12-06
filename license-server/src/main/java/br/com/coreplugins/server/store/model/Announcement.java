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
   name = "announcements"
)
public class Announcement {
   public static final String COUPON = "COUPON";
   public static final String SOON = "SOON";
   public static final String LAUNCH = "LAUNCH";
   public static final String NOTICE = "NOTICE";
   @Id
   @GeneratedValue(
      strategy = GenerationType.IDENTITY
   )
   private Long id;
   @Column(
      nullable = false,
      length = 16
   )
   private String kind;
   @Column(
      nullable = false,
      length = 200
   )
   private String message;
   @Column(
      name = "coupon_code",
      length = 32
   )
   private String couponCode;
   @Column(
      name = "link_label",
      length = 40
   )
   private String linkLabel;
   @Column(
      name = "link_url",
      length = 300
   )
   private String linkUrl;
   @Column(
      name = "starts_at"
   )
   private Instant startsAt;
   @Column(
      name = "ends_at"
   )
   private Instant endsAt;
   @Column(
      nullable = false
   )
   private boolean active = true;
   @Column(
      name = "created_at",
      nullable = false
   )
   private Instant createdAt = Instant.now();

   protected Announcement() {
   }

   public Announcement(String kind, String message, String couponCode, String linkLabel, String linkUrl, Instant startsAt, Instant endsAt) {
      this.set(kind, message, couponCode, linkLabel, linkUrl, startsAt, endsAt);
   }

   public final void set(String kind, String message, String couponCode, String linkLabel, String linkUrl, Instant startsAt, Instant endsAt) {
      this.kind = kind;
      this.message = message;
      this.couponCode = couponCode;
      this.linkLabel = linkLabel;
      this.linkUrl = linkUrl;
      this.startsAt = startsAt;
      this.endsAt = endsAt;
   }

   public boolean isLive(Instant now) {
      return this.active && (this.startsAt == null || !this.startsAt.isAfter(now)) && (this.endsAt == null || this.endsAt.isAfter(now));
   }

   public Long getId() {
      return this.id;
   }

   public String getKind() {
      return this.kind;
   }

   public String getMessage() {
      return this.message;
   }

   public String getCouponCode() {
      return this.couponCode;
   }

   public String getLinkLabel() {
      return this.linkLabel;
   }

   public String getLinkUrl() {
      return this.linkUrl;
   }

   public Instant getStartsAt() {
      return this.startsAt;
   }

   public Instant getEndsAt() {
      return this.endsAt;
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
