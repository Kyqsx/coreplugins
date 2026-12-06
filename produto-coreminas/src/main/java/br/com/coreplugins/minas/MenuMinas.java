package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Menu de minas (igual no spawn e na mina). O menu é reconhecido pelo InventoryHolder:
 * evitamos InventoryEvent#getView porque ele mudou de classe para interface na 1.21
 * e quebraria em runtime um jar compilado contra API antiga.
 */
final class MenuMinas implements Listener {

    static final class Holder implements InventoryHolder {
        final Map<Integer, String> slots = new HashMap<Integer, String>();
        Inventory inventario;

        @Override
        public Inventory getInventory() {
            return inventario;
        }
    }

    private final MinasProduct plugin;

    MenuMinas(MinasProduct plugin) {
        this.plugin = plugin;
    }

    void abrir(Player p) {
        List<Catalogo.Entrada> lista = plugin.catalogo().lista();
        int linhas = Math.min(6, Math.max(1, plugin.menus().inteiro("menu.linhas", 3)));
        int precisa = (int) Math.ceil(lista.size() / 9.0);
        if (precisa > linhas) {
            linhas = Math.min(6, precisa);
        }
        String titulo = plugin.menus().texto("menu.titulo");
        if (titulo.length() > 32) { // limite do título nas versões antigas
            titulo = titulo.substring(0, 32);
        }
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, linhas * 9, titulo);
        holder.inventario = inv;

        int slot = 0;
        for (Catalogo.Entrada e : lista) {
            if (slot >= linhas * 9) {
                break;
            }
            inv.setItem(slot, item(e));
            holder.slots.put(slot, e.nome);
            slot++;
        }
        p.openInventory(inv);
    }

    private ItemStack item(Catalogo.Entrada e) {
        Compat.MatData md = Compat.parse(e.icone);
        Material material = md == null ? Material.STONE : md.material;
        ItemStack item = Compat.item(material, e.iconeData);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Compat.cor(e.display == null || e.display.isEmpty() ? e.nome : e.display));
            meta.setLore(lore(e));
            item.setItemMeta(meta);
        }
        return item;
    }

    private List<String> lore(Catalogo.Entrada e) {
        Mensagens ms = plugin.menus();
        String status;
        if (!plugin.catalogo().online(e)) {
            status = ms.texto("menu.status-offline");
        } else if (e.manutencao) {
            status = ms.texto("menu.status-manutencao");
        } else {
            status = ms.texto("menu.status-online");
        }
        long reset = Math.max(0L, (e.proximoReset - System.currentTimeMillis()) / 1000L);
        return ms.lista("menu.lore",
                "{status}", status,
                "{jogadores}", String.valueOf(e.jogadores),
                "{pct}", String.format(Locale.ROOT, "%.1f", e.pct),
                "{reset}", Compat.tempo(reset),
                "{mina}", e.nome);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void clicar(InventoryClickEvent e) {
        Inventory inv = e.getInventory();
        if (inv == null || !(inv.getHolder() instanceof Holder)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player)) {
            return;
        }
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= inv.getSize()) {
            return;
        }
        Holder holder = (Holder) inv.getHolder();
        String mina = holder.slots.get(slot);
        if (mina == null) {
            return;
        }
        Player p = (Player) e.getWhoClicked();
        p.closeInventory();
        plugin.catalogo().ir(p, mina);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void arrastar(InventoryDragEvent e) {
        Inventory inv = e.getInventory();
        if (inv != null && inv.getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }
}
