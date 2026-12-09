package br.com.coreplugins.plots;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.ItemStack;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

/** Proteção dos terrenos e mensagens ao entrar/sair. Só age no mundo do corePlots. */
public final class PlotListener implements Listener {
    private static final Pattern ITEM_BLOCKER = Pattern.compile(
        "BUCKET|SPAWN_EGG|BOAT|MINECART|ARMOR_STAND|PAINTING|ITEM_FRAME|FLINT_AND_STEEL|FIRE_CHARGE|BONE_MEAL|END_CRYSTAL|_HOE|_AXE|_SHOVEL");

    private final CorePlots pl;
    private final Map<UUID, Long> lastWarn = new HashMap<UUID, Long>();

    public PlotListener(CorePlots pl) { this.pl = pl; }

    private PlotActions act() { return pl.actions(); }
    private PlotGrid grid() { return pl.grid(); }
    private PlotManager mgr() { return pl.plots(); }

    private boolean mine(Location l) { return l != null && l.getWorld() != null && l.getWorld().equals(pl.world()); }
    private boolean mine(Block b) { return b.getWorld().equals(pl.world()); }

    private PlotId id(Block b) { return mgr().idAt(b.getX(), b.getZ()); }

    private void deny(Player p, String key) {
        long now = System.currentTimeMillis();
        Long last = lastWarn.get(p.getUniqueId());
        if (last != null && now - last < 1500) return;
        lastWarn.put(p.getUniqueId(), now);
        pl.msg().send(p, key);
    }

    // --------------------------------------------------------------- construir

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!mine(e.getBlock())) return;
        if (!act().canBuild(e.getPlayer(), e.getBlock().getX(), e.getBlock().getZ())) {
            e.setCancelled(true);
            deny(e.getPlayer(), "sem-construir");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!mine(e.getBlock())) return;
        if (!act().canBuild(e.getPlayer(), e.getBlock().getX(), e.getBlock().getZ())) {
            e.setCancelled(true);
            deny(e.getPlayer(), "sem-construir");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (!mine(e.getBlock())) return;
        if (!act().canBuild(e.getPlayer(), e.getBlock().getX(), e.getBlock().getZ())) {
            e.setCancelled(true);
            deny(e.getPlayer(), "sem-construir");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (!mine(e.getBlock())) return;
        if (!act().canBuild(e.getPlayer(), e.getBlock().getX(), e.getBlock().getZ())) {
            e.setCancelled(true);
            deny(e.getPlayer(), "sem-construir");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (e.getPlayer() == null || !mine(e.getEntity().getLocation())) return;
        Location l = e.getBlock().getLocation();
        if (!act().canBuild(e.getPlayer(), l.getBlockX(), l.getBlockZ())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        if (!mine(e.getEntity().getLocation())) return;
        Player p = shooter(e.getRemover());
        Location l = e.getEntity().getLocation();
        if (p == null) {
            e.setCancelled(true);
        } else if (!act().canBuild(p, l.getBlockX(), l.getBlockZ())) {
            e.setCancelled(true);
        }
    }

    private Player shooter(Entity damager) {
        if (damager instanceof Player) return (Player) damager;
        if (damager instanceof Projectile && ((Projectile) damager).getShooter() instanceof Player) {
            return (Player) ((Projectile) damager).getShooter();
        }
        return null;
    }

    // --------------------------------------------------------------- usar

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || !mine(b)) return;
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_BLOCK && a != Action.LEFT_CLICK_BLOCK && a != Action.PHYSICAL) return;
        Player p = e.getPlayer();
        if (act().canUse(p, b.getX(), b.getZ())) return;
        e.setUseInteractedBlock(Event.Result.DENY);
        ItemStack it = e.getItem();
        if (it != null && (it.getType().isBlock() || ITEM_BLOCKER.matcher(it.getType().name()).find())) {
            e.setUseItemInHand(Event.Result.DENY);
        }
        if (a != Action.PHYSICAL) deny(p, "sem-usar");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Location l = e.getRightClicked().getLocation();
        if (!mine(l)) return;
        if (!act().canUse(e.getPlayer(), l.getBlockX(), l.getBlockZ())) {
            e.setCancelled(true);
            deny(e.getPlayer(), "sem-usar");
        }
    }

    // --------------------------------------------------------------- dano / pvp

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Location l = e.getEntity().getLocation();
        if (!mine(l)) return;
        Player attacker = shooter(e.getDamager());
        if (attacker == null) return;
        if (e.getEntity() instanceof Player) {
            PlotId id = mgr().idAt(l.getBlockX(), l.getBlockZ());
            if (!mgr().flag(id, "pvp") && !act().bypass(attacker)) {
                e.setCancelled(true);
                deny(attacker, "pvp-desligado");
            }
        } else if (!(e.getEntity() instanceof Monster) && !act().canBuild(attacker, l.getBlockX(), l.getBlockZ())) {
            e.setCancelled(true);
        }
    }

    // --------------------------------------------------------------- explosões, fogo, fluidos

    private boolean flagAt(Block b, String flag) {
        Boolean forced = mgr().worldFlag(flag); // regra forçada pelo admin vale também em ruas e terrenos sem dono
        if (forced != null) return forced;
        PlotId id = id(b);
        return id != null && mgr().get(id) != null && mgr().flag(id, flag);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (!mine(e.getLocation())) return;
        Iterator<Block> it = e.blockList().iterator();
        while (it.hasNext()) if (!flagAt(it.next(), "explosoes")) it.remove();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (!mine(e.getBlock())) return;
        Iterator<Block> it = e.blockList().iterator();
        while (it.hasNext()) if (!flagAt(it.next(), "explosoes")) it.remove();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (mine(e.getBlock()) && !flagAt(e.getBlock(), "fogo")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (!mine(e.getBlock())) return;
        Player p = e.getPlayer();
        if (p != null) {
            if (!act().canBuild(p, e.getBlock().getX(), e.getBlock().getZ())) e.setCancelled(true);
        } else if (!flagAt(e.getBlock(), "fogo")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        if (mine(e.getBlock()) && e.getSource().getType() == Material.FIRE && !flagAt(e.getBlock(), "fogo")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (!mine(e.getBlock())) return;
        if (!Objects.equals(id(e.getBlock()), id(e.getToBlock()))) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (!mine(e.getBlock())) return;
        PlotId home = id(e.getBlock());
        BlockFace dir = e.getDirection();
        if (!Objects.equals(home, id(e.getBlock().getRelative(dir)))) {
            e.setCancelled(true);
            return;
        }
        for (Block b : e.getBlocks()) {
            if (!Objects.equals(home, id(b)) || !Objects.equals(home, id(b.getRelative(dir)))) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (!mine(e.getBlock())) return;
        PlotId home = id(e.getBlock());
        for (Block b : e.getBlocks()) {
            if (!Objects.equals(home, id(b))) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent e) {
        if (!mine(e.getLocation())) return;
        PlotId home = mgr().idAt(e.getLocation().getBlockX(), e.getLocation().getBlockZ());
        if (!mgr().flag(home, "crescimento")) {
            e.setCancelled(true);
            return;
        }
        List<BlockState> blocks = e.getBlocks();
        for (BlockState s : blocks) {
            if (!Objects.equals(home, mgr().idAt(s.getX(), s.getZ()))) {
                e.setCancelled(true);
                return;
            }
        }
    }

    // --------------------------------------------------------------- regras extras (flags)

    private boolean on(Block b, String flag) { return mgr().flag(id(b), flag); }
    private boolean on(Location l, String flag) { return mgr().flag(mgr().idAt(l.getBlockX(), l.getBlockZ()), flag); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRedstone(BlockRedstoneEvent e) {
        if (mine(e.getBlock()) && !on(e.getBlock(), "redstone")) e.setNewCurrent(e.getOldCurrent());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockGrow(BlockGrowEvent e) {
        if (mine(e.getBlock()) && !on(e.getBlock(), "crescimento")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLeaves(LeavesDecayEvent e) {
        if (mine(e.getBlock()) && !on(e.getBlock(), "folhas")) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFade(BlockFadeEvent e) {
        if (!mine(e.getBlock())) return;
        String t = e.getBlock().getType().name();
        if ((t.contains("ICE") || t.contains("SNOW")) && !on(e.getBlock(), "derretimento")) e.setCancelled(true);
    }

    /** Mobs mudando blocos (enderman pegando bloco, zumbi quebrando porta...) e pisoteio de plantação por mobs. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobChange(EntityChangeBlockEvent e) {
        if (!mine(e.getBlock())) return;
        Entity en = e.getEntity();
        if (en instanceof Player || en instanceof org.bukkit.entity.FallingBlock) return;
        String flag = e.getBlock().getType() == Material.FARMLAND ? "pisoteio" : "mob-grief";
        if (!on(e.getBlock(), flag)) e.setCancelled(true);
    }

    /** Jogador pisando na plantação (a terra volta a ser terra). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTrample(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (e.getAction() == Action.PHYSICAL && b != null && b.getType() == Material.FARMLAND
            && mine(b) && !on(b, "pisoteio")) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Player p = (Player) e.getEntity();
        if (mine(p.getLocation()) && e.getFoodLevel() < p.getFoodLevel() && !on(p.getLocation(), "fome")) e.setCancelled(true);
    }

    /** Dano geral nos jogadores (queda, fogo, mobs...). O vazio sempre mata, para ninguém ficar preso. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAnyDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID || e.getCause() == EntityDamageEvent.DamageCause.SUICIDE) return;
        Location l = e.getEntity().getLocation();
        if (mine(l) && !on(l, "dano")) e.setCancelled(true);
    }

    // --------------------------------------------------------------- spawns

    /**
     * Spawns que NÃO são de gerador: natural, geração de chunk, invasões, reforços etc. Nos mundos de terrenos eles ficam
     * bloqueados em todo o mundo (config: mobs-naturais = false).
     * Geradores (SPAWNER, ou CUSTOM dos plugins como o coreSpawners), ovos, comandos e criação por jogador não entram aqui.
     */
    private static final java.util.Set<String> NATURAL_SPAWNS = new java.util.HashSet<String>(java.util.Arrays.asList(
        "NATURAL", "CHUNK_GEN", "VILLAGE_INVASION", "VILLAGE_DEFENSE", "PATROL", "RAID", "REINFORCEMENTS",
        "JOCKEY", "MOUNT", "TRAP", "LIGHTNING", "DROWNED", "SILVERFISH_BLOCK", "OCELOT_BABY"));

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        Location l = e.getLocation();
        if (l.getWorld() == null || !pl.isPlotWorld(l.getWorld())) return;
        if (!NATURAL_SPAWNS.contains(e.getSpawnReason().name())) return;
        // regra do mundo, igual para todos os terrenos e ruas (config: mobs-naturais)
        if (!pl.getConfig().getBoolean("mobs-naturais", false)) e.setCancelled(true);
    }

    // --------------------------------------------------------------- entrar / sair

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null || (from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ())) return;
        if (!mine(to)) return;
        PlotId a = mgr().idAt(from.getBlockX(), from.getBlockZ());
        PlotId b = mgr().idAt(to.getBlockX(), to.getBlockZ());
        if (Objects.equals(a, b)) return;
        Player p = e.getPlayer();
        Plot plot = b == null ? null : mgr().get(b);
        if (plot != null && !act().canEnter(p, plot)) {
            e.setTo(from);
            deny(p, "entrada-negada");
            return;
        }
        boolean bar = pl.getConfig().getBoolean("visual.mensagem-ao-entrar", true);
        boolean title = pl.getConfig().getBoolean("visual.titulo-ao-entrar", true);
        if (!bar && !title) return;
        // a rua só aparece (action bar e título) se visual.mostrar-rua estiver ligado
        if (b == null && !pl.getConfig().getBoolean("visual.mostrar-rua", false)) return;
        String key = b == null ? "rua" : plot == null ? "livre" : "terreno";
        String[] kv = plot == null ? new String[] {"id", String.valueOf(b)}
            : new String[] {"id", String.valueOf(b), "dono", act().name(plot.owner())};
        if (bar) {
            String text = pl.msg().get("entrou-" + key, (Object[]) kv);
            if (!text.isEmpty()) p.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(text));
        }
        if (title) {
            String t = pl.msg().get("titulo-" + key, (Object[]) kv);
            String sub = pl.msg().get("subtitulo-" + key, (Object[]) kv);
            if (!t.isEmpty() || !sub.isEmpty()) {
                p.sendTitle(t, sub,
                    pl.getConfig().getInt("visual.titulo-entrada-ticks", 10),
                    pl.getConfig().getInt("visual.titulo-duracao-ticks", 40),
                    pl.getConfig().getInt("visual.titulo-saida-ticks", 10));
            }
        }
    }
}
