package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Menu de evolução da picareta (botão direito na picareta). Reconhecido pelo InventoryHolder, como os
 * outros menus. Esquerdo = +1, direito = +10, shift ou Q = o máximo que der.
 */
final class MenuPicareta implements Listener {

    static final class Holder implements InventoryHolder {
        final Map<Integer, String> encantos = new HashMap<Integer, String>();
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private static final String MARCA_DESC = "@@DESC@@";

    private final MinasProduct plugin;

    MenuPicareta(MinasProduct plugin) {
        this.plugin = plugin;
    }

    void abrir(final Player p) {
        final Picaretas pic = plugin.picaretas();
        Picaretas.Perfil pf = pic.perfil(p);
        if (pf == null) {
            pic.carregar(p, novo -> abrir(p));
            return;
        }
        Mensagens cfg = pic.cfg();
        int linhas = Math.max(3, Math.min(6, cfg.inteiro("menu.linhas", 5)));
        String titulo = cfg.texto("menu.titulo");
        if (titulo.length() > 32) { // limite do título nas versões antigas
            titulo = titulo.substring(0, 32);
        }
        Holder h = new Holder();
        h.inv = Bukkit.createInventory(h, linhas * 9, titulo);

        // perfil
        int slotPerfil = cfg.inteiro("menu.perfil.slot", linhas * 9 - 5);
        Compat.MatData mp = Compat.parse(cfg.bruto("menu.perfil.material", "PAPER"));
        ItemStack perfil = Compat.item(mp == null ? Material.PAPER : mp.material, 0);
        ItemMeta pm = perfil.getItemMeta();
        if (pm != null) {
            String[] v = pic.valores(pf);
            String[] com = new String[v.length + 2];
            System.arraycopy(v, 0, com, 0, v.length);
            com[v.length] = "{jogador}";
            com[v.length + 1] = p.getName();
            pm.setDisplayName(cfg.texto("menu.perfil.nome", com));
            pm.setLore(cfg.lista("menu.perfil.lore", com));
            perfil.setItemMeta(pm);
        }
        if (slotPerfil >= 0 && slotPerfil < h.inv.getSize()) {
            h.inv.setItem(slotPerfil, perfil);
        }

        // encantamentos
        int proximoLivre = 10;
        for (Picaretas.Enc e : pic.encantos().values()) {
            int slot = cfg.inteiro("menu.slots." + e.chave, -1);
            if (slot < 0 || slot >= h.inv.getSize() || h.inv.getItem(slot) != null) {
                while (proximoLivre < h.inv.getSize() && h.inv.getItem(proximoLivre) != null) {
                    proximoLivre++;
                }
                slot = proximoLivre;
            }
            if (slot >= h.inv.getSize()) {
                break;
            }
            h.inv.setItem(slot, itemDe(p, pic, cfg, e, pf));
            h.encantos.put(slot, e.chave);
        }
        p.openInventory(h.inv);
    }

    private ItemStack itemDe(Player p, Picaretas pic, Mensagens cfg, Picaretas.Enc e, Picaretas.Perfil pf) {
        Compat.MatData md = Compat.parse(e.icone);
        ItemStack item = Compat.item(md == null ? Material.DIAMOND_PICKAXE : md.material, 0);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        int atual = pf.nivelDe(e.chave);
        boolean noMaximo = !e.infinito() && atual >= e.maximo;
        double saldo = pic.saldo(p, pf, e);
        boolean pode = !noMaximo && pf.nivel >= e.nivelPicareta && saldo >= e.custo(atual + 1);
        List<String> status = new ArrayList<String>();
        if (noMaximo) {
            status.add(cfg.texto("menu.status.maximo"));
        } else if (pode) {
            status.addAll(cfg.lista("menu.status.pode"));
        } else {
            status.add(cfg.texto("menu.status.nao-pode"));
        }
        meta.setDisplayName(cfg.texto("menu.item.nome", "{nome}", e.nome));
        List<String> lore = new ArrayList<String>();
        for (String linha : cfg.lista("menu.item.lore",
                "{descricao}", MARCA_DESC,
                "{atual}", String.valueOf(atual),
                "{maximo}", e.infinito() ? "∞" : String.valueOf(e.maximo),
                "{custo}", Compat.numero(e.custo(atual + 1)),
                "{nivel_necessario}", String.valueOf(e.nivelPicareta),
                "{blocos}", Compat.numero(pf.blocos),
                "{moeda}", pic.unidade(e),
                "{saldo}", Compat.numero(Math.max(0D, saldo)),
                "{status}", "@@STATUS@@")) {
            if (linha.equals(MARCA_DESC)) {
                lore.addAll(e.descricao);
            } else if (linha.equals("@@STATUS@@")) {
                lore.addAll(status);
            } else {
                lore.add(linha);
            }
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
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
        String chave = ((Holder) inv.getHolder()).encantos.get(slot);
        if (chave == null) {
            return;
        }
        Player p = (Player) e.getWhoClicked();
        Picaretas pic = plugin.picaretas();
        Picaretas.Perfil pf = pic.perfil(p);
        if (pf == null) {
            pic.cfg().enviar(p, "mensagens.nao-carregou");
            return;
        }
        ClickType tipo = e.getClick();
        int quantidade;
        if (tipo == ClickType.SHIFT_LEFT || tipo == ClickType.SHIFT_RIGHT || tipo == ClickType.DROP) {
            quantidade = -1;
        } else if (tipo == ClickType.RIGHT) {
            quantidade = 10;
        } else if (tipo == ClickType.LEFT) {
            quantidade = 1;
        } else {
            return;
        }
        pic.comprar(p, pf, chave, quantidade);
        abrir(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void arrastar(InventoryDragEvent e) {
        Inventory inv = e.getInventory();
        if (inv != null && inv.getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }
}
