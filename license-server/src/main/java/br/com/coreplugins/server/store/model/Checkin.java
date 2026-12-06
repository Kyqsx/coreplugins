package br.com.coreplugins.server.store.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
   name = "checkins",
   uniqueConstraints = {@UniqueConstraint(
   columnNames = {"customer_id", "day"}
)}
)
public class Checkin {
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
      nullable = false
   )
   private LocalDate day;
   @Column(
      nullable = false
   )
   private int streak;
   @Column(
      name = "reward_cents",
      nullable = false
   )
   private long rewardCents;
   @Column(
      name = "created_at",
      nullable = false
   )
   private Instant createdAt = Instant.now();

   protected Checkin() {
   }

   public Checkin(Long customerId, LocalDate day, int streak, long rewardCents) {
      this.customerId = customerId;
      this.day = day;
      this.streak = streak;
      this.rewardCents = rewardCents;
   }

   public Long getCustomerId() {
      return this.customerId;
   }

   public LocalDate getDay() {
      return this.day;
   }

   public int getStreak() {
      return this.streak;
   }

   public long getRewardCents() {
      return this.rewardCents;
   }
}
