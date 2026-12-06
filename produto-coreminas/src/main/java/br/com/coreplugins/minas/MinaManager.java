package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** Guarda as minas deste servidor (arquivos minas/*.yml) e cuida do reset. Modo MINA. */
final class MinaManager {

    private final MinasProduct plugin;
    private final Map<String, Mina> minas = new ConcurrentHashMap<String, Mina>();
    private final Set<Integer> tarefas = ConcurrentHashMap.newKeySet();

    MinaManager(MinasProduct plugin) {
        this.plugin = plugin;
    }

    static boolean nomeValido(String nome) {
        return nome != null && nome.matches("[A-Za-z0-9_-]{1,32}");
    }

    Collection<Mina> todas() {
        return minas.values();
    }

    Mina get(String nome) {
        return nome == null ? null : minas.get(nome.toLowerCase(Locale.ROOT));
    }

    Mina na(Location l) {
        for (Mina m : minas.values()) {
            if (m.contem(l)) {
                return m;
            }
        }
        return null;
    }

    void adicionar(Mina m) {
        minas.put(m.nome.toLowerCase(Locale.ROOT), m);
        m.proximoReset = System.currentTimeMillis() + m.tempoReset * 1000L;
    }

    void remover(Mina m) {
        minas.remove(m.nome.toLowerCase(Locale.ROOT));
        new File(pasta(), m.nome.toLowerCase(Locale.ROOT) + ".yml").delete();
    }

    private File pasta() {
        return new File(plugin.getDataFolder(), "minas");
    }

    // ------------------------------------------------------------------ arquivos

    void carregar() {
        minas.clear();
        File dir = pasta();
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File[] arquivos = dir.listFiles();
        if (arquivos == null) {
            return;
        }
        for (File f : arquivos) {
            String nomeArquivo = f.getName();
            if (!nomeArquivo.toLowerCase(Locale.ROOT).endsWith(".yml")) {
                continue;
            }
            try {
                YamlConfiguration c = YamlConfiguration.loadConfiguration(f);
                adicionar(ler(c, nomeArquivo.substring(0, nomeArquivo.length() - 4)));
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Não foi possível carregar a mina " + nomeArquivo, e);
            }
        }
        plugin.getLogger().info(minas.size() + " mina(s) carregada(s).");
        if (plugin.getConfig().getBoolean("reset.ao-carregar", true)) {
            for (final Mina m : minas.values()) {
                if (m.pronta()) {
                    Bukkit.getScheduler().runTaskLater(plugin.getLoader(), new Runnable() {
                        @Override
                        public void run() {
                            resetar(m);
                        }
                    }, 40L);
                }
            }
        }
    }

    private Mina ler(YamlConfiguration c, String nomePadrao) {
        Mina m = new Mina(c.getString("nome", nomePadrao));
        m.display = c.getString("display", "&f" + m.nome);
        m.icone = c.getString("icone", "STONE");
        m.iconeData = c.getInt("icone-data", 0);
        m.permissao = c.getString("permissao", "");
        m.nivel = c.getInt("nivel", 0);
        m.prioridade = c.getInt("prioridade", 1);
        m.tempoReset = Math.max(30, c.getInt("tempo-reset", 1800));
        m.porcentagemReset = Math.min(100, Math.max(1, c.getInt("porcentagem-reset", 70)));
        m.manutencao = c.getBoolean("manutencao", false);
        m.vendaAutomatica = c.getBoolean("venda-automatica", true);
        m.moeda = c.getString("moeda", "auto");
        m.mundo = c.getString("mundo", null);
        List<Integer> p1 = c.getIntegerList("pos1");
        if (p1.size() == 3) {
            m.pos1 = new int[]{p1.get(0), p1.get(1), p1.get(2)};
        }
        List<Integer> p2 = c.getIntegerList("pos2");
        if (p2.size() == 3) {
            m.pos2 = new int[]{p2.get(0), p2.get(1), p2.get(2)};
        }
        if (c.isConfigurationSection("spawn")) {
            m.temSpawn = true;
            m.sx = c.getDouble("spawn.x");
            m.sy = c.getDouble("spawn.y");
            m.sz = c.getDouble("spawn.z");
            m.yaw = (float) c.getDouble("spawn.yaw");
            m.pitch = (float) c.getDouble("spawn.pitch");
        }
        for (String linha : c.getStringList("blocos")) {
            Mina.Bloco b = Mina.Bloco.ler(linha);
            if (b == null) {
                plugin.getLogger().warning("Mina " + m.nome + ": bloco inválido ignorado: " + linha);
            } else {
                m.blocos.add(b);
            }
        }
        for (String linha : c.getStringList("recompensas")) {
            Mina.Rec r = Mina.Rec.ler(linha);
            if (r == null) {
                plugin.getLogger().warning("Mina " + m.nome + ": recompensa inválida ignorada: " + linha);
            } else {
                m.recompensas.add(r);
            }
        }
        return m;
    }

    void salvar(Mina m) throws IOException {
        File dir = pasta();
        if (!dir.exists()) {
            dir.mkdirs();
        }
        YamlConfiguration y = new YamlConfiguration();
        y.set("nome", m.nome);
        y.set("display", m.display);
        y.set("icone", m.icone);
        y.set("icone-data", m.iconeData);
        y.set("permissao", m.permissao);
        y.set("nivel", m.nivel);
        y.set("prioridade", m.prioridade);
        y.set("tempo-reset", m.tempoReset);
        y.set("porcentagem-reset", m.porcentagemReset);
        y.set("manutencao", m.manutencao);
        y.set("venda-automatica", m.vendaAutomatica);
        y.set("moeda", m.moeda);
        y.set("mundo", m.mundo);
        if (m.pos1 != null) {
            y.set("pos1", Arrays.asList(m.pos1[0], m.pos1[1], m.pos1[2]));
        }
        if (m.pos2 != null) {
            y.set("pos2", Arrays.asList(m.pos2[0], m.pos2[1], m.pos2[2]));
        }
        if (m.temSpawn) {
            y.set("spawn.x", m.sx);
            y.set("spawn.y", m.sy);
            y.set("spawn.z", m.sz);
            y.set("spawn.yaw", (double) m.yaw);
            y.set("spawn.pitch", (double) m.pitch);
        }
        List<String> linhas = new ArrayList<String>();
        for (Mina.Bloco b : m.blocos) {
            linhas.add(b.serializar());
        }
        y.set("blocos", linhas);
        List<String> recs = new ArrayList<String>();
        for (Mina.Rec r : m.recompensas) {
            recs.add(r.serializar());
        }
        y.set("recompensas", recs);
        y.save(new File(dir, m.nome.toLowerCase(Locale.ROOT) + ".yml"));
    }

    /** Salva a mina; em caso de erro registra no console e devolve false (usado pelos menus). */
    boolean tentarSalvar(Mina m) {
        try {
            salvar(m);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Não foi possível salvar a mina " + m.nome, e);
            return false;
        }
    }

    // ------------------------------------------------------------------ reset

    void iniciarTarefas() {
        int id = Bukkit.getScheduler().runTaskTimer(plugin.getLoader(), new Runnable() {
            @Override
            public void run() {
                verificar();
            }
        }, 40L, 20L).getTaskId();
        tarefas.add(id);
    }

    private void verificar() {
        long agora = System.currentTimeMillis();
        for (Mina m : minas.values()) {
            if (m.pronta() && !m.resetando && agora >= m.proximoReset) {
                resetar(m);
            }
        }
    }

    /** Cancela tudo que está agendado (chamado no onDisable). */
    void parar() {
        for (Integer id : tarefas) {
            Bukkit.getScheduler().cancelTask(id);
        }
        tarefas.clear();
    }

    void resetar(Mina m) {
        if (!m.pronta() || m.resetando) {
            return;
        }
        World w = Bukkit.getWorld(m.mundo);
        if (w == null) {
            plugin.getLogger().warning("Mina " + m.nome + ": mundo '" + m.mundo + "' não está carregado.");
            m.proximoReset = System.currentTimeMillis() + m.tempoReset * 1000L;
            return;
        }
        m.resetando = true;
        Location destino = m.spawnLocation();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (destino != null && m.contem(p.getLocation())) {
                p.teleport(destino);
            }
        }
        int porTick = Math.max(100, plugin.getConfig().getInt("reset.blocos-por-tick", 1500));
        ResetTask tarefa = new ResetTask(m, w, porTick);
        tarefa.runTaskTimer(plugin.getLoader(), 1L, 1L);
        tarefas.add(tarefa.getTaskId());
    }

    private final class ResetTask extends BukkitRunnable {
        private final Mina m;
        private final World w;
        private final int porTick;
        private final double chanceTotal;
        private int x;
        private int y;
        private int z;

        ResetTask(Mina m, World w, int porTick) {
            this.m = m;
            this.w = w;
            this.porTick = porTick;
            this.chanceTotal = m.chanceTotal();
            this.x = m.minX();
            this.y = m.minY();
            this.z = m.minZ();
        }

        @Override
        public void run() {
            int feitos = 0;
            while (feitos < porTick) {
                if (x > m.maxX()) {
                    terminar();
                    return;
                }
                Mina.Bloco b = m.sortear(chanceTotal);
                Compat.setBloco(w.getBlockAt(x, y, z), b.material, b.data);
                feitos++;
                z++;
                if (z > m.maxZ()) {
                    z = m.minZ();
                    y++;
                    if (y > m.maxY()) {
                        y = m.minY();
                        x++;
                    }
                }
            }
        }

        private void terminar() {
            cancel();
            tarefas.remove(getTaskId());
            m.quebrados = 0;
            m.proximoReset = System.currentTimeMillis() + m.tempoReset * 1000L;
            m.resetando = false;
        }
    }
}
