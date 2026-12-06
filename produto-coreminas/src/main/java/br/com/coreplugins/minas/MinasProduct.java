package br.com.coreplugins.minas;

import br.com.coreplugins.api.ProductPlugin;
import br.com.coreplugins.minas.economia.EconomiaManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;

/**
 * coreMinas (produto CorePlugins). O mesmo jar roda no servidor da mina (modo MINA) e no spawn
 * (modo SPAWN). A mina é criada e configurada (por menu) só no servidor da mina; o spawn lê o catálogo
 * publicado no banco.
 */
public final class MinasProduct extends ProductPlugin {

    private Modo modo = Modo.MINA;
    private String servidor = "mina";

    private Banco banco;
    private MinaManager minas;
    private Catalogo catalogo;
    private MenuMinas menu;
    private MenuAdmin menuAdmin;
    private MachadoListener machado;
    private Picaretas picaretas;
    private MenuPicareta menuPicareta;
    private EconomiaManager economias;
    private Recompensas recompensas;
    private Mensagens mensagens;
    private Mensagens menus;

    private final List<Integer> tarefas = new ArrayList<Integer>();
    private volatile boolean desligando;

    public MinasProduct() {
    }

    @Override
    public void onEnable() {
        if (!isLoadedByLoader()) {
            getLogger().severe("Este plugin precisa rodar pelo corePlugins.");
            return;
        }
        saveDefaultConfig();
        mensagens = new Mensagens(this);
        menus = new Mensagens(this, "menus.yml");
        modo = Modo.de(getConfig().getString("modo", "MINA"));
        servidor = getConfig().getString("servidor", "mina");

        banco = new Banco(this);
        minas = new MinaManager(this);
        catalogo = new Catalogo(this);
        menu = new MenuMinas(this);
        menuAdmin = new MenuAdmin(this);
        machado = new MachadoListener(this);
        Picaretas.copiarPadrao(this);
        picaretas = new Picaretas(this);
        menuPicareta = new MenuPicareta(this);
        economias = new EconomiaManager(getLogger(), getConfig().getBoolean("debug-mode", false));
        recompensas = new Recompensas(this);
        banco.iniciar();

        // Inicialização pesada 1 tick depois: os outros plugins já terminaram de carregar.
        Bukkit.getScheduler().runTaskLater(getLoader(), new Runnable() {
            @Override
            public void run() {
                iniciar();
            }
        }, 1L);
    }

    private void iniciar() {
        if (desligando) {
            return;
        }
        registerEvents(menu);
        Bukkit.getMessenger().registerOutgoingPluginChannel(getLoader(), ProxyUtil.CANAL);

        ligar("mina", new ComandoMina(this));
        ligar("minaadmin", new ComandoAdmin(this));

        recompensas.carregar();

        long intervalo = Math.max(1, getConfig().getInt("catalogo.intervalo-segundos", 5)) * 20L;

        if (modo == Modo.MINA) {
            minas.carregar();
            registerEvents(new MineracaoListener(this));
            registerEvents(menuAdmin);
            registerEvents(machado);
            registerEvents(new PicaretaListener(this));
            registerEvents(menuPicareta);
            // salva o progresso das picaretas a cada minuto (e ao sair / desligar)
            repetir(new Runnable() {
                @Override
                public void run() {
                    picaretas.salvarPendentes();
                }
            }, 1200L, 1200L);
            // O coreEconomias pode terminar de iniciar depois deste plugin (ou ganhar moedas pelo menu dele):
            // a detecção das economias se refaz sozinha.
            economias.rescan();
            repetir(new Runnable() {
                @Override
                public void run() {
                    economias.rescan();
                }
            }, 100L, 100L);
            catalogo.limparServidor();
            minas.iniciarTarefas();
            repetir(new Runnable() {
                @Override
                public void run() {
                    catalogo.publicar();
                }
            }, 40L, intervalo);
        }
        repetir(new Runnable() {
            @Override
            public void run() {
                catalogo.atualizar();
            }
        }, 20L, intervalo);

        getLogger().info("coreMinas ligado em modo " + modo + " (servidor '" + servidor + "').");
    }

    private void ligar(String nome, Object executor) {
        PluginCommand comando = getCommand(nome);
        if (comando == null) {
            getLogger().warning("Comando '" + nome + "' não declarado no plugin.yml.");
            return;
        }
        comando.setExecutor((CommandExecutor) executor);
        if (executor instanceof TabCompleter) {
            comando.setTabCompleter((TabCompleter) executor);
        }
    }

    private void repetir(Runnable tarefa, long atraso, long periodo) {
        tarefas.add(Bukkit.getScheduler().runTaskTimer(getLoader(), tarefa, atraso, periodo).getTaskId());
    }

    @Override
    public void onDisable() {
        desligando = true;
        // O loader não cancela as tasks do produto: cancelamos todas aqui.
        for (Integer id : tarefas) {
            Bukkit.getScheduler().cancelTask(id);
        }
        tarefas.clear();
        if (minas != null) {
            minas.parar();
        }
        if (picaretas != null && banco != null) {
            picaretas.salvarPendentes();
        }
        if (banco != null) {
            banco.fechar();
        }
    }

    Modo modo() {
        return modo;
    }

    String servidor() {
        return servidor;
    }

    Banco banco() {
        return banco;
    }

    MinaManager minas() {
        return minas;
    }

    Catalogo catalogo() {
        return catalogo;
    }

    MenuMinas menu() {
        return menu;
    }

    /** Textos dos menus (menus.yml). */
    Mensagens menus() {
        return menus;
    }

    Mensagens mensagens() {
        return mensagens;
    }

    MenuAdmin menuAdmin() {
        return menuAdmin;
    }

    MachadoListener machado() {
        return machado;
    }

    Picaretas picaretas() {
        return picaretas;
    }

    MenuPicareta menuPicareta() {
        return menuPicareta;
    }

    Recompensas recompensas() {
        return recompensas;
    }

    EconomiaManager economias() {
        return economias;
    }
}
