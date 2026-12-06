package br.com.coreplugins.minas;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Machado de seleção (estilo WorldEdit): botão esquerdo num bloco define a pos1 e o direito a pos2 da
 * mina a que o machado pertence. O machado vem do menu da mina e carrega o nome dela numa marca invisível.
 *
 * <p>A marca invisível (códigos de cor na descrição) se perde nas versões novas do servidor, que reescrevem a
 * descrição do item. Por isso, ao clicar em "Região (machado)" no menu a mina fica <b>armada</b> para o admin:
 * enquanto estiver armada, qualquer machado do material configurado
 * define a pos1/pos2 dela. Só registrado no modo MINA.</p>
 */
final class MachadoListener implements Listener {

    private static final String PREFIXO = "machado;";

    private final MinasProduct plugin;
    /** Admin -> mina que ele está editando (definida ao pedir o machado no menu). */
    private final Map<UUID, String> armadas = new ConcurrentHashMap<UUID, String>();

    MachadoListener(MinasProduct plugin) {
        this.plugin = plugin;
    }

    /** Liga a seleção de região deste admin à mina (vale até ele pedir outra mina ou sair do servidor). */
    void armar(Player p, String mina) {
        armadas.put(p.getUniqueId(), mina);
    }

    /** Material do machado (config.yml, machado.material; padrão machado de ouro). */
    static Material tipo(MinasProduct plugin) {
        Compat.MatData md = Compat.parse(plugin.getConfig().getString("machado.material", "GOLDEN_AXE"));
        if (md != null && md.material != Material.AIR) {
            return md.material;
        }
        return Compat.material("GOLDEN_AXE", "GOLD_AXE");
    }

    private boolean ehMachado(ItemStack item) {
        return item != null && item.getType() == tipo(plugin);
    }

    /** Mina a que o machado na mão pertence: pela marca do item ou, se ela se perdeu, pela mina armada. */
    private String minaDe(Player p, ItemStack item) {
        String marcada = minaDo(item);
        if (marcada != null) {
            return marcada;
        }
        if (ehMachado(item)) {
            return armadas.get(p.getUniqueId());
        }
        return null;
    }

    /** Cria o machado ligado a esta mina. */
    ItemStack criar(Mina m) {
        Mensagens ms = plugin.menus();
        ItemStack item = new ItemStack(tipo(plugin));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ms.texto("machado.nome"));
            meta.setLore(ms.lista("machado.lore", "{mina}", m.nome));
            item.setItemMeta(meta);
        }
        return Marca.gravar(item, PREFIXO + m.nome);
    }

    /** Nome da mina a que o machado pertence, ou null se o item não é um machado do coreMinas. */
    static String minaDo(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return null;
        }
        String dado = Marca.ler(item);
        if (dado == null || !dado.startsWith(PREFIXO)) {
            return null;
        }
        return dado.substring(PREFIXO.length());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void usar(PlayerInteractEvent e) {
        Action acao = e.getAction();
        if (acao != Action.LEFT_CLICK_BLOCK && acao != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player p = e.getPlayer();
        String nome = minaDe(p, e.getItem());
        if (nome == null || e.getClickedBlock() == null) {
            if (nome == null && ehMachado(e.getItem()) && p.hasPermission("coreminas.admin")
                    && plugin.getConfig().getBoolean("debug-mode", false)) {
                plugin.getLogger().info("[machado] " + p.getName() + " clicou com o machado, mas não há mina armada. "
                        + "Peça o machado de novo no menu da mina ou use /minaadmin pos1 <mina>.");
            }
            return;
        }
        e.setCancelled(true);
        definir(p, nome, acao == Action.LEFT_CLICK_BLOCK, e.getClickedBlock().getLocation());
    }

    /** Mina que este admin está editando (armada pelo menu), ou null. */
    String armada(Player p) {
        return armadas.get(p.getUniqueId());
    }

    /**
     * Grava pos1 (primeira) ou pos2 da mina em {@code l} e avisa o admin. Usado pelo machado e pelos comandos
     * {@code /minaadmin pos1|pos2}. Devolve true se gravou.
     */
    boolean definir(Player p, String nome, boolean primeira, Location l) {
        Mensagens ms = plugin.mensagens();
        if (!p.hasPermission("coreminas.admin")) {
            ms.enviar(p, "sem-permissao");
            return false;
        }
        Mina m = plugin.minas().get(nome);
        if (m == null) {
            ms.enviar(p, "mina-nao-existe", "{mina}", nome);
            return false;
        }
        if (m.resetando) {
            ms.enviar(p, "mina-resetando", "{mina}", m.nome);
            return false;
        }
        String mundo = l.getWorld().getName();
        int[] outra = primeira ? m.pos2 : m.pos1;
        if (outra != null && m.mundo != null && !m.mundo.equals(mundo)) {
            ms.enviar(p, "mundo-diferente");
            return false;
        }
        int[] pos = {l.getBlockX(), l.getBlockY(), l.getBlockZ()};
        m.mundo = mundo;
        if (primeira) {
            m.pos1 = pos;
        } else {
            m.pos2 = pos;
        }
        if (!plugin.minas().tentarSalvar(m)) {
            ms.enviar(p, "erro-salvar");
            return false;
        }
        ms.enviar(p, "posicao-definida", "{pos}", primeira ? "pos1" : "pos2", "{mina}", m.nome,
                "{coord}", Mina.posTexto(pos));
        if (m.pos1 != null && m.pos2 != null) {
            ms.enviar(p, "selecao-volume", "{volume}", String.valueOf(m.volume()),
                    "{x}", String.valueOf(m.maxX() - m.minX() + 1),
                    "{y}", String.valueOf(m.maxY() - m.minY() + 1),
                    "{z}", String.valueOf(m.maxZ() - m.minZ() + 1));
        }
        return true;
    }

    /** O machado nunca quebra bloco (LOW: roda antes da mineração, que ignora eventos cancelados). */
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.LOW)
    public void quebrar(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.hasPermission("coreminas.admin") && minaDe(p, p.getItemInHand()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void sair(PlayerQuitEvent e) {
        armadas.remove(e.getPlayer().getUniqueId());
    }
}
