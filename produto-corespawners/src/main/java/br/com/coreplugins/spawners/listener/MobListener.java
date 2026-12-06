package br.com.coreplugins.spawners.listener;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.util.ActionBar;
import br.com.coreplugins.spawners.util.Amounts;
import br.com.coreplugins.spawners.util.Compat;
import br.com.coreplugins.spawners.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.player.PlayerInteractEntityEvent;

public final class MobListener implements Listener {
   private final SpawnersProduct plugin;

   public MobListener(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   private static Player attacker(EntityDamageByEntityEvent e) {
      Entity d = e.getDamager();
      if (d instanceof Player) {
         return (Player)d;
      } else {
         return d instanceof Projectile && ((Projectile)d).getShooter() instanceof Player ? (Player)((Projectile)d).getShooter() : null;
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void onDamage(EntityDamageEvent e) {
      Spawner s = this.plugin.spawners().ofEntity(e.getEntity());
      if (s != null) {
         Player p = e instanceof EntityDamageByEntityEvent ? attacker((EntityDamageByEntityEvent)e) : null;
         if (p == null) {
            if (!this.plugin.getConfig().getBoolean("general.mob-natural-damage", false)) {
               e.setCancelled(true);
            }

         } else {
            SpawnerType t = this.plugin.types().get(s.typeId);
            if (t == null) {
               e.setCancelled(true);
            } else if (p.getGameMode() != GameMode.SURVIVAL) {
               e.setCancelled(true);
               this.plugin.messages().send(p, "general.survival-only");
            } else if (!this.plugin.canAccess(p, s)) {
               e.setCancelled(true);
               this.plugin.messages().send(p, "access.denied");
            } else if (!p.hasPermission("corespawners.kill")) {
               e.setCancelled(true);
               this.plugin.messages().send(p, "access.kill-denied", Text.vars("permission", "corespawners.kill"));
            } else if (!t.killPermission.isEmpty() && !p.hasPermission(t.killPermission)) {
               e.setCancelled(true);
               this.plugin.messages().send(p, "access.kill-denied", Text.vars("permission", t.killPermission));
            } else {
               LivingEntity mob = (LivingEntity)e.getEntity();
               double damage = e.getFinalDamage();
               double before = mob.getHealth();
               boolean hud = this.plugin.getConfig().getBoolean("general.actionbar-hit", true);
               if (damage >= before) {
                  e.setCancelled(true);
                  long mobsBefore = s.mobs;
                  this.plugin.spawners().kill(p, s, p.isSneaking());
                  if (hud) {
                     ActionBar.send(p, this.plugin.messages().text("actionbar.kill", Text.vars("killed", Amounts.number((double)(mobsBefore - s.mobs)), "damage", Amounts.number(damage), "mobs", Amounts.number((double)s.mobs))));
                  }
               } else if (hud) {
                  ActionBar.send(p, this.plugin.messages().text("actionbar.hit", Text.vars("health", Amounts.number(before - damage), "max", Amounts.number(Compat.maxHealth(mob)), "damage", Amounts.number(damage), "mobs", Amounts.number((double)s.mobs))));
               }

            }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onDeath(EntityDeathEvent e) {
      final Spawner s = this.plugin.spawners().ofEntity(e.getEntity());
      if (s != null) {
         e.getDrops().clear();
         e.setDroppedExp(0);
         this.plugin.spawners().entityGone(e.getEntity());
         Bukkit.getScheduler().runTask(this.plugin.getLoader(), new Runnable() {
            public void run() {
               MobListener.this.plugin.spawners().ensureEntity(s);
            }
         });
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void onCombust(EntityCombustEvent e) {
      if (this.plugin.spawners().ofEntity(e.getEntity()) != null && !this.plugin.getConfig().getBoolean("general.mob-natural-damage", false)) {
         e.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void onInteractEntity(PlayerInteractEntityEvent e) {
      if (this.plugin.spawners().ofEntity(e.getRightClicked()) != null) {
         e.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void onSpawn(CreatureSpawnEvent e) {
      if (e.getSpawnReason() == SpawnReason.SPAWNER && this.plugin.spawners().nearManaged(e.getLocation())) {
         e.setCancelled(true);
      }

   }
}
