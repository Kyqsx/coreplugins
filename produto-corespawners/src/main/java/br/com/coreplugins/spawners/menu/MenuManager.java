package br.com.coreplugins.spawners.menu;

import br.com.coreplugins.spawners.Defaults;
import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.economy.EconomyProvider;
import br.com.coreplugins.spawners.manager.BoosterManager;
import br.com.coreplugins.spawners.model.BoosterType;
import br.com.coreplugins.spawners.model.DropType;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.model.UpgradeConfig;
import br.com.coreplugins.spawners.service.UpgradeService;
import br.com.coreplugins.spawners.util.Amounts;
import br.com.coreplugins.spawners.util.Items;
import br.com.coreplugins.spawners.util.Text;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class MenuManager implements Listener {
   private final SpawnersProduct plugin;
   private YamlConfiguration cfg;
   private YamlConfiguration defaults;
   private final Map prompts = new ConcurrentHashMap();

   public MenuManager(SpawnersProduct plugin) {
      this.plugin = plugin;
      this.reload();
   }

   public void reload() {
      this.cfg = YamlConfiguration.loadConfiguration(new File(this.plugin.getDataFolder(), "menus.yml"));
      this.defaults = Defaults.load(this.plugin, "menus.yml");
   }

   private ConfigurationSection sec(String path) {
      ConfigurationSection s = this.cfg.getConfigurationSection(path);
      return (s == null || s.getKeys(false).isEmpty()) && this.defaults != null ? this.defaults.getConfigurationSection(path) : s;
   }

   private ConfigurationSection child(ConfigurationSection parent, String key) {
      if (parent == null) {
         return null;
      } else {
         ConfigurationSection c = parent.getConfigurationSection(key);
         return (c == null || c.getKeys(false).isEmpty()) && this.defaults != null ? this.defaults.getConfigurationSection(parent.getCurrentPath() + "." + key) : c;
      }
   }

   private Holder create(String kind, Spawner s, int page, String menuPath, Map vars) {
      ConfigurationSection m = this.sec(menuPath);
      int size = m == null ? 27 : m.getInt("size", 27);
      size = Math.max(9, Math.min(54, size / 9 * 9));
      String title = Text.render(m == null ? "&8Gerador" : m.getString("title", "&8Gerador"), vars);
      if (title.length() > 32) {
         title = title.substring(0, 32);
      }

      Holder h = new Holder(kind, s.id, page);
      h.inv = Bukkit.createInventory(h, size, title);
      return h;
   }

   private void put(Holder h, ConfigurationSection parent, String key, Map vars, Click action) {
      ConfigurationSection item = this.child(parent, key);
      if (item != null) {
         int slot = item.getInt("slot", -1);
         this.place(h, slot, Items.build(item, vars), action);
      }
   }

   private void place(Holder h, int slot, ItemStack item, Click action) {
      if (slot >= 0 && slot < h.inv.getSize()) {
         h.inv.setItem(slot, item);
         if (action != null) {
            h.actions.put(slot, action);
         }

      }
   }

   private void putAt(Holder h, ConfigurationSection menu, String slotKey, String itemKey, Map vars, Click action) {
      if (menu != null) {
         this.place(h, menu.getInt(slotKey, this.defaultSlot(menu, slotKey)), Items.build(this.child(menu, itemKey), vars), action);
      }
   }

   private int defaultSlot(ConfigurationSection menu, String slotKey) {
      return this.defaults != null && menu != null ? this.defaults.getInt(menu.getCurrentPath() + "." + slotKey, -1) : -1;
   }

   private Click backToMain(final Spawner s) {
      return new Click() {
         public void run(Player p, ClickType type) {
            MenuManager.this.openMain(p, s);
         }
      };
   }

   public void refresh(Player p) {
      Inventory top = p.getOpenInventory().getTopInventory();
      if (top != null && top.getHolder() instanceof Holder) {
         Holder h = (Holder)top.getHolder();
         Spawner s = this.plugin.spawners().get(h.spawnerId);
         if (s == null) {
            p.closeInventory();
         } else {
            if (h.kind.equals("drops")) {
               this.openDrops(p, s);
            } else if (h.kind.equals("upgrades")) {
               this.openUpgrades(p, s);
            } else if (h.kind.equals("friends")) {
               this.openFriends(p, s, h.page);
            } else if (h.kind.equals("boosters")) {
               this.openBoosters(p, s);
            } else {
               this.openMain(p, s);
            }

         }
      }
   }

   public void closeFor(long spawnerId) {
      for(Player p : Bukkit.getOnlinePlayers()) {
         Inventory top = p.getOpenInventory().getTopInventory();
         if (top != null && top.getHolder() instanceof Holder && ((Holder)top.getHolder()).spawnerId == spawnerId) {
            p.closeInventory();
         }
      }

   }

   public void openMain(Player p, final Spawner s) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      if (t != null) {
         Map<String, String> vars = this.plugin.spawners().vars(s);
         ConfigurationSection m = this.sec("main");
         Holder h = this.create("main", s, 0, "main", vars);
         this.put(h, m, "info", vars, (Click)null);
         if (this.plugin.dropsEnabled(t)) {
            this.put(h, m, "drops", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  MenuManager.this.openDrops(pl, s);
               }
            });
         }

         this.put(h, m, "boosters", vars, new Click() {
            public void run(Player pl, ClickType type) {
               MenuManager.this.openBoosters(pl, s);
            }
         });
         if (this.plugin.canManage(p, s)) {
            this.put(h, m, "upgrades", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  MenuManager.this.openUpgrades(pl, s);
               }
            });
            this.put(h, m, "friends", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  MenuManager.this.openFriends(pl, s, 0);
               }
            });
            this.put(h, m, "status", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  if (MenuManager.this.plugin.perm(pl, "toggle.status")) {
                     s.enabled = !s.enabled;
                     s.dirty = true;
                     MenuManager.this.plugin.messages().send(pl, "toggle.status", Text.vars("state", MenuManager.this.plugin.messages().on(s.enabled)));
                     MenuManager.this.refresh(pl);
                  }
               }
            });
            this.put(h, m, "public", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  if (MenuManager.this.plugin.perm(pl, "toggle.public")) {
                     s.isPublic = !s.isPublic;
                     s.dirty = true;
                     MenuManager.this.plugin.messages().send(pl, "toggle.public", Text.vars("state", MenuManager.this.plugin.messages().on(s.isPublic)));
                     MenuManager.this.refresh(pl);
                  }
               }
            });
            this.put(h, m, "hologram", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  if (MenuManager.this.plugin.perm(pl, "toggle.hologram")) {
                     s.hologram = !s.hologram;
                     s.dirty = true;
                     MenuManager.this.plugin.holograms().update(s);
                     MenuManager.this.plugin.messages().send(pl, "toggle.hologram", Text.vars("state", MenuManager.this.plugin.messages().on(s.hologram)));
                     MenuManager.this.refresh(pl);
                  }
               }
            });
            if (t.autoSellAllowed) {
               this.put(h, m, "autosell", vars, new Click() {
                  public void run(Player pl, ClickType type) {
                     String perm = MenuManager.this.plugin.getConfig().getString("general.autosell-permission", "");
                     if (pl.hasPermission("corespawners.autosell") && (perm.isEmpty() || pl.hasPermission(perm))) {
                        s.autosell = !s.autosell;
                        s.dirty = true;
                        MenuManager.this.plugin.messages().send(pl, "toggle.autosell", Text.vars("state", MenuManager.this.plugin.messages().on(s.autosell)));
                        MenuManager.this.refresh(pl);
                     } else {
                        MenuManager.this.plugin.messages().send(pl, "toggle.autosell-no-permission");
                     }
                  }
               });
            }
         }

         p.openInventory(h.inv);
      }
   }

   public void openDrops(Player p, final Spawner s) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      if (t != null) {
         if (!this.plugin.dropsEnabled(t)) {
            this.plugin.messages().send(p, "drops.disabled");
         } else {
            Map<String, String> vars = this.plugin.spawners().vars(s);
            ConfigurationSection m = this.sec("drops");
            Holder h = this.create("drops", s, 0, "drops", vars);
            List<Integer> slots = (List<Integer>)(m == null ? new ArrayList() : m.getIntegerList("slots"));
            int i = 0;

            for(final DropType d : t.drops().values()) {
               if (i >= slots.size()) {
                  break;
               }

               long stored = s.dropAmount(d.key);
               Map<String, String> dv = new HashMap(vars);
               dv.put("drop", Text.color(d.name));
               dv.put("stored", Amounts.number((double)stored));
               dv.put("unit_value", this.plugin.drops().unitValue(d, (double)1.0F));
               dv.put("total_value", this.plugin.drops().unitValue(d, (double)stored));
               ItemStack icon = Items.parse(d.materialSpec, 1);
               ConfigurationSection tpl = this.child(m, "item");
               Items.decorate(icon, tpl == null ? "{drop}" : tpl.getString("name", "{drop}"), tpl == null ? null : tpl.getStringList("lore"), dv, false);
               this.place(h, (Integer)slots.get(i), icon, new Click() {
                  public void run(Player pl, ClickType type) {
                     if (type.isRightClick()) {
                        MenuManager.this.plugin.drops().collect(pl, s, d);
                     } else {
                        MenuManager.this.plugin.drops().sellFromStorage(pl, s, d);
                     }

                     MenuManager.this.refresh(pl);
                  }
               });
               ++i;
            }

            this.putAt(h, m, "sell-all-slot", "sell-all", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  MenuManager.this.plugin.drops().sellFromStorage(pl, s, (DropType)null);
                  MenuManager.this.refresh(pl);
               }
            });
            this.putAt(h, m, "back-slot", "back", vars, this.backToMain(s));
            p.openInventory(h.inv);
         }
      }
   }

   public void openUpgrades(Player p, Spawner s) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      if (t != null) {
         if (!this.plugin.canManage(p, s)) {
            this.plugin.messages().send(p, "access.only-owner");
         } else {
            Map<String, String> vars = this.plugin.spawners().vars(s);
            ConfigurationSection m = this.sec("upgrades");
            Holder h = this.create("upgrades", s, 0, "upgrades", vars);
            this.upgradeItem(h, m, "drops", "drops-slot", UpgradeService.Kind.DROPS, s, t, vars);
            this.upgradeItem(h, m, "speed", "speed-slot", UpgradeService.Kind.SPEED, s, t, vars);
            this.putAt(h, m, "back-slot", "back", vars, this.backToMain(s));
            p.openInventory(h.inv);
         }
      }
   }

   private void upgradeItem(Holder h, ConfigurationSection m, String key, String slotKey, final UpgradeService.Kind kind, final Spawner s, SpawnerType t, Map vars) {
      if (m != null) {
         UpgradeConfig uc = this.plugin.upgrades().config(t, kind);
         if (uc.enabled()) {
            int level = this.plugin.upgrades().level(s, kind);
            boolean max = level >= uc.maxLevel;
            Map<String, String> v = new HashMap(vars);
            v.put("level", String.valueOf(level));
            v.put("max", String.valueOf(uc.maxLevel));
            if (kind == UpgradeService.Kind.DROPS) {
               v.put("value", String.valueOf(this.plugin.spawners().dropsPerMob(s, t)));
               v.put("next", String.valueOf(Math.max(1L, (long)((double)1.0F + (double)(level + 1) * uc.perLevel))));
            } else {
               v.put("value", String.valueOf(this.plugin.spawners().interval(s, t)));
               v.put("next", String.valueOf((int)Math.max((double)1.0F, Math.max(uc.minSeconds, (double)t.intervalSeconds - (double)(level + 1) * uc.perLevel))));
            }

            EconomyProvider ep = this.plugin.economy().get(uc.currency);
            v.put("price", ep == null ? "?" : ep.format(uc.priceFor(level)));
            ConfigurationSection item = this.child(m, max ? key + "-max" : key);
            if (item != null) {
               this.place(h, m.getInt(slotKey, this.defaultSlot(m, slotKey)), Items.build(item, v), max ? null : new Click() {
                  public void run(final Player pl, ClickType type) {
                     MenuManager.this.plugin.upgrades().buy(pl, s, kind, new Runnable() {
                        public void run() {
                           MenuManager.this.refresh(pl);
                        }
                     });
                  }
               });
            }
         }
      }
   }

   public void openBoosters(Player p, Spawner s) {
      Map<String, String> vars = this.plugin.spawners().vars(s);
      ConfigurationSection m = this.sec("boosters");
      Holder h = this.create("boosters", s, 0, "boosters", vars);

      for(BoosterType.Kind k : BoosterType.Kind.values()) {
         BoosterType b = this.plugin.boosters().active(s, k);
         Map<String, String> v = new HashMap(vars);
         v.put("state", this.plugin.messages().text(b != null ? "booster.state-active" : "booster.state-inactive"));
         v.put("booster", b == null ? "-" : Text.color(b.display));
         v.put("multiplier", b == null ? "-" : BoosterManager.trim(b.multiplier));
         v.put("time", b == null ? "-" : Text.duration(this.plugin.boosters().remainingSeconds(s, k)));
         ConfigurationSection item = this.child(m, k.name().toLowerCase(Locale.ROOT));
         if (item != null) {
            this.place(h, item.getInt("slot", -1), Items.build(item, v), (Click)null);
         }
      }

      this.putAt(h, m, "back-slot", "back", vars, this.backToMain(s));
      p.openInventory(h.inv);
   }

   public void openFriends(Player p, final Spawner s, int page) {
      if (!this.plugin.canManage(p, s)) {
         this.plugin.messages().send(p, "access.only-owner");
      } else if (this.plugin.perm(p, "friends")) {
         Map<String, String> vars = this.plugin.spawners().vars(s);
         ConfigurationSection m = this.sec("friends");
         List<Integer> slots = (List<Integer>)(m == null ? new ArrayList() : m.getIntegerList("slots"));
         int per = Math.max(1, slots.size());
         List<Map.Entry<UUID, String>> all = new ArrayList(s.friends.entrySet());
         int pages = Math.max(1, (all.size() + per - 1) / per);
         final int cur = Math.max(0, Math.min(page, pages - 1));
         Holder h = this.create("friends", s, cur, "friends", vars);

         for(int i = 0; i < per && cur * per + i < all.size(); ++i) {
            final Map.Entry<UUID, String> f = (Map.Entry)all.get(cur * per + i);
            Map<String, String> fv = new HashMap(vars);
            fv.put("friend", (String)f.getValue());
            ConfigurationSection fs = this.child(m, "friend");
            this.place(h, (Integer)slots.get(i), Items.build(fs, fv), new Click() {
               public void run(Player pl, ClickType type) {
                  if (type.isRightClick() && MenuManager.this.plugin.perm(pl, "friends.remove") && s.friends.remove(f.getKey()) != null) {
                     s.dirty = true;
                     MenuManager.this.plugin.messages().send(pl, "friends.removed", Text.vars("player", (String)f.getValue()));
                     MenuManager.this.openFriends(pl, s, cur);
                  }

               }
            });
         }

         this.putAt(h, m, "add-slot", "add", vars, new Click() {
            public void run(Player pl, ClickType type) {
               MenuManager.this.prompts.put(pl.getUniqueId(), s.id);
               pl.closeInventory();
               MenuManager.this.plugin.messages().send(pl, "friends.prompt");
            }
         });
         if (cur > 0) {
            this.putAt(h, m, "previous-slot", "previous", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  MenuManager.this.openFriends(pl, s, cur - 1);
               }
            });
         }

         if (cur < pages - 1) {
            this.putAt(h, m, "next-slot", "next", vars, new Click() {
               public void run(Player pl, ClickType type) {
                  MenuManager.this.openFriends(pl, s, cur + 1);
               }
            });
         }

         this.putAt(h, m, "back-slot", "back", vars, this.backToMain(s));
         p.openInventory(h.inv);
      }
   }

   @EventHandler
   public void onClick(InventoryClickEvent e) {
      Inventory top = e.getView().getTopInventory();
      if (top != null && top.getHolder() instanceof Holder) {
         e.setCancelled(true);
         if (e.getWhoClicked() instanceof Player && e.getRawSlot() >= 0) {
            Holder h = (Holder)top.getHolder();
            Player p = (Player)e.getWhoClicked();
            boolean bottom = e.getRawSlot() >= top.getSize();
            Click c = null;
            if (bottom) {
               if (!"drops".equals(h.kind)) {
                  return;
               }
            } else {
               c = (Click)h.actions.get(e.getRawSlot());
               if (c == null) {
                  return;
               }
            }

            Spawner s = this.plugin.spawners().get(h.spawnerId);
            if (s != null && this.plugin.canAccess(p, s)) {
               if (!this.plugin.perm(p, "use")) {
                  p.closeInventory();
               } else if (!bottom) {
                  c.run(p, e.getClick());
               } else {
                  ClickType ct = e.getClick();
                  if (ct == ClickType.LEFT || ct == ClickType.RIGHT || ct == ClickType.SHIFT_LEFT || ct == ClickType.SHIFT_RIGHT) {
                     this.plugin.drops().deposit(p, s, e.getView().getBottomInventory(), e.getSlot(), ct.isShiftClick());
                     this.refresh(p);
                  }

               }
            } else {
               p.closeInventory();
            }
         }
      }
   }

   @EventHandler
   public void onDrag(InventoryDragEvent e) {
      Inventory top = e.getView().getTopInventory();
      if (top != null && top.getHolder() instanceof Holder) {
         e.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.LOWEST
   )
   public void onChat(AsyncPlayerChatEvent e) {
      final Long id = (Long)this.prompts.remove(e.getPlayer().getUniqueId());
      if (id != null) {
         e.setCancelled(true);
         final Player p = e.getPlayer();
         final String text = e.getMessage().trim();
         if (text.equalsIgnoreCase("cancelar")) {
            Bukkit.getScheduler().runTask(this.plugin.getLoader(), new Runnable() {
               public void run() {
                  MenuManager.this.plugin.messages().send(p, "general.cancelled");
                  Spawner s = MenuManager.this.plugin.spawners().get(id);
                  if (s != null) {
                     MenuManager.this.openFriends(p, s, 0);
                  }

               }
            });
         } else {
            final OfflinePlayer[] target = new OfflinePlayer[1];
            target[0] = Bukkit.getOfflinePlayer(text);
            Bukkit.getScheduler().runTask(this.plugin.getLoader(), new Runnable() {
               public void run() {
                  MenuManager.this.addFriend(p, id, text, target[0]);
               }
            });
         }
      }
   }

   private void addFriend(Player p, long id, String typed, OfflinePlayer target) {
      Spawner s = this.plugin.spawners().get(id);
      if (s != null && p.isOnline() && this.plugin.canManage(p, s) && this.plugin.perm(p, "friends.add")) {
         if (target != null && (target.isOnline() || target.hasPlayedBefore())) {
            if (target.getUniqueId().equals(s.owner)) {
               this.plugin.messages().send(p, "friends.is-owner");
            } else if (s.friends.containsKey(target.getUniqueId())) {
               this.plugin.messages().send(p, "friends.exists");
            } else {
               int max = this.plugin.getConfig().getInt("general.friend-max", 0);
               if (max > 0 && s.friends.size() >= max) {
                  this.plugin.messages().send(p, "friends.max", Text.vars("max", String.valueOf(max)));
               } else {
                  String name = target.getName() == null ? typed : target.getName();
                  s.friends.put(target.getUniqueId(), name);
                  s.dirty = true;
                  this.plugin.messages().send(p, "friends.added", Text.vars("player", name));
               }
            }
         } else {
            this.plugin.messages().send(p, "friends.not-found");
         }

         this.openFriends(p, s, 0);
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      this.prompts.remove(e.getPlayer().getUniqueId());
   }

   private static final class Holder implements InventoryHolder {
      final String kind;
      final long spawnerId;
      final int page;
      final Map actions = new HashMap();
      Inventory inv;

      Holder(String kind, long spawnerId, int page) {
         this.kind = kind;
         this.spawnerId = spawnerId;
         this.page = page;
      }

      public Inventory getInventory() {
         return this.inv;
      }
   }

   private interface Click {
      void run(Player var1, ClickType var2);
   }
}
