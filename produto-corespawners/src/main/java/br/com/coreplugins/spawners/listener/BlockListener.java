package br.com.coreplugins.spawners.listener;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.manager.BoosterManager;
import br.com.coreplugins.spawners.manager.SpawnerManager;
import br.com.coreplugins.spawners.model.BoosterType;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.util.Amounts;
import br.com.coreplugins.spawners.util.Eggs;
import br.com.coreplugins.spawners.util.Items;
import br.com.coreplugins.spawners.util.Text;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.Event.Result;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

public final class BlockListener implements Listener {
   private final SpawnersProduct plugin;
   private final Map plans = new HashMap();

   public BlockListener(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   private ItemStack hand(Player p) {
      return p.getInventory().getItemInHand();
   }

   private void setHand(Player p, ItemStack it) {
      p.getInventory().setItemInHand(it);
   }

   private boolean offHand(PlayerInteractEvent e) {
      try {
         return e.getHand() == EquipmentSlot.OFF_HAND;
      } catch (Throwable var3) {
         return false;
      }
   }

   private boolean protectionOn() {
      return this.plugin.getConfig().getBoolean("protection.enabled", true);
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onPlace(BlockPlaceEvent e) {
      Plan plan = this.prepare(e);
      if (plan != null) {
         if (this.protectionOn()) {
            this.plans.put(e.getPlayer().getUniqueId(), plan);
         } else {
            this.commit(plan);
         }

      }
   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void onPlaceFinal(BlockPlaceEvent e) {
      Plan plan = (Plan)this.plans.remove(e.getPlayer().getUniqueId());
      if (plan != null && plan.event == e) {
         if (!e.canBuild()) {
            this.plugin.messages().send(e.getPlayer(), "block.protected");
         } else {
            this.commit(plan);
         }
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      this.plans.remove(e.getPlayer().getUniqueId());
   }

   private Plan prepare(BlockPlaceEvent e) {
      String[] mark = Items.readMark(this.plugin.getLoader(), e.getItemInHand());
      if (mark == null) {
         return null;
      } else {
         Player p = e.getPlayer();
         SpawnerType t = this.plugin.types().get(mark[0]);
         if (t == null) {
            e.setCancelled(true);
            p.sendMessage(Text.color("&cEste gerador é de um tipo que não existe mais (" + mark[0] + ")."));
            return null;
         } else {
            int stack;
            try {
               stack = Math.max(1, Integer.parseInt(mark[1]));
            } catch (NumberFormatException var18) {
               stack = 1;
            }

            int units = p.isSneaking() && p.hasPermission("corespawners.pack") && this.plugin.getConfig().getBoolean("general.shift-place-all", true) ? Math.max(1, e.getItemInHand().getAmount()) : 1;
            long total = (long)stack * (long)units;
            stack = (int)Math.min(2147483647L, total);
            boolean egg = "1".equals(mark[2]) || !this.plugin.eggRequired();
            Location loc = e.getBlockPlaced().getLocation();
            if (this.plugin.getConfig().getStringList("general.world-blacklist").contains(loc.getWorld().getName())) {
               e.setCancelled(true);
               this.plugin.messages().send(p, "block.world-blocked");
               return null;
            } else if (this.plugin.getConfig().getBoolean("general.survival-only", true) && p.getGameMode() != GameMode.SURVIVAL) {
               e.setCancelled(true);
               this.plugin.messages().send(p, "general.survival-only");
               return null;
            } else if (!this.plugin.perm(p, "place")) {
               e.setCancelled(true);
               return null;
            } else if (!t.permission.isEmpty() && !p.hasPermission(t.permission)) {
               e.setCancelled(true);
               this.plugin.messages().send(p, "block.type-permission", Text.vars("permission", t.permission));
               return null;
            } else {
               Spawner target = this.plugin.spawners().findMergeTarget(p.getUniqueId(), t.id, loc, this.plugin.getConfig().getInt("general.merge-radius", 5));
               if (target != null && target.egg != egg) {
                  target = null;
               }

               if (target != null) {
                  if (t.stackMax > 0 && (long)target.stack + (long)stack > (long)t.stackMax) {
                     e.setCancelled(true);
                     this.plugin.messages().send(p, "block.stack-max", Text.vars("max", String.valueOf(t.stackMax)));
                     return null;
                  }
               } else if (t.stackMax > 0 && stack > t.stackMax) {
                  e.setCancelled(true);
                  this.plugin.messages().send(p, "block.stack-max", Text.vars("max", String.valueOf(t.stackMax)));
                  return null;
               }

               long limit = this.plugin.limits().limitOf(p);
               if (limit > 0L) {
                  long used = this.plugin.limits().used(p.getUniqueId());
                  long adding = this.plugin.limits().countStacks() ? (long)stack : (target != null ? 0L : 1L);
                  if (used + adding > limit) {
                     e.setCancelled(true);
                     this.plugin.messages().send(p, "block.limit", Text.vars("used", Amounts.number((double)used), "limit", Amounts.number((double)limit), "left", Amounts.number((double)Math.max(0L, limit - used)), "amount", Amounts.number((double)adding)));
                     return null;
                  }
               }

               return new Plan(e, t, stack, units, egg, target);
            }
         }
      }
   }

   private void commit(Plan plan) {
      BlockPlaceEvent e = plan.event;
      final Player p = e.getPlayer();
      SpawnerType t = plan.type;
      int stack = plan.stack;
      int units = plan.units;
      Location loc = e.getBlockPlaced().getLocation();
      Spawner target = plan.target;
      if (target != null && this.plugin.spawners().get(target.id) != target) {
         target = null;
      }

      if (target != null) {
         e.setCancelled(true);
         target.stack += stack;
         target.dirty = true;
         this.consume(p, units);
         this.plugin.holograms().update(target);
         this.plugin.messages().send(p, "block.merged", Text.vars("amount", String.valueOf(stack), "stack", Amounts.number((double)target.stack)));
      } else {
         final Spawner s = this.plugin.spawners().create(t, p, loc, stack, plan.egg);
         s.facing = SpawnerManager.sideOf(p.getLocation().getYaw()) + 2 & 3;
         if (units > 1) {
            final int rest = units - 1;
            Bukkit.getScheduler().runTask(this.plugin.getLoader(), new Runnable() {
               public void run() {
                  BlockListener.this.consume(p, rest);
               }
            });
         }

         Bukkit.getScheduler().runTask(this.plugin.getLoader(), new Runnable() {
            public void run() {
               BlockListener.this.plugin.spawners().applyVisual(s);
               BlockListener.this.plugin.holograms().update(s);
            }
         });
         this.plugin.messages().send(p, "block.placed", Text.vars("amount", String.valueOf(stack), "type", Text.color(t.display)));
         if (!s.egg) {
            this.plugin.messages().send(p, "egg.needed", Text.vars("entity", Text.color(t.entityName)));
         }

      }
   }

   private void consume(Player p, int n) {
      if (p.getGameMode() != GameMode.CREATIVE) {
         ItemStack h = this.hand(p);
         if (h != null) {
            if (h.getAmount() <= n) {
               this.setHand(p, (ItemStack)null);
            } else {
               h.setAmount(h.getAmount() - n);
               this.setHand(p, h);
            }

         }
      }
   }

   private void consumeOne(Player p) {
      if (p.getGameMode() != GameMode.CREATIVE) {
         ItemStack h = this.hand(p);
         if (h != null) {
            if (h.getAmount() <= 1) {
               this.setHand(p, (ItemStack)null);
            } else {
               h.setAmount(h.getAmount() - 1);
               this.setHand(p, h);
            }

         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void onBreak(BlockBreakEvent e) {
      Spawner s = this.plugin.spawners().at(e.getBlock().getLocation());
      if (s != null) {
         e.setCancelled(true);
         Player p = e.getPlayer();
         SpawnerType t = this.plugin.types().get(s.typeId);
         if (t != null) {
            if (!this.plugin.canManage(p, s)) {
               this.plugin.messages().send(p, "block.not-owner");
            } else if (this.plugin.perm(p, "break")) {
               if (t.silkTouch) {
                  ItemStack tool = this.hand(p);
                  if (tool == null || tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) < 1) {
                     this.plugin.messages().send(p, "block.silk-touch");
                     return;
                  }
               }

               boolean all = p.isSneaking() || s.stack <= 1;
               int amount = all ? s.stack : 1;
               if (all && s.totalDrops() > 0L) {
                  this.plugin.messages().send(p, "block.storage-not-empty");
               } else {
                  ItemStack item = this.plugin.createItem(t, amount, 1, s.egg);

                  for(ItemStack left : p.getInventory().addItem(new ItemStack[]{item}).values()) {
                     p.getWorld().dropItemNaturally(p.getLocation(), left);
                  }

                  if (all) {
                     if (this.plugin.getConfig().getBoolean("general.close-menu-on-break", true)) {
                        this.plugin.menus().closeFor(s.id);
                     }

                     this.plugin.spawners().remove(s);
                     e.getBlock().setType(Material.AIR);
                  } else {
                     --s.stack;
                     s.dirty = true;
                     this.plugin.holograms().update(s);
                  }

                  this.plugin.messages().send(p, "block.broken", Text.vars("amount", String.valueOf(amount), "type", Text.color(t.display)));
               }
            }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void onInteract(PlayerInteractEvent e) {
      if (e.getAction() == Action.RIGHT_CLICK_AIR) {
         this.compactPack(e);
      } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null) {
         Spawner s = this.plugin.spawners().at(e.getClickedBlock().getLocation());
         if (s != null) {
            if (this.offHand(e)) {
               e.setCancelled(true);
            } else if (e.useInteractedBlock() != Result.DENY) {
               Player p = e.getPlayer();
               ItemStack h = this.hand(p);
               boolean holdingSomething = h != null && h.getType() != Material.AIR;
               BoosterType booster = holdingSomething ? this.plugin.boosters().fromItem(h) : null;
               boolean egg = holdingSomething && Eggs.isEgg(h);
               if (booster_or_egg(booster, egg) || !p.isSneaking() || !holdingSomething) {
                  e.setCancelled(true);
                  if (!this.plugin.canAccess(p, s)) {
                     this.plugin.messages().send(p, "access.denied");
                  } else {
                     if (booster != null) {
                        if (this.plugin.perm(p, "booster")) {
                           this.useBooster(p, s, booster);
                        }
                     } else if (egg) {
                        if (this.plugin.perm(p, "egg")) {
                           this.useEgg(p, s, h);
                        }
                     } else if (this.plugin.perm(p, "use")) {
                        this.plugin.menus().openMain(p, s);
                     }

                  }
               }
            }
         }
      }
   }

   private void compactPack(PlayerInteractEvent e) {
      Player p = e.getPlayer();
      if (p.isSneaking() && !this.offHand(e) && this.plugin.getConfig().getBoolean("general.shift-place-all", true)) {
         if (p.hasPermission("corespawners.pack")) {
            ItemStack h = this.hand(p);
            if (h != null && h.getType() != Material.AIR) {
               String[] mark = Items.readMark(this.plugin.getLoader(), h);
               if (mark != null) {
                  SpawnerType t = this.plugin.types().get(mark[0]);
                  if (t != null) {
                     e.setCancelled(true);
                     boolean hasEgg = "1".equals(mark[2]) || !this.plugin.eggRequired();
                     PlayerInventory inv = p.getInventory();
                     int held = inv.getHeldItemSlot();
                     int size = Math.min(inv.getSize(), 36);
                     long total = 0L;
                     int items = 0;
                     List<Integer> slots = new ArrayList();

                     for(int i = 0; i < size; ++i) {
                        ItemStack it = inv.getItem(i);
                        if (it != null && it.getType() != Material.AIR) {
                           String[] m = Items.readMark(this.plugin.getLoader(), it);
                           if (m != null && m[0].equals(t.id) && hasEgg == ("1".equals(m[2]) || !this.plugin.eggRequired())) {
                              int each;
                              try {
                                 each = Math.max(1, Integer.parseInt(m[1]));
                              } catch (NumberFormatException var22) {
                                 each = 1;
                              }

                              total += (long)each * (long)it.getAmount();
                              items += it.getAmount();
                              slots.add(i);
                           }
                        }
                     }

                     if (items >= 2) {
                        for(int i : slots) {
                           inv.setItem(i, (ItemStack)null);
                        }

                        long made = t.stackMax > 0 ? Math.min(total, (long)t.stackMax) : total;
                        made = Math.min(made, 2147483647L);
                        inv.setItem(held, this.plugin.createItem(t, (int)made, 1, hasEgg));

                        long chunk;
                        for(long rest = total - made; rest > 0L; rest -= chunk) {
                           chunk = t.stackMax > 0 ? Math.min(rest, (long)t.stackMax) : rest;
                           chunk = Math.min(chunk, 2147483647L);

                           for(ItemStack left : inv.addItem(new ItemStack[]{this.plugin.createItem(t, (int)chunk, 1, hasEgg)}).values()) {
                              p.getWorld().dropItemNaturally(p.getLocation(), left);
                           }
                        }

                        p.updateInventory();
                        this.plugin.messages().send(p, "block.packed", Text.vars("stack", Amounts.number((double)made)));
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean booster_or_egg(BoosterType booster, boolean egg) {
      return booster != null || egg;
   }

   private void useBooster(Player p, Spawner s, BoosterType b) {
      if (this.plugin.boosters().apply(s, b) == BoosterManager.Result.ALREADY_ACTIVE) {
         this.plugin.messages().send(p, "booster.already", Text.vars("kind", this.plugin.messages().text("booster.kinds." + b.kind.name())));
      } else {
         this.consumeOne(p);
         this.plugin.holograms().update(s);
         this.plugin.messages().send(p, "booster.applied", Text.vars("booster", Text.color(b.display), "multiplier", BoosterManager.trim(b.multiplier), "time", Text.duration(b.durationSeconds)));
      }
   }

   private void useEgg(Player p, Spawner s, ItemStack hand) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      if (t != null) {
         if (this.plugin.eggRequired() && !s.egg) {
            if (!Eggs.matches(hand, t.entity)) {
               this.plugin.messages().send(p, "egg.wrong", Text.vars("entity", Text.color(t.entityName)));
            } else {
               this.consumeOne(p);
               s.egg = true;
               s.dirty = true;
               this.plugin.spawners().applyVisual(s);
               this.plugin.holograms().update(s);
               this.plugin.messages().send(p, "egg.applied", Text.vars("entity", Text.color(t.entityName)));
            }
         } else {
            this.plugin.messages().send(p, "egg.not-needed");
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void onExplode(EntityExplodeEvent e) {
      List<Block> blocks = e.blockList();
      Iterator<Block> it = blocks.iterator();

      while(it.hasNext()) {
         if (this.plugin.spawners().at(((Block)it.next()).getLocation()) != null) {
            it.remove();
         }
      }

   }

   private static final class Plan {
      final BlockPlaceEvent event;
      final SpawnerType type;
      final int stack;
      final int units;
      final boolean egg;
      final Spawner target;

      Plan(BlockPlaceEvent event, SpawnerType type, int stack, int units, boolean egg, Spawner target) {
         this.event = event;
         this.type = type;
         this.stack = stack;
         this.units = units;
         this.egg = egg;
         this.target = target;
      }
   }
}
