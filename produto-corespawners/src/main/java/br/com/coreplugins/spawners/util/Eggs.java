package br.com.coreplugins.spawners.util;

import java.util.Locale;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class Eggs {
   private Eggs() {
   }

   public static boolean isEgg(ItemStack it) {
      if (it == null) {
         return false;
      } else {
         String n = it.getType().name();
         return n.endsWith("_SPAWN_EGG") || n.equals("MONSTER_EGG");
      }
   }

   public static boolean matches(ItemStack it, EntityType type) {
      if (isEgg(it) && type != null) {
         String n = it.getType().name();
         if (n.endsWith("_SPAWN_EGG")) {
            String name = n.substring(0, n.length() - "_SPAWN_EGG".length());
            return same(name, type.name());
         } else {
            try {
               ItemMeta meta = it.getItemMeta();
               Object spawned = meta.getClass().getMethod("getSpawnedType").invoke(meta);
               return spawned != null && same(((EntityType)spawned).name(), type.name());
            } catch (Throwable var5) {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static boolean same(String a, String b) {
      return canonical(a).equals(canonical(b));
   }

   private static String canonical(String n) {
      switch (n.toUpperCase(Locale.ROOT)) {
         case "MUSHROOM_COW":
            return "MOOSHROOM";
         case "PIG_ZOMBIE":
            return "ZOMBIFIED_PIGLIN";
         case "SNOWMAN":
            return "SNOW_GOLEM";
         case "VILLAGER_GOLEM":
            return "IRON_GOLEM";
         default:
            return n.toUpperCase(Locale.ROOT);
      }
   }
}
