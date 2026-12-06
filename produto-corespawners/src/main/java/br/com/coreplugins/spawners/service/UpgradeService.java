package br.com.coreplugins.spawners.service;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.economy.EconomyProvider;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.model.UpgradeConfig;
import br.com.coreplugins.spawners.util.Text;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.entity.Player;

public final class UpgradeService {
   private final SpawnersProduct plugin;
   private final Set<String> pending = new HashSet();

   public UpgradeService(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public UpgradeConfig config(SpawnerType t, Kind k) {
      return k == UpgradeService.Kind.DROPS ? t.dropsUpgrade : t.speedUpgrade;
   }

   public int level(Spawner s, Kind k) {
      return k == UpgradeService.Kind.DROPS ? s.dropsLevel : s.speedLevel;
   }

   public void buy(final Player p, final Spawner s, final Kind kind, final Runnable after) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      if (t != null) {
         if (this.plugin.perm(p, "upgrade")) {
            UpgradeConfig cfg = this.config(t, kind);
            if (!cfg.enabled()) {
               this.plugin.messages().send(p, "upgrade.disabled");
            } else {
               final int level = this.level(s, kind);
               if (level >= cfg.maxLevel) {
                  this.plugin.messages().send(p, "upgrade.max");
               } else {
                  final EconomyProvider ep = this.plugin.economy().get(cfg.currency);
                  if (ep != null && ep.isAvailable()) {
                     final String key = s.id + ":" + kind;
                     if (this.pending.add(key)) {
                        final double price = cfg.priceFor(level);
                        if (price <= (double)0.0F) {
                           this.pending.remove(key);
                           this.apply(p, s, kind, ep, (double)0.0F, after);
                        } else {
                           this.plugin.economy().charge(p, ep, price, new Consumer<EconomyProvider.Result>() {
                              public void accept(EconomyProvider.Result r) {
                                 UpgradeService.this.pending.remove(key);
                                 if (r == EconomyProvider.Result.OK) {
                                    if (UpgradeService.this.plugin.spawners().get(s.id) != s || UpgradeService.this.level(s, kind) != level) {
                                       UpgradeService.this.plugin.economy().pay(p, ep, price);
                                       return;
                                    }

                                    UpgradeService.this.apply(p, s, kind, ep, price, after);
                                 } else if (r == EconomyProvider.Result.INSUFFICIENT) {
                                    UpgradeService.this.plugin.messages().send(p, "economy.no-balance", Text.vars("price", ep.format(price)));
                                 } else {
                                    UpgradeService.this.plugin.messages().send(p, "economy.error");
                                 }

                              }
                           });
                        }
                     }
                  } else {
                     this.plugin.messages().send(p, "economy.unavailable", Text.vars("currency", cfg.currency));
                  }
               }
            }
         }
      }
   }

   private void apply(Player p, Spawner s, Kind kind, EconomyProvider ep, double price, Runnable after) {
      if (kind == UpgradeService.Kind.DROPS) {
         ++s.dropsLevel;
      } else {
         ++s.speedLevel;
      }

      s.dirty = true;
      this.plugin.messages().send(p, "upgrade.done", Text.vars("upgrade", this.plugin.messages().text("upgrade.names." + (kind == UpgradeService.Kind.DROPS ? "drops" : "speed")), "level", String.valueOf(this.level(s, kind)), "price", ep.format(price)));
      this.plugin.holograms().update(s);
      if (after != null) {
         after.run();
      }

   }

   public static enum Kind {
      DROPS,
      SPEED;

      // $FF: synthetic method
      private static Kind[] $values() {
         return new Kind[]{DROPS, SPEED};
      }
   }
}
