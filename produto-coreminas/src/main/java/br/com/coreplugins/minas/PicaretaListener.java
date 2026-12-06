package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Só registrado no modo MINA: carrega/salva o perfil, abre o menu e protege a picareta de ser movida ou perdida. */
final class PicaretaListener implements Listener {

    private final MinasProduct plugin;
    private final Set<UUID> repor = ConcurrentHashMap.newKeySet();

    PicaretaListener(MinasProduct plugin) {
        this.plugin = plugin;
    }

    private boolean ehPicareta(ItemStack item) {
        return plugin.picaretas().ehPicareta(item);
    }

    @EventHandler
    public void entrar(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // Sobra de uma sessão anterior (queda do servidor): a picareta só vem pelo /mina ir.
        plugin.picaretas().remover(p);
        if (plugin.picaretas().ativo()) {
            plugin.picaretas().carregar(p, null);
        }
    }

    @EventHandler
    public void sair(PlayerQuitEvent e) {
        repor.remove(e.getPlayer().getUniqueId());
        plugin.picaretas().sair(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void usar(PlayerInteractEvent e) {
        Action acao = e.getAction();
        if (acao != Action.RIGHT_CLICK_AIR && acao != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!plugin.picaretas().ativo() || !ehPicareta(e.getItem())) {
            return;
        }
        e.setCancelled(true);
        plugin.menuPicareta().abrir(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void largar(PlayerDropItemEvent e) {
        if (ehPicareta(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
        }
    }

    /** A picareta não sai do inventário do jogador (baú, hopper, etc.). */
    @EventHandler(priority = EventPriority.HIGH)
    public void clicar(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player)) {
            return;
        }
        InventoryType tipo = e.getInventory().getType();
        if (tipo == InventoryType.CRAFTING || tipo == InventoryType.PLAYER) {
            return;
        }
        Player p = (Player) e.getWhoClicked();
        boolean mexe = ehPicareta(e.getCurrentItem()) || ehPicareta(e.getCursor());
        if (!mexe && e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) {
            mexe = ehPicareta(p.getInventory().getItem(e.getHotbarButton()));
        }
        if (mexe) {
            e.setCancelled(true);
        }
    }

    /** Morrer não perde a picareta nem a deixa no chão: ela volta ao renascer. */
    @EventHandler(priority = EventPriority.HIGH)
    public void morrer(PlayerDeathEvent e) {
        Iterator<ItemStack> it = e.getDrops().iterator();
        boolean tinha = false;
        while (it.hasNext()) {
            if (ehPicareta(it.next())) {
                it.remove();
                tinha = true;
            }
        }
        if (tinha || plugin.picaretas().perfil(e.getEntity()) != null) {
            repor.add(e.getEntity().getUniqueId());
        }
    }

    @EventHandler
    public void renascer(PlayerRespawnEvent e) {
        final Player p = e.getPlayer();
        if (!repor.remove(p.getUniqueId())) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin.getLoader(), new Runnable() {
            @Override
            public void run() {
                if (p.isOnline() && plugin.minas().na(p.getLocation()) != null) {
                    plugin.picaretas().entregar(p);
                }
            }
        }, 2L);
    }
}
