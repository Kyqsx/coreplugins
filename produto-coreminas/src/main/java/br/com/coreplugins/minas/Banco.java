package br.com.coreplugins.minas;

import org.bukkit.Bukkit;

import java.io.File;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Acesso ao banco (SQLite padrão ou MySQL). Toda consulta roda numa única thread própria,
 * que é a dona da conexão; os resultados voltam para a thread principal.
 */
final class Banco {

    interface SqlTask {
        void rodar(Connection c) throws Exception;
    }

    interface SqlQuery<T> {
        T rodar(Connection c) throws Exception;
    }

    private final MinasProduct plugin;
    private final ExecutorService exec;

    private Connection con; // usada só na thread do executor
    private boolean mysql;
    private String prefixo = "minas_";
    private String url;
    private String usuario = "";
    private String senha = "";

    Banco(MinasProduct plugin) {
        this.plugin = plugin;
        this.exec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Minas-Banco");
            t.setDaemon(true);
            return t;
        });
    }

    String t(String tabela) {
        return prefixo + tabela;
    }

    /** Lê a config (thread principal) e agenda a criação das tabelas. */
    void iniciar() {
        org.bukkit.configuration.file.FileConfiguration cfg = plugin.getConfig();
        mysql = "MYSQL".equalsIgnoreCase(cfg.getString("banco.tipo", "SQLITE"));
        prefixo = cfg.getString("banco.prefixo", "minas_");
        if (mysql) {
            url = "jdbc:mysql://" + cfg.getString("banco.mysql.host", "localhost") + ":"
                    + cfg.getInt("banco.mysql.porta", 3306) + "/" + cfg.getString("banco.mysql.banco", "minas")
                    + "?useSSL=false&autoReconnect=true&useUnicode=true&characterEncoding=utf8";
            usuario = cfg.getString("banco.mysql.usuario", "root");
            senha = cfg.getString("banco.mysql.senha", "");
        } else {
            File arquivo = new File(cfg.getString("banco.sqlite.arquivo", "database.db"));
            if (!arquivo.isAbsolute()) {
                arquivo = new File(plugin.getDataFolder(), arquivo.getPath());
            }
            File pai = arquivo.getParentFile();
            if (pai != null && !pai.exists()) {
                pai.mkdirs();
            }
            url = "jdbc:sqlite:" + arquivo.getAbsolutePath();
        }
        plugin.getLogger().info("Banco de dados: " + (mysql ? "MySQL" : "SQLite"));
        executar(this::criarTabelas);
    }

    private void criarTabelas(Connection c) throws Exception {
        try (Statement st = c.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("catalogo")
                    + " (nome VARCHAR(64) NOT NULL PRIMARY KEY, servidor VARCHAR(64) NOT NULL,"
                    + " display VARCHAR(190), icone VARCHAR(64), icone_data INT, permissao VARCHAR(128),"
                    + " nivel INT, prioridade INT, manutencao INT, jogadores INT, pct DOUBLE,"
                    + " proximo_reset BIGINT, atualizado BIGINT)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("pendentes")
                    + " (uuid VARCHAR(36) NOT NULL PRIMARY KEY, mina VARCHAR(64) NOT NULL,"
                    + " expira BIGINT NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + t("picaretas")
                    + " (uuid VARCHAR(36) NOT NULL PRIMARY KEY, nivel INT NOT NULL, energia BIGINT NOT NULL,"
                    + " blocos BIGINT NOT NULL, quebrados BIGINT NOT NULL, encantos VARCHAR(2000))");
        }
    }

    private Driver carregarDriver() throws SQLException {
        String[] nomes = mysql
                ? new String[]{"com.mysql.cj.jdbc.Driver", "com.mysql.jdbc.Driver"}
                : new String[]{"org.sqlite.JDBC"};
        Throwable ultimo = null;
        for (String nome : nomes) {
            try {
                Class<?> cls = Class.forName(nome, true, getClass().getClassLoader());
                return (Driver) cls.getDeclaredConstructor().newInstance();
            } catch (Throwable t) {
                ultimo = t;
            }
        }
        throw new SQLException("Driver JDBC não encontrado (" + (mysql ? "MySQL" : "SQLite") + ")", ultimo);
    }

    private Connection abrir() throws Exception {
        Driver driver = carregarDriver();
        Properties props = new Properties();
        if (mysql) {
            props.setProperty("user", usuario);
            props.setProperty("password", senha);
        }
        Connection c = driver.connect(url, props);
        if (c == null) {
            throw new SQLException("O driver recusou a URL: " + url);
        }
        if (!mysql) {
            try (Statement st = c.createStatement()) {
                st.execute("PRAGMA busy_timeout=5000");
            } catch (Throwable ignorado) {
                // versões antigas do SQLite podem não aceitar; segue sem
            }
        }
        return c;
    }

    private Connection conn() throws Exception {
        if (con != null) {
            boolean ok;
            try {
                // isValid não existe no driver SQLite antigo das versões 1.8
                ok = !con.isClosed() && (!mysql || con.isValid(2));
            } catch (Throwable t) {
                ok = false;
            }
            if (!ok) {
                fecharConexao();
            }
        }
        if (con == null) {
            con = abrir();
        }
        return con;
    }

    private void fecharConexao() {
        if (con != null) {
            try {
                con.close();
            } catch (Throwable ignorado) {
                // nada a fazer
            }
            con = null;
        }
    }

    /** Executa sem esperar resultado. */
    void executar(final SqlTask tarefa) {
        try {
            exec.execute(() -> {
                try {
                    tarefa.rodar(conn());
                } catch (Throwable t) {
                    plugin.getLogger().log(Level.WARNING, "Erro no banco de dados: " + t.getMessage(), t);
                    fecharConexao();
                }
            });
        } catch (RejectedExecutionException ignorado) {
            // plugin desligando
        }
    }

    /** Executa e devolve o resultado na thread principal (só se deu certo). */
    <T> void consultar(final SqlQuery<T> consulta, final Consumer<T> depois) {
        try {
            exec.execute(() -> {
                T resultado;
                try {
                    resultado = consulta.rodar(conn());
                } catch (Throwable t) {
                    plugin.getLogger().log(Level.WARNING, "Erro no banco de dados: " + t.getMessage(), t);
                    fecharConexao();
                    return;
                }
                if (depois == null) {
                    return;
                }
                final T entregue = resultado;
                try {
                    Bukkit.getScheduler().runTask(plugin.getLoader(), new Runnable() {
                        @Override
                        public void run() {
                            depois.accept(entregue);
                        }
                    });
                } catch (Throwable ignorado) {
                    // plugin desligando
                }
            });
        } catch (RejectedExecutionException ignorado) {
            // plugin desligando
        }
    }

    /** Termina o que está na fila e fecha a conexão. */
    void fechar() {
        try {
            exec.execute(this::fecharConexao);
        } catch (RejectedExecutionException ignorado) {
            // já fechado
        }
        exec.shutdown();
        try {
            exec.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
