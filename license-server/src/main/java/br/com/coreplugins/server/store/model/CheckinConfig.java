package br.com.coreplugins.server.store.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(
   name = "checkin_config"
)
public class CheckinConfig {
   public static final long ID = 1L;
   @Id
   private Long id = 1L;
   @Column(
      nullable = false
   )
   private boolean enabled = false;
   @Column(
      nullable = false,
      length = 400
   )
   private String rewards = "10,10,10,10,10,10,50";
   @Column(
      nullable = false
   )
   private boolean resetOnMiss = true;

   public boolean isEnabled() {
      return this.enabled;
   }

   public void setEnabled(boolean enabled) {
      this.enabled = enabled;
   }

   public String getRewards() {
      return this.rewards;
   }

   public void setRewards(String rewards) {
      this.rewards = rewards;
   }

   public boolean isResetOnMiss() {
      return this.resetOnMiss;
   }

   public void setResetOnMiss(boolean resetOnMiss) {
      this.resetOnMiss = resetOnMiss;
   }
}
