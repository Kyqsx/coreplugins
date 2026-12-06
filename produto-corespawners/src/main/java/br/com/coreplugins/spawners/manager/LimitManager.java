package br.com.coreplugins.spawners.manager;

import br.com.coreplugins.spawners.SpawnersProduct;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

public final class LimitManager {
   public static final String PREFIX = "corespawners.limit.";
   private final SpawnersProduct plugin;

   public LimitManager(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public long limitOf(Player p) {
      if (p.hasPermission("corespawners.limit.bypass")) {
         return 0L;
      } else {
         boolean found = false;
         long best = 0L;

         for(PermissionAttachmentInfo info : p.getEffectivePermissions()) {
            if (info.getValue()) {
               String perm = info.getPermission().toLowerCase(Locale.ROOT);
               if (perm.startsWith("corespawners.limit.")) {
                  String tail = perm.substring("corespawners.limit.".length());
                  if (tail.equals("unlimited") || tail.equals("*")) {
                     return 0L;
                  }

                  try {
                     long n = Long.parseLong(tail);
                     if (n <= 0L) {
                        return 0L;
                     }

                     found = true;
                     best = Math.max(best, n);
                  } catch (NumberFormatException var11) {
                  }
               }
            }
         }

         return found ? best : Math.max(0L, this.plugin.getConfig().getLong("limits.default", 0L));
      }
   }

   public boolean countStacks() {
      return !"BLOCKS".equalsIgnoreCase(this.plugin.getConfig().getString("limits.count", "STACK"));
   }

   public long used(UUID owner) {
      long[] t = this.plugin.spawners().totalsOf(owner);
      return this.countStacks() ? t[0] : t[1];
   }
}
