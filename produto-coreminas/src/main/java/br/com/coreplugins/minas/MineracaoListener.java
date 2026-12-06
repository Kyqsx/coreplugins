package br.com.coreplugins.minas;

import br.com.coreplugins.minas.economia.EconomiaManager;
import br.com.coreplugins.minas.economia.Provedor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Só registrado no modo MINA: quebra de blocos na mina e chegada de jogadores vindos do spawn. */
final class MineracaoListener implements Listener {

    private final MinasProduct plugin;

    MineracaoListener(MinasProduct plugin) {
        this.plugin = plugin;
    }

    private boolean construtor(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("coreminas.bypass");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void quebrar(BlockBreakEvent e) {
        Block bloco = e.getBlock();
        Mina mina = plugin.minas().na(bloco.getLocation());
        if (mina == null) {
            return;
        }
        Player p = e.getPlayer();
        if (construtor(p)) {
            return;
        }
        e.setCancelled(true);
        if (mina.manutencao && !p.hasPermission("coreminas.bypass")) {
            plugin.mensagens().enviar(p, "mina-manutencao", "{mina}", mina.nome);
            return;
        }
        if (mina.resetando) {
            return;
        }
        if (bloco.getType() == Material.AIR) {
            return;
        }

        Picaretas pic = plugin.picaretas();
        Picaretas.Perfil perfil = pic.emUso(p);
        double mult = perfil == null ? 1D : pic.multiplicador(perfil);
        Lote lote = new Lote(plugin.economias(), mina);

        int quebrados = quebrarUm(p, mina, bloco, mult, lote) ? 1 : 0;
        if (perfil != null) {
            for (Block alvo : pic.alvos(p, perfil, mina, bloco)) {
                if (quebrarUm(p, mina, alvo, mult, lote)) {
                    quebrados++;
                }
            }
            restaurarDurabilidade(p);
            pic.registrar(p, perfil, quebrados);
        }
        pagar(p, lote);

        if (mina.pct() >= mina.porcentagemReset) {
            plugin.minas().resetar(mina);
        }
    }

    /**
     * Ganhos de uma quebra (o bloco e os extras dos encantamentos), somados por economia: cada economia recebe
     * um único pagamento no fim. Cada bloco paga na moeda da mina e também em todas as economias extras dele.
     */
    private static final class Lote {
        final EconomiaManager economias;
        final boolean vendendo;
        final Provedor principal;
        final Map<String, Provedor> cache = new HashMap<String, Provedor>();
        final Map<Provedor, double[]> totais = new LinkedHashMap<Provedor, double[]>();
        final List<ItemStack> vendidos = new ArrayList<ItemStack>();
        double mult = 1D;

        Lote(EconomiaManager economias, Mina mina) {
            this.economias = economias;
            this.vendendo = mina.vendaAutomatica;
            this.principal = vendendo ? usavel(economias.get(mina.moeda)) : null;
        }

        private static Provedor usavel(Provedor p) {
            return p != null && p.disponivel() ? p : null;
        }

        Provedor extra(String id) {
            if (!cache.containsKey(id)) {
                cache.put(id, usavel(economias.get(id)));
            }
            return cache.get(id);
        }

        void somar(Provedor p, double valor) {
            double[] t = totais.get(p);
            if (t == null) {
                t = new double[1];
                totais.put(p, t);
            }
            t[0] += valor;
        }
    }

    /** Paga o total de cada economia; se nenhuma aceitar, os drops dos blocos "vendidos" caem no inventário. */
    private void pagar(Player p, Lote lote) {
        if (lote.totais.isEmpty()) {
            return;
        }
        boolean algum = false;
        for (Map.Entry<Provedor, double[]> t : lote.totais.entrySet()) {
            if (t.getValue()[0] > 0D && plugin.economias().pagar(p, t.getKey(), t.getValue()[0])) {
                algum = true;
            }
        }
        if (!algum) {
            entregar(p, lote.vendidos, lote.mult);
        }
    }

    @SuppressWarnings("deprecation")
    private void restaurarDurabilidade(Player p) {
        ItemStack mao = p.getItemInHand();
        if (mao != null) {
            mao.setDurability((short) 0);
        }
    }

    /** Quebra um bloco da mina: soma o pagamento ao lote (ou entrega os drops com o multiplicador), sorteia recompensas e conta. */
    private boolean quebrarUm(Player p, Mina mina, Block bloco, double mult, Lote lote) {
        Material tipo = bloco.getType();
        if (tipo == Material.AIR) {
            return false;
        }
        Mina.Bloco definicao = mina.blocoDe(tipo, Compat.dataDe(bloco));
        Collection<ItemStack> drops = bloco.getDrops();
        bloco.setType(Material.AIR);

        boolean vendido = false;
        if (lote.vendendo && definicao != null) {
            if (lote.principal != null && definicao.preco > 0D) {
                lote.somar(lote.principal, definicao.preco * mult);
                vendido = true;
            }
            for (Map.Entry<String, Double> x : definicao.extras.entrySet()) {
                Provedor pv = lote.extra(x.getKey());
                if (pv != null && x.getValue() > 0D) {
                    lote.somar(pv, x.getValue() * mult);
                    vendido = true;
                }
            }
        }
        if (vendido) {
            lote.vendidos.addAll(drops);
            lote.mult = mult;
        } else {
            entregar(p, drops, mult);
        }

        plugin.recompensas().rolar(p, mina);
        mina.quebrados++;
        return true;
    }

    private void entregar(Player p, Collection<ItemStack> drops, double mult) {
        if (drops == null || drops.isEmpty()) {
            return;
        }
        List<ItemStack> lista = new ArrayList<ItemStack>();
        for (ItemStack item : drops) {
            if (item == null) {
                continue;
            }
            ItemStack copia = item.clone();
            if (mult > 1D) {
                double q = copia.getAmount() * mult;
                int inteiro = (int) Math.floor(q);
                if (ThreadLocalRandom.current().nextDouble() < q - inteiro) {
                    inteiro++;
                }
                copia.setAmount(Math.max(1, inteiro));
            }
            lista.add(copia);
        }
        Map<Integer, ItemStack> sobra = p.getInventory().addItem(lista.toArray(new ItemStack[0]));
        for (ItemStack item : sobra.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), item);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void colocar(BlockPlaceEvent e) {
        if (plugin.minas().na(e.getBlock().getLocation()) != null && !construtor(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void entrar(PlayerJoinEvent e) {
        final Player p = e.getPlayer();
        long atraso = Math.max(1, plugin.getConfig().getInt("teleporte.atraso-ticks", 10));
        Bukkit.getScheduler().runTaskLater(plugin.getLoader(), new Runnable() {
            @Override
            public void run() {
                plugin.catalogo().consumirPendente(p);
            }
        }, atraso);
    }
}
