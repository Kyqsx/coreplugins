package br.com.coreplugins.minas;

import br.com.coreplugins.minas.economia.Provedor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * Picareta customizada (modo MINA): inquebrável, com nível, energia e encantamentos que o jogador evolui
 * pagando com "blocos" (1 bloco minerado = 1 bloco). O progresso fica no banco, por jogador, e a picareta é
 * entregue quando ele chega na mina pelo /mina ir. Configuração em picareta.yml.
 */
final class Picaretas {

    static final String EFICIENCIA = "Eficiencia";
    static final String FORTUNA = "Fortuna";
    static final String EXPLOSAO = "Explosao";
    static final String MULTIPLICADOR = "Multiplicador";
    static final String LASER = "Laser";
    static final String ESFERA = "Esfera";
    static final String DESTRUIDOR = "Destruidor";
    static final String NUCLEAR = "Nuclear";
    static final String FURADEIRA = "Furadeira";
    static final String LINEAR = "Linear";
    static final String X = "X";

    private static final String MARCA_ENC = "@@ENC@@";
    private static final String MARCA_DESC = "@@DESC@@";

    /** Definição de um encantamento (picareta.yml). */
    static final class Enc {
        String chave;
        String nome;
        String icone;
        List<String> descricao = new ArrayList<String>();
        int maximo;
        int nivelPicareta;
        double custoBase;
        double custoPorNivel;
        double chance;
        /** Moeda deste encantamento (vazio = a global, picareta.moeda). */
        String moeda = "";

        boolean infinito() {
            return maximo < 0;
        }

        long custo(int nivelAlvo) {
            return Math.max(1L, (long) (custoBase + (nivelAlvo - 1) * custoPorNivel));
        }
    }

    /** Dados da picareta de um jogador. */
    static final class Perfil {
        final UUID id;
        int nivel;
        long energia;
        long blocos;
        long quebrados;
        final Map<String, Integer> enc = new LinkedHashMap<String, Integer>();
        boolean sujo;
        int desdeAtualizacao;

        Perfil(UUID id) {
            this.id = id;
        }

        int nivelDe(String chave) {
            Integer n = enc.get(chave);
            return n == null ? 0 : n;
        }
    }

    private final MinasProduct plugin;
    private final Mensagens cfg;
    private final Map<UUID, Perfil> perfis = new ConcurrentHashMap<UUID, Perfil>();
    private final Map<String, Enc> encs = new LinkedHashMap<String, Enc>();

    Picaretas(MinasProduct plugin) {
        this.plugin = plugin;
        this.cfg = new Mensagens(plugin, "picareta.yml");
        lerEncantos();
    }

    /** Copia o picareta.yml padrão para a pasta do plugin se ainda não existe (para o admin poder editar). */
    static void copiarPadrao(MinasProduct plugin) {
        File destino = new File(plugin.getDataFolder(), "picareta.yml");
        if (destino.exists()) {
            return;
        }
        try (InputStream in = plugin.getResource("picareta.yml")) {
            if (in == null) {
                return;
            }
            File pai = destino.getParentFile();
            if (pai != null && !pai.exists()) {
                pai.mkdirs();
            }
            Files.copy(in, destino.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            plugin.getLogger().warning("Não foi possível criar o picareta.yml: " + e.getMessage());
        }
    }

    void recarregar() {
        cfg.carregar();
        lerEncantos();
    }

    Mensagens cfg() {
        return cfg;
    }

    boolean ativo() {
        return cfg.booleano("picareta.ativar", true);
    }

    private void lerEncantos() {
        encs.clear();
        for (String k : cfg.chaves("encantamentos")) {
            String base = "encantamentos." + k + ".";
            Enc e = new Enc();
            e.chave = k;
            e.nome = Compat.cor(cfg.bruto(base + "nome", k));
            e.icone = cfg.bruto(base + "icone", "DIAMOND_PICKAXE");
            e.descricao = cfg.lista(base + "descricao");
            e.maximo = cfg.inteiro(base + "maximo", 10);
            e.nivelPicareta = cfg.inteiro(base + "nivel-picareta", 0);
            e.custoBase = cfg.decimal(base + "custo-base", 100D);
            e.custoPorNivel = cfg.decimal(base + "custo-por-nivel", 50D);
            e.chance = cfg.decimal(base + "chance", 10D);
            e.moeda = cfg.bruto(base + "moeda", "").trim();
            encs.put(k, e);
        }
    }

    Map<String, Enc> encantos() {
        return encs;
    }

    // ------------------------------------------------------------------ banco

    Perfil perfil(Player p) {
        return perfis.get(p.getUniqueId());
    }

    /** Carrega o perfil (banco) se ainda não está na memória e chama {@code depois} na thread principal. */
    void carregar(final Player p, final Consumer<Perfil> depois) {
        Perfil existente = perfis.get(p.getUniqueId());
        if (existente != null) {
            if (depois != null) {
                depois.accept(existente);
            }
            return;
        }
        final UUID id = p.getUniqueId();
        final String sql = "SELECT nivel, energia, blocos, quebrados, encantos FROM "
                + plugin.banco().t("picaretas") + " WHERE uuid=?";
        plugin.banco().<Perfil>consultar(c -> {
            Perfil pf = new Perfil(id);
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        pf.nivel = rs.getInt(1);
                        pf.energia = rs.getLong(2);
                        pf.blocos = rs.getLong(3);
                        pf.quebrados = rs.getLong(4);
                        lerEncantosDoBanco(rs.getString(5), pf);
                    }
                }
            }
            return pf;
        }, pf -> {
            if (!p.isOnline()) {
                return;
            }
            Perfil antes = perfis.putIfAbsent(id, pf);
            if (depois != null) {
                depois.accept(antes != null ? antes : pf);
            }
        });
    }

    private static void lerEncantosDoBanco(String texto, Perfil pf) {
        if (texto == null || texto.isEmpty()) {
            return;
        }
        for (String par : texto.split(";")) {
            int i = par.indexOf(':');
            if (i <= 0) {
                continue;
            }
            try {
                int n = Integer.parseInt(par.substring(i + 1).trim());
                if (n > 0) {
                    pf.enc.put(par.substring(0, i).trim(), n);
                }
            } catch (NumberFormatException ignorado) {
                // linha estragada: ignora
            }
        }
    }

    void salvar(Perfil pf) {
        pf.sujo = false;
        final String id = pf.id.toString();
        final int nivel = pf.nivel;
        final long energia = pf.energia;
        final long blocos = pf.blocos;
        final long quebrados = pf.quebrados;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : pf.enc.entrySet()) {
            if (e.getValue() > 0) {
                if (sb.length() > 0) {
                    sb.append(';');
                }
                sb.append(e.getKey()).append(':').append(e.getValue());
            }
        }
        final String encantos = sb.toString();
        final String sql = "REPLACE INTO " + plugin.banco().t("picaretas")
                + " (uuid, nivel, energia, blocos, quebrados, encantos) VALUES (?,?,?,?,?,?)";
        plugin.banco().executar(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, id);
                ps.setInt(2, nivel);
                ps.setLong(3, energia);
                ps.setLong(4, blocos);
                ps.setLong(5, quebrados);
                ps.setString(6, encantos);
                ps.executeUpdate();
            }
        });
    }

    /** Salva os perfis com alteração pendente (autosave e desligamento). */
    void salvarPendentes() {
        for (Perfil pf : perfis.values()) {
            if (pf.sujo) {
                salvar(pf);
            }
        }
    }

    /** Jogador saiu do servidor: salva, tira a picareta do inventário e libera a memória. */
    void sair(Player p) {
        Perfil pf = perfis.remove(p.getUniqueId());
        if (pf != null) {
            salvar(pf);
        }
        remover(p);
    }

    // ------------------------------------------------------------------ item

    private Material material() {
        Compat.MatData md = Compat.parse(cfg.bruto("picareta.item.material", "DIAMOND_PICKAXE"));
        return md == null ? Compat.material("DIAMOND_PICKAXE", "DIAMOND_PICKAXE") : md.material;
    }

    /** A picareta é reconhecida pelo material e pela 1ª linha da descrição (que é fixa). */
    boolean ehPicareta(ItemStack item) {
        if (item == null || item.getType() != material() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore().isEmpty()) {
            return false;
        }
        List<String> modelo = cfg.lista("picareta.item.lore");
        if (modelo.isEmpty()) {
            return false;
        }
        return Compat.semCor(meta.getLore().get(0)).equals(Compat.semCor(modelo.get(0)));
    }

    /** Perfil do jogador se ele está com a picareta customizada na mão; senão null. */
    @SuppressWarnings("deprecation")
    Perfil emUso(Player p) {
        if (!ativo() || !ehPicareta(p.getItemInHand())) {
            return null;
        }
        return perfil(p);
    }

    long proxima(Perfil pf) {
        return Math.max(1, cfg.inteiro("picareta.energia.por-nivel", 1000)) * (long) (pf.nivel + 1);
    }

    private String barra(Perfil pf) {
        long prox = proxima(pf);
        int cheios = (int) Math.max(0L, Math.min(10L, pf.energia * 10L / prox));
        StringBuilder sb = new StringBuilder("&a");
        for (int i = 0; i < 10; i++) {
            if (i == cheios) {
                sb.append("&7");
            }
            sb.append('|');
        }
        return Compat.cor(sb.toString());
    }

    String[] valores(Perfil pf) {
        return new String[]{
                "{nivel}", String.valueOf(pf.nivel),
                "{energia}", Compat.numero(pf.energia),
                "{proxima}", Compat.numero(proxima(pf)),
                "{barra}", barra(pf),
                "{quebrados}", Compat.numero(pf.quebrados),
                "{blocos}", Compat.numero(pf.blocos)};
    }

    private static String[] mais(String[] base, String... extra) {
        String[] r = new String[base.length + extra.length];
        System.arraycopy(base, 0, r, 0, base.length);
        System.arraycopy(extra, 0, r, base.length, extra.length);
        return r;
    }

    private static Enchantment eficienciaVanilla() {
        for (String nome : new String[]{"DIG_SPEED", "EFFICIENCY"}) {
            try {
                Enchantment e = Enchantment.getByName(nome);
                if (e != null) {
                    return e;
                }
            } catch (Throwable ignorado) {
                // tenta o próximo nome
            }
        }
        return null;
    }

    ItemStack item(Perfil pf) {
        ItemStack item = new ItemStack(material());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        String[] v = valores(pf);
        meta.setDisplayName(cfg.texto("picareta.item.nome", v));
        List<String> lore = new ArrayList<String>();
        for (String linha : cfg.lista("picareta.item.lore", mais(v, "{encantos}", MARCA_ENC))) {
            if (!linha.equals(MARCA_ENC)) {
                lore.add(linha);
                continue;
            }
            boolean algum = false;
            for (Enc e : encs.values()) {
                int n = pf.nivelDe(e.chave);
                if (n > 0) {
                    lore.add(cfg.texto("picareta.item.formato-encanto", "{nome}", e.nome, "{nivel}", String.valueOf(n)));
                    algum = true;
                }
            }
            if (!algum) {
                lore.add(cfg.texto("picareta.item.sem-encantos"));
            }
        }
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        try {
            meta.spigot().setUnbreakable(true);
        } catch (Throwable ignorado) {
            // versão sem essa API: a durabilidade é restaurada a cada bloco quebrado
        }
        item.setItemMeta(meta);
        int eficiencia = pf.nivelDe(EFICIENCIA);
        Enchantment vanilla = eficiencia > 0 ? eficienciaVanilla() : null;
        if (vanilla != null) {
            item.addUnsafeEnchantment(vanilla, Math.min(eficiencia, 255));
        }
        return item;
    }

    /** Tira todas as picaretas customizadas do inventário do jogador. */
    void remover(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] conteudo = inv.getContents();
        for (int i = 0; i < conteudo.length; i++) {
            if (ehPicareta(conteudo[i])) {
                inv.setItem(i, null);
            }
        }
    }

    /** Dá a picareta ao jogador (carrega o perfil do banco se for preciso). */
    void entregar(final Player p) {
        if (!ativo()) {
            return;
        }
        carregar(p, pf -> {
            if (p.isOnline()) {
                colocar(p, pf);
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void colocar(Player p, Perfil pf) {
        remover(p);
        PlayerInventory inv = p.getInventory();
        int slot = cfg.inteiro("picareta.slot", 0);
        if (slot < 0 || slot > 8) {
            slot = inv.getHeldItemSlot();
        }
        ItemStack anterior = inv.getItem(slot);
        inv.setItem(slot, item(pf));
        if (anterior != null && anterior.getType() != Material.AIR) {
            Map<Integer, ItemStack> sobra = inv.addItem(anterior);
            for (ItemStack it : sobra.values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), it);
            }
        }
        inv.setHeldItemSlot(slot);
        cfg.enviar(p, "mensagens.entregue");
    }

    /** Refaz o item da picareta que o jogador já tem (nível, energia, encantamentos). */
    void atualizarItem(Player p, Perfil pf) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] conteudo = inv.getContents();
        for (int i = 0; i < conteudo.length; i++) {
            if (ehPicareta(conteudo[i])) {
                inv.setItem(i, item(pf));
                pf.desdeAtualizacao = 0;
                return;
            }
        }
    }

    // ------------------------------------------------------------------ evolução

    /** Soma blocos quebrados: energia, nível, saldo de blocos e atualização do item. */
    void registrar(Player p, Perfil pf, int quebrados) {
        if (quebrados <= 0) {
            return;
        }
        pf.quebrados += quebrados;
        pf.blocos += quebrados;
        pf.sujo = true;
        boolean subiu = false;
        if (cfg.booleano("picareta.energia.ativar", true)) {
            pf.energia += (long) quebrados * Math.max(0, cfg.inteiro("picareta.energia.por-bloco", 1));
            for (int voltas = 0; voltas < 1000; voltas++) {
                long prox = proxima(pf);
                if (pf.energia < prox) {
                    break;
                }
                pf.energia -= prox;
                pf.nivel++;
                subiu = true;
                evoluiu(p, pf);
            }
        }
        pf.desdeAtualizacao += quebrados;
        if (subiu || pf.desdeAtualizacao >= Math.max(1, cfg.inteiro("picareta.atualizar-a-cada", 10))) {
            atualizarItem(p, pf);
        }
    }

    private void evoluiu(Player p, Perfil pf) {
        cfg.enviar(p, "mensagens.evoluiu", "{nivel}", String.valueOf(pf.nivel));
        if (!cfg.booleano("picareta.energia.encantamento-aleatorio", true)) {
            return;
        }
        List<Enc> candidatos = new ArrayList<Enc>();
        double soma = 0D;
        for (Enc e : encs.values()) {
            if (e.chance > 0D && (e.infinito() || pf.nivelDe(e.chave) < e.maximo)) {
                candidatos.add(e);
                soma += e.chance;
            }
        }
        if (candidatos.isEmpty()) {
            return;
        }
        double r = ThreadLocalRandom.current().nextDouble() * soma;
        Enc sorteado = candidatos.get(candidatos.size() - 1);
        for (Enc e : candidatos) {
            r -= e.chance;
            if (r < 0D) {
                sorteado = e;
                break;
            }
        }
        pf.enc.put(sorteado.chave, pf.nivelDe(sorteado.chave) + 1);
        cfg.enviar(p, "mensagens.evoluiu-encanto", "{encantamento}", sorteado.nome);
    }

    // ------------------------------------------------------------------ moeda da evolução

    /** Moeda do encantamento: a dele ou a global (picareta.moeda). "blocos" = os blocos minerados. */
    String chaveMoeda(Enc e) {
        String k = e.moeda == null || e.moeda.isEmpty() ? cfg.bruto("picareta.moeda", "blocos") : e.moeda;
        return k == null || k.trim().isEmpty() ? "blocos" : k.trim();
    }

    boolean usaBlocos(Enc e) {
        return chaveMoeda(e).equalsIgnoreCase("blocos");
    }

    /** Economia que cobra a evolução; null se é em blocos ou se a economia não existe/não está pronta/não sabe cobrar. */
    Provedor provedor(Enc e) {
        if (usaBlocos(e)) {
            return null;
        }
        Provedor pv = plugin.economias().get(chaveMoeda(e));
        return pv != null && pv.disponivel() && pv.podeCobrar() ? pv : null;
    }

    /** Nome da moeda para as mensagens e menus ("blocos" ou o nome da economia). */
    String unidade(Enc e) {
        if (usaBlocos(e)) {
            return cfg.texto("mensagens.unidade-blocos");
        }
        Provedor pv = provedor(e);
        return pv == null ? chaveMoeda(e) : pv.nomeMoeda();
    }

    /** Saldo do jogador na moeda do encantamento; -1 se a economia está indisponível. */
    double saldo(Player p, Perfil pf, Enc e) {
        if (usaBlocos(e)) {
            return pf.blocos;
        }
        Provedor pv = provedor(e);
        return pv == null ? -1D : pv.saldo(p);
    }

    /**
     * Evolui um encantamento pagando na moeda dele (blocos ou uma economia). {@code quantidade} -1 = o máximo
     * que der. Devolve true se evoluiu pelo menos 1 nível.
     */
    boolean comprar(Player p, Perfil pf, String chave, int quantidade) {
        Enc e = encs.get(chave);
        if (e == null) {
            return false;
        }
        int atual = pf.nivelDe(chave);
        if (!e.infinito() && atual >= e.maximo) {
            cfg.enviar(p, "mensagens.maximo", "{encantamento}", e.nome);
            return false;
        }
        if (pf.nivel < e.nivelPicareta) {
            cfg.enviar(p, "mensagens.nivel-insuficiente", "{nivel}", String.valueOf(e.nivelPicareta),
                    "{encantamento}", e.nome);
            return false;
        }
        Provedor pv = provedor(e);
        if (pv == null && !usaBlocos(e)) {
            cfg.enviar(p, "mensagens.moeda-indisponivel", "{moeda}", chaveMoeda(e));
            return false;
        }
        double disponivel = pv == null ? pf.blocos : pv.saldo(p);
        int n = 0;
        long custo = 0L;
        while (n < 100000 && (quantidade < 0 || n < quantidade)) {
            if (!e.infinito() && atual + n >= e.maximo) {
                break;
            }
            long c = e.custo(atual + n + 1);
            if (disponivel < custo + c) {
                break;
            }
            custo += c;
            n++;
        }
        String unidade = unidade(e);
        if (n == 0) {
            cfg.enviar(p, "mensagens.sem-blocos", "{custo}", Compat.numero(e.custo(atual + 1)), "{moeda}", unidade);
            return false;
        }
        if (pv == null) {
            pf.blocos -= custo;
        } else if (!pv.sacar(p, custo)) {
            cfg.enviar(p, "mensagens.sem-blocos", "{custo}", Compat.numero(e.custo(atual + 1)), "{moeda}", unidade);
            return false;
        }
        pf.enc.put(chave, atual + n);
        pf.sujo = true;
        atualizarItem(p, pf);
        cfg.enviar(p, "mensagens.comprado", "{encantamento}", e.nome, "{qtd}", String.valueOf(n),
                "{atual}", String.valueOf(atual + n), "{custo}", Compat.numero(custo), "{moeda}", unidade);
        return true;
    }

    // ------------------------------------------------------------------ efeitos na mineração

    /** Multiplicador dos ganhos (pagamento e drops) por Fortuna e Multiplicador. */
    double multiplicador(Perfil pf) {
        return 1D + pf.nivelDe(FORTUNA) * cfg.decimal("efeitos.fortuna-por-nivel", 0.1D)
                + pf.nivelDe(MULTIPLICADOR) * cfg.decimal("efeitos.multiplicador-por-nivel", 0.02D);
    }

    /** Sorteia se o encantamento dispara neste bloco: nível x chance-por-nivel (em %), no máximo 100%. */
    private boolean sorteou(Perfil pf, String encantamento, String efeito, double padrao) {
        int nivel = pf.nivelDe(encantamento);
        if (nivel <= 0) {
            return false;
        }
        double chance = Math.min(100D, nivel * cfg.decimal("efeitos." + efeito + ".chance-por-nivel", padrao));
        return ThreadLocalRandom.current().nextDouble() * 100D < chance;
    }

    private int limite(String caminho, int padrao, int min, int max) {
        return Math.max(min, Math.min(max, cfg.inteiro(caminho, padrao)));
    }

    /** Conjunto de blocos de um disparo, sempre dentro da mina, sem repetir e sem o bloco de origem. */
    private static final class Alvos {
        final Set<Block> blocos = new LinkedHashSet<Block>();
        final Mina mina;
        final Block origem;
        final int max;

        Alvos(Mina mina, Block origem, int max) {
            this.mina = mina;
            this.origem = origem;
            this.max = max;
        }

        boolean cheio() {
            return blocos.size() >= max;
        }

        void add(int x, int y, int z) {
            if (cheio() || x < mina.minX() || x > mina.maxX() || y < mina.minY() || y > mina.maxY()
                    || z < mina.minZ() || z > mina.maxZ()) {
                return;
            }
            if (x == origem.getX() && y == origem.getY() && z == origem.getZ()) {
                return;
            }
            blocos.add(origem.getWorld().getBlockAt(x, y, z));
        }
    }

    /** Eixo (0=x, 1=y, 2=z) e sentido (+1/-1) para onde o jogador olha. */
    private static int[] olhar(Player p) {
        org.bukkit.util.Vector d = p.getLocation().getDirection();
        double ax = Math.abs(d.getX());
        double ay = Math.abs(d.getY());
        double az = Math.abs(d.getZ());
        if (ay >= ax && ay >= az) {
            return new int[]{1, d.getY() >= 0D ? 1 : -1};
        }
        if (ax >= az) {
            return new int[]{0, d.getX() >= 0D ? 1 : -1};
        }
        return new int[]{2, d.getZ() >= 0D ? 1 : -1};
    }

    /**
     * Blocos extras que os encantamentos de área quebram junto com o bloco minerado (cada encantamento sorteia
     * a sua chance). Só devolve blocos dentro da mina, no máximo {@code efeitos.limite-blocos}.
     */
    Set<Block> alvos(Player p, Perfil pf, Mina mina, Block origem) {
        Alvos a = new Alvos(mina, origem, limite("efeitos.limite-blocos", 4096, 1, 100000));
        int ox = origem.getX();
        int oy = origem.getY();
        int oz = origem.getZ();
        int[] olhar = null;

        if (sorteou(pf, EXPLOSAO, "explosao", 0.5D)) {
            cubo(a, raioExplosao());
        }
        if (sorteou(pf, DESTRUIDOR, "destruidor", 0.2D)) {
            cubo(a, limite("efeitos.destruidor.raio", 2, 1, 8));
        }
        if (sorteou(pf, ESFERA, "esfera", 0.3D)) {
            int r = limite("efeitos.esfera.raio", 3, 1, 16);
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (dx * dx + dy * dy + dz * dz <= r * r) {
                            a.add(ox + dx, oy + dy, oz + dz);
                        }
                    }
                }
            }
        }
        if (sorteou(pf, LASER, "laser", 0.5D)) {
            olhar = olhar == null ? olhar(p) : olhar;
            int n = limite("efeitos.laser.comprimento", 15, 1, 256);
            for (int i = 1; i <= n; i++) {
                int k = olhar[1] * i;
                a.add(ox + (olhar[0] == 0 ? k : 0), oy + (olhar[0] == 1 ? k : 0), oz + (olhar[0] == 2 ? k : 0));
            }
        }
        if (sorteou(pf, LINEAR, "linear", 0.5D)) {
            olhar = olhar == null ? olhar(p) : olhar;
            // linha horizontal de lado a lado, na direção perpendicular ao olhar (alcance -1 = a mina inteira)
            boolean emZ = olhar[0] == 0;
            int alcance = cfg.inteiro("efeitos.linear.alcance", 10);
            if (alcance < 0) {
                alcance = Math.max(mina.maxX() - mina.minX(), mina.maxZ() - mina.minZ());
            }
            alcance = Math.min(alcance, 256);
            for (int i = 1; i <= alcance; i++) {
                a.add(ox + (emZ ? 0 : i), oy, oz + (emZ ? i : 0));
                a.add(ox - (emZ ? 0 : i), oy, oz - (emZ ? i : 0));
            }
        }
        if (sorteou(pf, X, "x", 0.4D)) {
            olhar = olhar == null ? olhar(p) : olhar;
            // as duas diagonais do plano de frente para o jogador (perpendicular ao eixo em que ele olha)
            int u = olhar[0] == 0 ? 1 : 0;
            int v = olhar[0] == 2 ? 1 : 2;
            int alcance = limite("efeitos.x.alcance", 5, 1, 64);
            for (int i = 1; i <= alcance; i++) {
                for (int su = -1; su <= 1; su += 2) {
                    for (int sv = -1; sv <= 1; sv += 2) {
                        int[] c = new int[3];
                        c[u] = su * i;
                        c[v] = sv * i;
                        a.add(ox + c[0], oy + c[1], oz + c[2]);
                    }
                }
            }
        }
        if (sorteou(pf, FURADEIRA, "furadeira", 0.4D)) {
            // coluna para baixo (profundidade -1 = até o fundo da mina)
            int prof = cfg.inteiro("efeitos.furadeira.profundidade", -1);
            int ate = prof < 0 ? mina.minY() : Math.max(mina.minY(), oy - prof);
            for (int y = oy - 1; y >= ate; y--) {
                a.add(ox, y, oz);
            }
        }
        if (sorteou(pf, NUCLEAR, "nuclear", 0.1D)) {
            // a camada inteira da mina na altura do bloco
            for (int x = mina.minX(); x <= mina.maxX() && !a.cheio(); x++) {
                for (int z = mina.minZ(); z <= mina.maxZ() && !a.cheio(); z++) {
                    a.add(x, oy, z);
                }
            }
        }
        return a.blocos;
    }

    private void cubo(Alvos a, int r) {
        int ox = a.origem.getX();
        int oy = a.origem.getY();
        int oz = a.origem.getZ();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    a.add(ox + dx, oy + dy, oz + dz);
                }
            }
        }
    }

    int raioExplosao() {
        return Math.max(1, Math.min(3, cfg.inteiro("efeitos.explosao.raio", 1)));
    }
}
