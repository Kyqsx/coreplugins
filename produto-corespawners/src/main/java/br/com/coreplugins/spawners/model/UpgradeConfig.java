package br.com.coreplugins.spawners.model;

import org.bukkit.configuration.ConfigurationSection;

public final class UpgradeConfig {
   public final int maxLevel;
   public final double perLevel;
   public final double minSeconds;
   public final String currency;
   public final double price;
   public final double multiplier;

   public UpgradeConfig(ConfigurationSection s, String perLevelKey) {
      this.maxLevel = s == null ? 0 : Math.max(0, s.getInt("max-level", 0));
      this.perLevel = s == null ? (double)0.0F : s.getDouble(perLevelKey, (double)1.0F);
      this.minSeconds = s == null ? (double)1.0F : Math.max((double)1.0F, s.getDouble("min-seconds", (double)1.0F));
      this.currency = s == null ? "auto" : s.getString("currency", "auto");
      this.price = s == null ? (double)0.0F : Math.max((double)0.0F, s.getDouble("price", (double)0.0F));
      this.multiplier = s == null ? (double)1.0F : Math.max((double)1.0F, s.getDouble("price-multiplier", (double)1.0F));
   }

   public boolean enabled() {
      return this.maxLevel > 0;
   }

   public double priceFor(int currentLevel) {
      return Math.ceil(this.price * Math.pow(this.multiplier, (double)currentLevel));
   }
}
