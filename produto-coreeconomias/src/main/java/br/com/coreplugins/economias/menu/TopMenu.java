package br.com.coreplugins.economias.menu;

import br.com.coreplugins.economias.economy.Currency;
import br.com.coreplugins.economias.storage.Storage;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class TopMenu implements Listener {
   private static final int MAX_TITLE = 32;
   private static final int SIZE = 36;
   private static final int[] SLOTS = new int[]{10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
   private static final int PREVIOUS_SLOT = 30;
   private static final int NEXT_SLOT = 32;
   private final Logger logger;

   public TopMenu(Logger logger) {
      this.logger = logger;
   }

   public void open(Player p, Currency c, List<Storage.TopEntry> list) {
      Holder h = new Holder();
      h.currency = c;
      h.list = list;
      h.inventory = Bukkit.createInventory(h, 36, title(c));
      this.render(h);
      p.openInventory(h.inventory);
   }

   private static int pages(Holder h) {
      return Math.max(1, (h.list.size() + SLOTS.length - 1) / SLOTS.length);
   }

   private void render(Holder h) {
      Inventory inv = h.inventory;
      inv.clear();
      int pages = pages(h);
      int first = h.page * SLOTS.length;

      for(int i = 0; i < SLOTS.length && first + i < h.list.size(); ++i) {
         inv.setItem(SLOTS[i], this.entryItem(h.currency, (Storage.TopEntry)h.list.get(first + i), first + i + 1));
      }

      if (h.page > 0) {
         inv.setItem(30, navItem("&e&l« Página anterior", h.page, pages, "&e» Clique para voltar."));
      }

      if (h.page < pages - 1) {
         inv.setItem(32, navItem("&e&lPróxima página »", h.page + 2, pages, "&e» Clique para avançar."));
      }

   }

   private static ItemStack navItem(String name, int targetPage, int pages, String click) {
      ItemStack it = new ItemStack(Material.ARROW);
      ItemMeta meta = it.getItemMeta();
      if (meta != null) {
         meta.setDisplayName(color(name));
         List<String> lore = new ArrayList<>();
         lore.add(color(" &8• &7Página: &f" + targetPage + "&8/&f" + pages));
         lore.add("");
         lore.add(color(click));
         meta.setLore(lore);
         it.setItemMeta(meta);
      }

      return it;
   }

   private static String title(Currency c) {
      String t = color(c.getTopGuiTitle());
      if (t.length() > 32) {
         t = t.substring(0, 32);
         if (t.endsWith(String.valueOf('§'))) {
            t = t.substring(0, 31);
         }
      }

      return t;
   }

   private ItemStack entryItem(Currency c, Storage.TopEntry e, int pos) {
      ItemStack it = c.isTopGuiHeads() ? head() : null;
      if (it == null) {
         it = new ItemStack(Material.PAPER);
      }

      ItemMeta meta = it.getItemMeta();
      if (meta == null) {
         return it;
      } else {
         String[] ph = new String[]{"pos", String.valueOf(pos), "player", e.name, "amount", c.format(e.balance), "unit", c.unit(e.balance)};
         meta.setDisplayName(color(fill(c.getTopGuiName(), ph)));
         List<String> lore = new ArrayList<>();

         for(String line : c.getTopGuiLore()) {
            lore.add(color(fill(line, ph)));
         }

         meta.setLore(lore);
         if (meta instanceof SkullMeta) {
            this.applyOwner((SkullMeta)meta, e);
         }

         it.setItemMeta(meta);
         return it;
      }
   }

   private static ItemStack head() {
      Material m = Material.getMaterial("PLAYER_HEAD");
      if (m != null) {
         return new ItemStack(m);
      } else {
         m = Material.getMaterial("SKULL_ITEM");
         return m == null ? null : new ItemStack(m, 1, (short)3);
      }
   }

   private void applyOwner(SkullMeta meta, Storage.TopEntry e) {
      try {
         if (e.uuid != null) {
            try {
               OfflinePlayer off = Bukkit.getOfflinePlayer(e.uuid);
               SkullMeta.class.getMethod("setOwningPlayer", OfflinePlayer.class).invoke(meta, off);
               return;
            } catch (NoSuchMethodException var4) {
            }
         }

         if (e.name != null && !e.name.equals("?")) {
            meta.setOwner(e.name);
         }
      } catch (Exception ex) {
         this.logger.fine("Não foi possível definir a cabeça de " + e.name + ": " + ex.getMessage());
      }

   }

   private static String fill(String text, String[] placeholders) {
      for(int i = 0; i + 1 < placeholders.length; i += 2) {
         text = text.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
      }

      return text;
   }

   private static String color(String s) {
      return ChatColor.translateAlternateColorCodes('&', s);
   }

   @EventHandler
   public void onClick(InventoryClickEvent e) {
      if (e.getInventory().getHolder() instanceof Holder) {
         e.setCancelled(true);
         if (e.getClickedInventory() != null && e.getClickedInventory() == e.getInventory()) {
            Holder h = (Holder)e.getInventory().getHolder();
            int slot = e.getSlot();
            if (slot == 30 && h.page > 0) {
               --h.page;
               this.render(h);
            } else if (slot == 32 && h.page < pages(h) - 1) {
               ++h.page;
               this.render(h);
            }

         }
      }
   }

   @EventHandler
   public void onDrag(InventoryDragEvent e) {
      if (e.getInventory().getHolder() instanceof Holder) {
         e.setCancelled(true);
      }

   }

   private static final class Holder implements InventoryHolder {
      Inventory inventory;
      Currency currency;
      List<Storage.TopEntry> list;
      int page;

      private Holder() {
      }

      public Inventory getInventory() {
         return this.inventory;
      }
   }
}
