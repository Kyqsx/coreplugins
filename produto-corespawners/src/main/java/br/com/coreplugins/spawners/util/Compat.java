package br.com.coreplugins.spawners.util;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class Compat {
   public static final String TAG = "coreSpawners";

   private Compat() {
   }

   public static void tag(Entity e) {
      try {
         e.addScoreboardTag("coreSpawners");
      } catch (Throwable var2) {
      }

   }

   public static boolean tagged(Entity e) {
      try {
         return e.getScoreboardTags().contains("coreSpawners");
      } catch (Throwable var2) {
         return false;
      }
   }

   public static void freeze(LivingEntity e) {
      try {
         e.setAI(false);
      } catch (Throwable var8) {
         try {
            e.addPotionEffect(new PotionEffect(PotionEffectType.SLOW, Integer.MAX_VALUE, 255, false, false));
         } catch (Throwable var7) {
         }
      }

      try {
         e.setSilent(true);
      } catch (Throwable var6) {
      }

      try {
         e.setRemoveWhenFarAway(false);
      } catch (Throwable var5) {
      }

      try {
         e.setCanPickupItems(false);
      } catch (Throwable var4) {
      }

      try {
         e.setCollidable(false);
      } catch (Throwable var3) {
      }

   }

   public static void setMaxHealth(LivingEntity e, double health) {
      if (health > (double)0.0F) {
         try {
            e.setMaxHealth(health);
            e.setHealth(health);
         } catch (Throwable var4) {
         }

      }
   }

   public static double maxHealth(LivingEntity e) {
      try {
         return e.getMaxHealth();
      } catch (Throwable var2) {
         return (double)20.0F;
      }
   }
}
