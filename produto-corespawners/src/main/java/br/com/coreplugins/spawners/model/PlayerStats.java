package br.com.coreplugins.spawners.model;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PlayerStats {
   public final UUID id;
   private String name;
   private long kills;
   private long soldItems;
   private final Map<String, Double> sales = new HashMap();
   public transient volatile boolean dirty;

   public PlayerStats(UUID id, String name) {
      this.id = id;
      this.name = name == null ? "?" : name;
   }

   public synchronized String name() {
      return this.name;
   }

   public synchronized void name(String n) {
      if (n != null && !n.isEmpty() && !n.equals(this.name)) {
         this.name = n;
         this.dirty = true;
      }

   }

   public synchronized long kills() {
      return this.kills;
   }

   public synchronized long soldItems() {
      return this.soldItems;
   }

   public synchronized double sales(String currency) {
      Double v = (Double)this.sales.get(currency);
      return v == null ? (double)0.0F : v;
   }

   public synchronized Map<String, Double> salesCopy() {
      return new HashMap(this.sales);
   }

   public synchronized void addKills(long n) {
      if (n > 0L) {
         this.kills += n;
         this.dirty = true;
      }

   }

   public synchronized void addSold(long items, String currency, double value) {
      if (items > 0L) {
         this.soldItems += items;
         this.dirty = true;
      }

      if (currency != null && value > (double)0.0F) {
         this.sales.put(currency, this.sales(currency) + value);
         this.dirty = true;
      }

   }

   public synchronized void load(long kills, long soldItems) {
      this.kills = kills;
      this.soldItems = soldItems;
   }

   public synchronized void loadSale(String currency, double total) {
      this.sales.put(currency, total);
   }

   public synchronized PlayerStats snapshot() {
      PlayerStats c = new PlayerStats(this.id, this.name);
      c.kills = this.kills;
      c.soldItems = this.soldItems;
      c.sales.putAll(this.sales);
      return c;
   }
}
