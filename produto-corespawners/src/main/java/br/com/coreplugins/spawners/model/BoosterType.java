package br.com.coreplugins.spawners.model;

import java.util.List;

public final class BoosterType {
   public final String id;
   public final Kind kind;
   public final double multiplier;
   public final long durationSeconds;
   public final String display;
   public final String material;
   public final String itemName;
   public final List itemLore;

   public BoosterType(String id, Kind kind, double multiplier, long durationSeconds, String display, String material, String itemName, List itemLore) {
      this.id = id;
      this.kind = kind;
      this.multiplier = multiplier;
      this.durationSeconds = durationSeconds;
      this.display = display;
      this.material = material;
      this.itemName = itemName;
      this.itemLore = itemLore;
   }

   public static enum Kind {
      DROPS,
      SPEED,
      SELL;

      // $FF: synthetic method
      private static Kind[] $values() {
         return new Kind[]{DROPS, SPEED, SELL};
      }
   }
}
