package br.com.coreplugins.spawners.service;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.economy.EconomyProvider;
import br.com.coreplugins.spawners.model.BoosterType;
import br.com.coreplugins.spawners.model.DropType;
import br.com.coreplugins.spawners.model.Price;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.util.Amounts;
import br.com.coreplugins.spawners.util.Text;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public final class DropService {
   private final SpawnersProduct plugin;
   private final DropItems items;

   public DropService(SpawnersProduct plugin) {
      this.plugin = plugin;
      this.items = new DropItems(plugin);
   }

   public DropItems items() {
      return this.items;
   }

   public boolean autosellActive(Player p, Spawner s, SpawnerType t) {
      if (s.autosell && t.autoSellAllowed && p.hasPermission("corespawners.autosell")) {
         String perm = this.plugin.getConfig().getString("general.autosell-permission", "");
         return perm.isEmpty() || p.hasPermission(perm);
      } else {
         return false;
      }
   }

   public void handleKill(Player p, Spawner s, SpawnerType t, Map<DropType, Long> gained) {
      Map<DropType, Long> toStore = new LinkedHashMap(gained);
      if (this.autosellActive(p, s, t)) {
         Sale sale = this.sell(p, s, gained);

         for(DropType d : sale.sold.keySet()) {
            toStore.remove(d);
         }

         if (!sale.sold.isEmpty()) {
            this.plugin.messages().send(p, "drops.autosell", Text.vars("value", sale.value(), "summary", sale.summary()));
         }
      }

      for(Map.Entry<DropType, Long> e : toStore.entrySet()) {
         this.plugin.spawners().store(s, t, e.getKey(), e.getValue());
      }

   }

   public Sale sell(Player p, Spawner s, Map<DropType, Long> amounts) {
      Sale sale = new Sale();
      double factor = ((double)1.0F + this.plugin.bonus().sellBonus(p) / (double)100.0F) * this.plugin.boosters().multiplier(s, BoosterType.Kind.SELL);
      sale.bonus = (factor - (double)1.0F) * (double)100.0F;
      Map<EconomyProvider, Double> totals = new LinkedHashMap();

      for(Map.Entry<DropType, Long> e : amounts.entrySet()) {
         DropType d = e.getKey();
         long amount = e.getValue();
         if (amount > 0L && !d.prices.isEmpty()) {
            Map<EconomyProvider, Double> part = new LinkedHashMap();
            boolean ok = true;

            for(Price pr : d.prices) {
               EconomyProvider ep = this.plugin.economy().get(pr.currency);
               if (ep == null || !ep.isAvailable()) {
                  ok = false;
                  break;
               }

               Double cur = (Double)part.get(ep);
               part.put(ep, (cur == null ? (double)0.0F : cur) + pr.amount * (double)amount * factor);
            }

            if (ok) {
               for(Map.Entry<EconomyProvider, Double> pe : part.entrySet()) {
                  Double cur = totals.get(pe.getKey());
                  totals.put(pe.getKey(), (cur == null ? (double)0.0F : cur) + pe.getValue());
               }

               sale.sold.put(d, amount);
            }
         }
      }

      if (sale.sold.isEmpty()) {
         return sale;
      } else {
         boolean anyPaid = false;
         Map<EconomyProvider, Double> paid = new LinkedHashMap();

         for(Map.Entry<EconomyProvider, Double> e : totals.entrySet()) {
            if (e.getValue() > (double)0.0F && this.plugin.economy().pay(p, e.getKey(), e.getValue())) {
               anyPaid = true;
               paid.put(e.getKey(), e.getValue());
            } else if (e.getValue() > (double)0.0F) {
               this.plugin.getLogger().warning("Não foi possível pagar " + e.getValue() + " em " + e.getKey().id() + " para " + p.getName());
            }
         }

         if (!anyPaid) {
            sale.sold.clear();
            return sale;
         } else {
            sale.totals.putAll(paid);
            long items = 0L;

            for(Long n : sale.sold.values()) {
               items += n;
            }

            this.plugin.stats().addSale(p, items, paid);
            return sale;
         }
      }
   }

   public void sellFromStorage(Player p, Spawner s, DropType only) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      if (t != null) {
         if (!this.plugin.dropsEnabled(t)) {
            this.plugin.messages().send(p, "drops.disabled");
         } else if (!t.sellEnabled) {
            this.plugin.messages().send(p, "drops.sell-disabled");
         } else if (this.plugin.perm(p, "sell")) {
            if (!t.sellPermission.isEmpty() && !p.hasPermission(t.sellPermission)) {
               this.plugin.messages().send(p, "drops.no-permission");
            } else {
               Map<DropType, Long> amounts = new LinkedHashMap();

               for(DropType d : t.drops().values()) {
                  if (only == null || only == d) {
                     long a = s.dropAmount(d.key);
                     if (a > 0L) {
                        amounts.put(d, a);
                     }
                  }
               }

               if (amounts.isEmpty()) {
                  this.plugin.messages().send(p, "drops.nothing");
               } else {
                  Sale sale = this.sell(p, s, amounts);
                  if (sale.sold.isEmpty()) {
                     this.plugin.messages().send(p, "economy.error");
                  } else {
                     for(Map.Entry<DropType, Long> e : sale.sold.entrySet()) {
                        s.drops.put(e.getKey().key, Math.max(0L, s.dropAmount(e.getKey().key) - e.getValue()));
                     }

                     s.dirty = true;
                     String bonus = Amounts.number(sale.bonus);
                     if (only != null && sale.sold.size() == 1) {
                        this.plugin.messages().send(p, "drops.sold", Text.vars("amount", Amounts.number((double)sale.sold.get(only)), "drop", Text.color(only.name), "value", sale.value(), "bonus", bonus));
                     } else {
                        this.plugin.messages().send(p, "drops.sold-all", Text.vars("value", sale.value(), "bonus", bonus));
                     }

                     this.plugin.holograms().update(s);
                  }
               }
            }
         }
      }
   }

   public String unitValue(DropType d, double amount) {
      Map<EconomyProvider, Double> totals = new LinkedHashMap();

      for(Price pr : d.prices) {
         EconomyProvider ep = this.plugin.economy().get(pr.currency);
         if (ep == null) {
            return "?";
         }

         Double cur = (Double)totals.get(ep);
         totals.put(ep, (cur == null ? (double)0.0F : cur) + pr.amount * amount);
      }

      if (totals.isEmpty()) {
         return "-";
      } else {
         StringBuilder sb = new StringBuilder();

         for(Map.Entry<EconomyProvider, Double> e : totals.entrySet()) {
            if (sb.length() > 0) {
               sb.append(", ");
            }

            sb.append(e.getKey().format(e.getValue()));
         }

         return sb.toString();
      }
   }

   public void collect(Player p, Spawner s, DropType d) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      if (t != null) {
         if (!this.plugin.dropsEnabled(t)) {
            this.plugin.messages().send(p, "drops.disabled");
         } else if (!d.collect) {
            this.plugin.messages().send(p, "drops.collect-disabled");
         } else if (this.plugin.perm(p, "collect")) {
            if (!t.collectPermission.isEmpty() && !p.hasPermission(t.collectPermission)) {
               this.plugin.messages().send(p, "drops.no-permission");
            } else {
               long stored = s.dropAmount(d.key);
               if (stored <= 0L) {
                  this.plugin.messages().send(p, "drops.nothing");
               } else {
                  ItemStack proto = this.items.create(t, d, 1);
                  int maxStack = Math.max(1, proto.getMaxStackSize());
                  long capacity = 0L;

                  for(int i = 0; i < 36; ++i) {
                     ItemStack cur = p.getInventory().getItem(i);
                     if (cur != null && !cur.getType().name().equals("AIR")) {
                        if (cur.isSimilar(proto)) {
                           capacity += (long)Math.max(0, maxStack - cur.getAmount());
                        }
                     } else {
                        capacity += (long)maxStack;
                     }
                  }

                  long give = Math.min(stored, capacity);
                  if (give <= 0L) {
                     this.plugin.messages().send(p, "drops.inventory-full");
                  } else {
                     int n;
                     for(long left = give; left > 0L; left -= (long)n) {
                        n = (int)Math.min(left, (long)maxStack);
                        ItemStack c = proto.clone();
                        c.setAmount(n);

                        for(ItemStack o : new ArrayList<>(p.getInventory().addItem(new ItemStack[]{c}).values())) {
                           p.getWorld().dropItemNaturally(p.getLocation(), o);
                        }
                     }

                     s.drops.put(d.key, stored - give);
                     s.dirty = true;
                     this.plugin.messages().send(p, "drops.collected", Text.vars("amount", Amounts.number((double)give), "drop", Text.color(d.name)));
                     this.plugin.holograms().update(s);
                  }
               }
            }
         }
      }
   }

   public void deposit(Player p, Spawner s, Inventory inv, int slot, boolean all) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      ItemStack clicked = inv.getItem(slot);
      if (t != null && clicked != null) {
         String[] id = this.items.identify(clicked);
         if (id != null) {
            DropType d = id[0].equals(t.id) ? (DropType)t.drops().get(id[1]) : null;
            if (d == null) {
               this.plugin.messages().send(p, "drops.deposit-wrong");
            } else if (!this.plugin.dropsEnabled(t)) {
               this.plugin.messages().send(p, "drops.disabled");
            } else if (!d.collect) {
               this.plugin.messages().send(p, "drops.deposit-disabled");
            } else if (this.plugin.perm(p, "collect")) {
               if (!t.collectPermission.isEmpty() && !p.hasPermission(t.collectPermission)) {
                  this.plugin.messages().send(p, "drops.no-permission");
               } else {
                  long stored = s.dropAmount(d.key);
                  long space = t.storageMax > 0L ? Math.max(0L, t.storageMax - stored) : Long.MAX_VALUE;
                  if (space <= 0L) {
                     this.plugin.messages().send(p, "drops.deposit-full");
                  } else {
                     long moved = 0L;
                     int limit = Math.min(inv.getSize(), 36);

                     for(int i = 0; i < limit && moved < space; ++i) {
                        if (all || i == slot) {
                           ItemStack cur = inv.getItem(i);
                           if (cur != null) {
                              String[] other = this.items.identify(cur);
                              if (other != null && other[0].equals(id[0]) && other[1].equals(id[1])) {
                                 int take = (int)Math.min((long)cur.getAmount(), space - moved);
                                 if (take <= 0) {
                                    break;
                                 }

                                 if (take >= cur.getAmount()) {
                                    inv.setItem(i, (ItemStack)null);
                                 } else {
                                    cur.setAmount(cur.getAmount() - take);
                                    inv.setItem(i, cur);
                                 }

                                 moved += (long)take;
                              }
                           }
                        }
                     }

                     if (moved > 0L) {
                        s.drops.put(d.key, stored + moved);
                        s.dirty = true;
                        this.plugin.messages().send(p, "drops.deposited", Text.vars("amount", Amounts.number((double)moved), "drop", Text.color(d.name)));
                        this.plugin.holograms().update(s);
                     }
                  }
               }
            }
         }
      }
   }

   public static final class Sale {
      public final Map<DropType, Long> sold = new LinkedHashMap();
      public final Map<EconomyProvider, Double> totals = new LinkedHashMap();
      public double bonus;

      public String value() {
         StringBuilder sb = new StringBuilder();

         for(Map.Entry<EconomyProvider, Double> e : this.totals.entrySet()) {
            if (sb.length() > 0) {
               sb.append(", ");
            }

            sb.append(e.getKey().format(e.getValue()));
         }

         return sb.toString();
      }

      public String summary() {
         StringBuilder sb = new StringBuilder();

         for(Map.Entry<DropType, Long> e : this.sold.entrySet()) {
            if (sb.length() > 0) {
               sb.append(", ");
            }

            sb.append(Amounts.letter((double)e.getValue())).append("x ").append(Text.color(e.getKey().name));
         }

         return sb.toString();
      }
   }
}
