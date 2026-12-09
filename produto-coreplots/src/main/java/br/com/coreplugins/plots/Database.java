package br.com.coreplugins.plots;

import java.io.File;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import org.bukkit.configuration.ConfigurationSection;

import br.com.coreplugins.plots.Plot.Role;

/**
 * Banco de dados (obrigatório): SQLite (padrão, arquivo em plugins/corePlots/) ou MySQL, escolhido em
 * banco.tipo do config.yml. Leitura completa na partida; gravações em uma thread própria, então o servidor
 * nunca espera o banco durante o jogo. Os drivers SQLite e MySQL já vêm junto do Spigot/Paper.
 */
public final class Database {

    /** Cópia imutável de um terreno para gravar fora da thread principal. */
    public static final class Row {
        final PlotId id;
        final UUID owner;
        final long since;
        final String wall;
        final String parede;
        final int merged;
        final String biome;
        final double sale;
        final String saleCurrency;
        final String home;
        final Map<UUID, String> roles = new LinkedHashMap<UUID, String>();
        final Map<String, Boolean> flags = new LinkedHashMap<String, Boolean>();

        Row(Plot p) {
            id = p.id();
            owner = p.owner();
            since = p.since();
            wall = p.wall();
            parede = p.parede();
            merged = p.merged();
            biome = p.biome();
            sale = p.forSale() ? p.sale() : -1;
            saleCurrency = p.forSale() ? p.saleCurrency() : null;
            double[] h = p.home();
            home = h == null ? null : h[0] + "," + h[1] + "," + h[2] + "," + h[3] + "," + h[4];
            for (UUID u : p.trusted()) roles.put(u, "T");
            for (UUID u : p.members()) roles.put(u, "M");
            for (UUID u : p.denied()) roles.put(u, "D");
            flags.putAll(p.flags());
        }
    }

    private final CorePlots pl;
    private final String t;
    private final boolean sqlite;
    private Connection con;
    private final ExecutorService io = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override public Thread newThread(Runnable r) {
            Thread th = new Thread(r, "corePlots-db");
            th.setDaemon(true);
            return th;
        }
    });

    public Database(CorePlots pl) {
        this.pl = pl;
        String prefix = pl.getConfig().getString("banco.prefixo", "coreplots_");
        this.t = prefix.replaceAll("[^A-Za-z0-9_]", "");
        String tipo = pl.getConfig().getString("banco.tipo", "sqlite").trim().toLowerCase();
        if (!tipo.equals("sqlite") && !tipo.equals("mysql")) {
            pl.getLogger().warning("banco.tipo '" + tipo + "' inválido (use sqlite ou mysql). Usando sqlite.");
            tipo = "sqlite";
        }
        this.sqlite = tipo.equals("sqlite");
    }

    public boolean isSqlite() { return sqlite; }

    // ------------------------------------------------------------ conexão

    public synchronized void connect() throws Exception {
        open();
        createTables();
        migrate();
        pl.getLogger().info("Banco de dados: " + (sqlite ? "SQLite" : "MySQL"));
    }

    private Driver driver() throws Exception {
        String[] names = sqlite
            ? new String[] {"org.sqlite.JDBC"}
            : new String[] {"com.mysql.cj.jdbc.Driver", "com.mysql.jdbc.Driver"};
        Exception last = null;
        for (String name : names) {
            try {
                return (Driver) Class.forName(name, true, getClass().getClassLoader()).getDeclaredConstructor().newInstance();
            } catch (Exception e) {
                last = e;
            }
        }
        throw new SQLException("Driver " + (sqlite ? "SQLite" : "MySQL") + " não encontrado no servidor", last);
    }

    private void open() throws Exception {
        ConfigurationSection c = pl.getConfig().getConfigurationSection("banco");
        if (c == null) throw new SQLException("Seção 'banco' ausente no config.yml");
        Connection x;
        if (sqlite) {
            // só o nome do arquivo: nunca sai da pasta do plugin
            String file = new File(c.getString("sqlite.arquivo", "database.db")).getName();
            if (file.isEmpty()) file = "database.db";
            pl.getDataFolder().mkdirs();
            String url = "jdbc:sqlite:" + new File(pl.getDataFolder(), file).getAbsolutePath();
            x = driver().connect(url, new Properties());
            if (x == null) throw new SQLException("O driver recusou a URL " + url);
            try (Statement st = x.createStatement()) {
                st.execute("PRAGMA busy_timeout=5000");
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA synchronous=NORMAL");
            } catch (SQLException ignored) {
                // pragmas são só ajuste de desempenho
            }
        } else {
            // aceita também o formato antigo (host/porta/... direto em 'banco:')
            ConfigurationSection m = c.getConfigurationSection("mysql");
            if (m == null) m = c;
            String url = "jdbc:mysql://" + m.getString("host", "localhost") + ":" + m.getInt("porta", 3306) + "/"
                + m.getString("banco", "coreplots") + "?" + m.getString("parametros", "");
            Properties pr = new Properties();
            pr.setProperty("user", m.getString("usuario", "root"));
            pr.setProperty("password", m.getString("senha", ""));
            x = driver().connect(url, pr);
            if (x == null) throw new SQLException("O driver recusou a URL " + url);
        }
        con = x;
    }

    private synchronized Connection conn() throws SQLException {
        try {
            if (con == null || !con.isValid(2)) open();
        } catch (SQLException e) {
            throw e;
        } catch (Exception e) {
            throw new SQLException(e);
        }
        return con;
    }

    private void createTables() throws SQLException {
        Connection c = conn();
        try (Statement st = c.createStatement()) {
            if (sqlite) {
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t + "meta (k VARCHAR(64) NOT NULL PRIMARY KEY, v VARCHAR(255) NOT NULL)");
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t + "plots (x INT NOT NULL, z INT NOT NULL, owner CHAR(36) NOT NULL, "
                    + "since BIGINT NOT NULL, wall VARCHAR(64), biome VARCHAR(64), sale DOUBLE NOT NULL DEFAULT -1, home VARCHAR(160), "
                    + "PRIMARY KEY (x, z))");
                st.executeUpdate("CREATE INDEX IF NOT EXISTS " + t + "plots_owner ON " + t + "plots (owner)");
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t + "members (x INT NOT NULL, z INT NOT NULL, uuid CHAR(36) NOT NULL, "
                    + "role CHAR(1) NOT NULL, PRIMARY KEY (x, z, uuid))");
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t + "flags (x INT NOT NULL, z INT NOT NULL, flag VARCHAR(40) NOT NULL, "
                    + "val TINYINT NOT NULL, PRIMARY KEY (x, z, flag))");
            } else {
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t + "meta (k VARCHAR(64) NOT NULL PRIMARY KEY, v VARCHAR(255) NOT NULL) "
                    + "ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t + "plots (x INT NOT NULL, z INT NOT NULL, owner CHAR(36) NOT NULL, "
                    + "since BIGINT NOT NULL, wall VARCHAR(64), biome VARCHAR(64), sale DOUBLE NOT NULL DEFAULT -1, home VARCHAR(160), "
                    + "PRIMARY KEY (x, z), INDEX (owner)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t + "members (x INT NOT NULL, z INT NOT NULL, uuid CHAR(36) NOT NULL, "
                    + "role CHAR(1) NOT NULL, PRIMARY KEY (x, z, uuid)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
                st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t + "flags (x INT NOT NULL, z INT NOT NULL, flag VARCHAR(40) NOT NULL, "
                    + "val TINYINT NOT NULL, PRIMARY KEY (x, z, flag)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            }
        }
    }

    /** Bancos criados por versões antigas não têm as colunas parede/mesclado: acrescenta sem perder dados. */
    private void migrate() throws SQLException {
        Connection c = conn();
        String[][] cols = {{"parede", "VARCHAR(64)"}, {"merged", "INT NOT NULL DEFAULT 0"}, {"sale_currency", "VARCHAR(64)"}};
        for (String[] col : cols) {
            boolean has = false;
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT " + col[0] + " FROM " + t + "plots WHERE 1=0")) {
                has = true;
            } catch (SQLException e) {
                has = false;
            }
            if (!has) {
                try (Statement st = c.createStatement()) {
                    st.executeUpdate("ALTER TABLE " + t + "plots ADD COLUMN " + col[0] + " " + col[1]);
                }
            }
        }
    }

    // ------------------------------------------------------------ meta (configuração do mundo criado)

    public synchronized String meta(String k) throws SQLException {
        try (PreparedStatement ps = conn().prepareStatement("SELECT v FROM " + t + "meta WHERE k=?")) {
            ps.setString(1, k);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    public synchronized void setMeta(String k, String v) throws SQLException {
        try (PreparedStatement ps = conn().prepareStatement("REPLACE INTO " + t + "meta (k, v) VALUES (?, ?)")) {
            ps.setString(1, k);
            ps.setString(2, v);
            ps.executeUpdate();
        }
    }

    public synchronized void delMeta(String k) throws SQLException {
        try (PreparedStatement ps = conn().prepareStatement("DELETE FROM " + t + "meta WHERE k=?")) {
            ps.setString(1, k);
            ps.executeUpdate();
        }
    }

    /**
     * Apaga todos os terrenos gravados (usado ao deletar o mundo ativo). Passa pela mesma fila das gravações
     * e espera terminar, para uma gravação pendente não recriar linhas depois.
     */
    public void deleteAllPlots() throws SQLException {
        java.util.concurrent.Future<Object> f = io.submit(new java.util.concurrent.Callable<Object>() {
            @Override public Object call() throws Exception {
                synchronized (Database.this) {
                    try (Statement st = conn().createStatement()) {
                        st.executeUpdate("DELETE FROM " + t + "members");
                        st.executeUpdate("DELETE FROM " + t + "flags");
                        st.executeUpdate("DELETE FROM " + t + "plots");
                    }
                }
                return null;
            }
        });
        try {
            f.get();
        } catch (Exception e) {
            throw new SQLException("Falha ao apagar os terrenos: " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------ terrenos

    public synchronized List<Plot> loadAll() throws SQLException {
        Connection c = conn();
        Map<PlotId, Plot> map = new LinkedHashMap<PlotId, Plot>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT x, z, owner, since, wall, biome, sale, home, parede, merged, sale_currency FROM " + t + "plots")) {
            while (rs.next()) {
                try {
                    PlotId id = new PlotId(rs.getInt(1), rs.getInt(2));
                    Plot p = new Plot(id, UUID.fromString(rs.getString(3)));
                    p.setSince(rs.getLong(4));
                    p.setWall(rs.getString(5));
                    p.setParede(rs.getString(9));
                    p.setMerged(rs.getInt(10));
                    p.setBiome(rs.getString(6));
                    p.setSale(rs.getDouble(7));
                    p.setSaleCurrency(rs.getString(11));
                    String h = rs.getString(8);
                    if (h != null) {
                        String[] s = h.split(",");
                        if (s.length == 5) {
                            p.setHome(new double[] {Double.parseDouble(s[0]), Double.parseDouble(s[1]),
                                Double.parseDouble(s[2]), Double.parseDouble(s[3]), Double.parseDouble(s[4])});
                        }
                    }
                    map.put(id, p);
                } catch (Exception ex) {
                    pl.getLogger().warning("Linha inválida em " + t + "plots: " + ex.getMessage());
                }
            }
        }
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT x, z, uuid, role FROM " + t + "members")) {
            while (rs.next()) {
                Plot p = map.get(new PlotId(rs.getInt(1), rs.getInt(2)));
                if (p == null) continue;
                String r = rs.getString(4);
                Role role = r.equals("T") ? Role.CONFIAVEL : r.equals("M") ? Role.MEMBRO : Role.NEGADO;
                p.setRole(UUID.fromString(rs.getString(3)), role);
            }
        }
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT x, z, flag, val FROM " + t + "flags")) {
            while (rs.next()) {
                Plot p = map.get(new PlotId(rs.getInt(1), rs.getInt(2)));
                if (p != null) p.flags().put(rs.getString(3), rs.getInt(4) != 0);
            }
        }
        return new ArrayList<Plot>(map.values());
    }

    public void save(final List<Row> rows) {
        if (rows.isEmpty()) return;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    saveSync(rows);
                } catch (Throwable ex) {
                    pl.getLogger().severe("Falha ao gravar terrenos no banco: " + ex);
                }
            }
        });
    }

    private synchronized void saveSync(List<Row> rows) throws SQLException {
        Connection c = conn();
        boolean old = c.getAutoCommit();
        c.setAutoCommit(false);
        try (PreparedStatement up = c.prepareStatement("REPLACE INTO " + t
                 + "plots (x, z, owner, since, wall, biome, sale, home, parede, merged, sale_currency) VALUES (?,?,?,?,?,?,?,?,?,?,?)");
             PreparedStatement dm = c.prepareStatement("DELETE FROM " + t + "members WHERE x=? AND z=?");
             PreparedStatement df = c.prepareStatement("DELETE FROM " + t + "flags WHERE x=? AND z=?");
             PreparedStatement im = c.prepareStatement("INSERT INTO " + t + "members (x, z, uuid, role) VALUES (?,?,?,?)");
             PreparedStatement iff = c.prepareStatement("INSERT INTO " + t + "flags (x, z, flag, val) VALUES (?,?,?,?)")) {
            for (Row r : rows) {
                up.setInt(1, r.id.x());
                up.setInt(2, r.id.z());
                up.setString(3, r.owner.toString());
                up.setLong(4, r.since);
                up.setString(5, r.wall);
                up.setString(6, r.biome);
                up.setDouble(7, r.sale);
                up.setString(8, r.home);
                up.setString(9, r.parede);
                up.setInt(10, r.merged);
                up.setString(11, r.saleCurrency);
                up.addBatch();
                dm.setInt(1, r.id.x());
                dm.setInt(2, r.id.z());
                dm.addBatch();
                df.setInt(1, r.id.x());
                df.setInt(2, r.id.z());
                df.addBatch();
                for (Map.Entry<UUID, String> e : r.roles.entrySet()) {
                    im.setInt(1, r.id.x());
                    im.setInt(2, r.id.z());
                    im.setString(3, e.getKey().toString());
                    im.setString(4, e.getValue());
                    im.addBatch();
                }
                for (Map.Entry<String, Boolean> e : r.flags.entrySet()) {
                    iff.setInt(1, r.id.x());
                    iff.setInt(2, r.id.z());
                    iff.setString(3, e.getKey());
                    iff.setInt(4, e.getValue() ? 1 : 0);
                    iff.addBatch();
                }
            }
            up.executeBatch();
            dm.executeBatch();
            df.executeBatch();
            im.executeBatch();
            iff.executeBatch();
            c.commit();
        } catch (SQLException e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(old);
        }
    }

    public void delete(final PlotId id) {
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    deleteSync(id);
                } catch (Throwable ex) {
                    pl.getLogger().severe("Falha ao apagar terreno " + id + " no banco: " + ex);
                }
            }
        });
    }

    private synchronized void deleteSync(PlotId id) throws SQLException {
        Connection c = conn();
        for (String table : new String[] {"members", "flags", "plots"}) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + t + table + " WHERE x=? AND z=?")) {
                ps.setInt(1, id.x());
                ps.setInt(2, id.z());
                ps.executeUpdate();
            }
        }
    }

    /** Espera as gravações pendentes e fecha a conexão. */
    public void close() {
        io.shutdown();
        try {
            if (!io.awaitTermination(15, TimeUnit.SECONDS)) pl.getLogger().warning("Gravações no banco ainda pendentes ao desligar.");
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        synchronized (this) {
            try {
                if (con != null) con.close();
            } catch (SQLException ignored) {
                // já fechada
            }
        }
    }
}
