package br.com.coreplugins.spawners.placeholder;

import br.com.coreplugins.spawners.SpawnersProduct;

public final class PapiHook {
   private static SpawnersExpansion expansion;

   private PapiHook() {
   }

   public static boolean register(SpawnersProduct plugin) {
      if (expansion != null) {
         return true;
      } else {
         SpawnersExpansion e = new SpawnersExpansion(plugin);
         if (e.register()) {
            expansion = e;
            return true;
         } else {
            return false;
         }
      }
   }

   public static void unregister() {
      if (expansion != null) {
         try {
            expansion.unregister();
         } catch (Throwable var1) {
         }

         expansion = null;
      }

   }
}
