package br.com.coreplugins.minas;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * O catálogo é a ponte entre os servidores: quem tem a mina (modo MINA) publica uma linha por mina
 * no banco; todos os servidores leem essas linhas para montar o menu. Também guarda o "pedido de
 * teleporte" que o spawn deixa antes de mandar o jogador para o servidor da mina.
 */
final class Catalogo {

    static final class Entrada {
        String nome;
        String servidor;
        String display;
        String icone;
        String permissao;
        int iconeData;
        int nivel;
        int prioridade;
        int jogadores;
        boolean manutencao;
        double pct;
        long proximoReset;
        long atualizado;
    }

    private final MinasProduct plugin;
    private volatile Map<String, Entrada> cache = new LinkedHashMap<String, Entrada>();

    Catalogo(MinasProduct plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ leitura do cache

    Entrada get(String nome) {
        return nome == null ? null : cache.get(nome.toLowerCase(Locale.ROOT));
    }

    List<Entrada> lista() {
        List<Entrada> l = new ArrayList<Entrada>(cache.values());
        Collections.sort(l, new Comparator<Entrada>() {
            @Override
            public int compare(Entrada a, Entrada b) {
                if (a.prioridade != b.prioridade) {
                    return a.prioridade < b.prioridade ? -1 : 1;
                }
                return a.nome.compareToIgnoreCase(b.nome);
            }
        });
        return l;
    }

    /** Uma mina some do ar se o servidor dela parou de publicar. */
    boolean online(Entrada e) {
        long intervalo = Math.max(1, plugin.getConfig().getInt("catalogo.intervalo-segundos", 5));
        return System.currentTimeMillis() - e.atualizado <= intervalo * 3000L;
    }

    // ------------------------------------------------------------------ publicar (modo MINA)

    void publicar() {
        final long agora = System.currentTimeMillis();
        final List<Entrada> lote = new ArrayList<Entrada>();
        for (Mina m : plugin.minas().todas()) {
            if (!m.pronta()) {
                continue;
            }
            Entrada e = new Entrada();
            e.nome = m.nome;
            e.servidor = plugin.servidor();
            e.display = m.display;
            e.icone = m.icone;
            e.iconeData = m.iconeData;
            e.permissao = m.permissao;
            e.nivel = m.nivel;
            e.prioridade = m.prioridade;
            e.manutencao = m.manutencao;
            e.jogadores = m.jogadoresDentro();
            e.pct = m.pct();
            e.proximoReset = m.proximoReset;
            e.atualizado = agora;
            lote.add(e);
        }
        if (lote.isEmpty()) {
            return;
        }
        final String sql = "REPLACE INTO " + plugin.banco().t("catalogo")
                + " (nome, servidor, display, icone, icone_data, permissao, nivel, prioridade, manutencao,"
                + " jogadores, pct, proximo_reset, atualizado) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)";
        plugin.banco().executar(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                for (Entrada e : lote) {
                    ps.setString(1, e.nome);
                    ps.setString(2, e.servidor);
                    ps.setString(3, e.display);
                    ps.setString(4, e.icone);
                    ps.setInt(5, e.iconeData);
                    ps.setString(6, e.permissao);
                    ps.setInt(7, e.nivel);
                    ps.setInt(8, e.prioridade);
                    ps.setInt(9, e.manutencao ? 1 : 0);
                    ps.setInt(10, e.jogadores);
                    ps.setDouble(11, e.pct);
                    ps.setLong(12, e.proximoReset);
                    ps.setLong(13, e.atualizado);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    /** Apaga do banco as linhas deste servidor (ao ligar, para não sobrar mina apagada). */
    void limparServidor() {
        final String sql = "DELETE FROM " + plugin.banco().t("catalogo") + " WHERE servidor=?";
        plugin.banco().executar(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, plugin.servidor());
                ps.executeUpdate();
            }
        });
    }

    /** Remove uma mina do catálogo (e do cache local) na hora. */
    void removerLinha(final String nome) {
        Map<String, Entrada> copia = new LinkedHashMap<String, Entrada>(cache);
        copia.remove(nome.toLowerCase(Locale.ROOT));
        cache = copia;
        final String sql = "DELETE FROM " + plugin.banco().t("catalogo") + " WHERE nome=? AND servidor=?";
        plugin.banco().executar(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, nome);
                ps.setString(2, plugin.servidor());
                ps.executeUpdate();
            }
        });
    }

    // ------------------------------------------------------------------ atualizar (todos os modos)

    void atualizar() {
        final String tabela = plugin.banco().t("catalogo");
        final String pendentes = plugin.banco().t("pendentes");
        final long agora = System.currentTimeMillis();
        plugin.banco().executar(c -> {
            try (Statement st = c.createStatement()) {
                st.executeUpdate("DELETE FROM " + pendentes + " WHERE expira < " + agora);
            }
            Map<String, Entrada> novo = new LinkedHashMap<String, Entrada>();
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT nome, servidor, display, icone, icone_data, permissao,"
                         + " nivel, prioridade, manutencao, jogadores, pct, proximo_reset, atualizado FROM " + tabela)) {
                while (rs.next()) {
                    Entrada e = new Entrada();
                    e.nome = rs.getString(1);
                    e.servidor = rs.getString(2);
                    e.display = rs.getString(3);
                    e.icone = rs.getString(4);
                    e.iconeData = rs.getInt(5);
                    e.permissao = rs.getString(6) == null ? "" : rs.getString(6);
                    e.nivel = rs.getInt(7);
                    e.prioridade = rs.getInt(8);
                    e.manutencao = rs.getInt(9) != 0;
                    e.jogadores = rs.getInt(10);
                    e.pct = rs.getDouble(11);
                    e.proximoReset = rs.getLong(12);
                    e.atualizado = rs.getLong(13);
                    novo.put(e.nome.toLowerCase(Locale.ROOT), e);
                }
            }
            cache = novo;
        });
    }

    // ------------------------------------------------------------------ ir para uma mina

    private boolean liberado(Player p, String nome, String permissao, boolean manutencao) {
        Mensagens ms = plugin.mensagens();
        if (manutencao && !p.hasPermission("coreminas.bypass")) {
            ms.enviar(p, "mina-manutencao", "{mina}", nome);
            return false;
        }
        if (permissao != null && !permissao.isEmpty() && !p.hasPermission(permissao)) {
            ms.enviar(p, "mina-sem-permissao", "{mina}", nome);
            return false;
        }
        return true;
    }

    /** Leva o jogador até a mina: direto se ela está neste servidor, senão pelo proxy. */
    void ir(final Player p, String nome) {
        final Mensagens ms = plugin.mensagens();
        Mina local = plugin.modo() == Modo.MINA ? plugin.minas().get(nome) : null;
        if (local != null) {
            if (liberado(p, local.nome, local.permissao, local.manutencao)) {
                teleportar(p, local);
            }
            return;
        }
        Entrada e = get(nome);
        if (e == null) {
            ms.enviar(p, "mina-nao-existe", "{mina}", nome);
            return;
        }
        if (!online(e)) {
            ms.enviar(p, "mina-offline", "{mina}", e.nome);
            return;
        }
        if (!liberado(p, e.nome, e.permissao, e.manutencao)) {
            return;
        }
        final String destino = e.servidor;
        final String mina = e.nome;
        final UUID id = p.getUniqueId();
        final long validade = System.currentTimeMillis()
                + plugin.getConfig().getInt("teleporte.pedido-validade-segundos", 20) * 1000L;
        final String sql = "REPLACE INTO " + plugin.banco().t("pendentes") + " (uuid, mina, expira) VALUES (?,?,?)";
        ms.enviar(p, "indo", "{mina}", mina);
        // Só conecta depois que o pedido foi gravado, para o servidor da mina já encontrá-lo.
        plugin.banco().<Boolean>consultar(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, id.toString());
                ps.setString(2, mina);
                ps.setLong(3, validade);
                ps.executeUpdate();
            }
            return Boolean.TRUE;
        }, ok -> {
            if (p.isOnline()) {
                ProxyUtil.conectar(plugin, p, destino);
            }
        });
    }

    void teleportar(Player p, Mina m) {
        Location l = m.spawnLocation();
        if (l == null) {
            plugin.mensagens().enviar(p, "mina-sem-mundo", "{mina}", m.nome);
            return;
        }
        p.teleport(l);
        plugin.mensagens().enviar(p, "teleportado", "{mina}", m.nome);
        if (plugin.modo() == Modo.MINA) {
            plugin.picaretas().entregar(p);
        }
    }

    /** Servidor da mina: ao entrar, procura um pedido deixado pelo spawn e leva o jogador. */
    void consumirPendente(final Player p) {
        if (!p.isOnline()) {
            return;
        }
        final UUID id = p.getUniqueId();
        final String tabela = plugin.banco().t("pendentes");
        plugin.banco().<String>consultar(c -> {
            String mina = null;
            long expira = 0L;
            try (PreparedStatement ps = c.prepareStatement("SELECT mina, expira FROM " + tabela + " WHERE uuid=?")) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        mina = rs.getString(1);
                        expira = rs.getLong(2);
                    }
                }
            }
            if (mina == null) {
                return null;
            }
            boolean vencido = expira < System.currentTimeMillis();
            if (!vencido && plugin.minas().get(mina) == null) {
                return null; // pedido para a mina de outro servidor: deixa lá
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + tabela + " WHERE uuid=?")) {
                ps.setString(1, id.toString());
                ps.executeUpdate();
            }
            return vencido ? null : mina;
        }, mina -> {
            if (mina == null || !p.isOnline()) {
                return;
            }
            Mina m = plugin.minas().get(mina);
            if (m != null) {
                teleportar(p, m);
            }
        });
    }
}
