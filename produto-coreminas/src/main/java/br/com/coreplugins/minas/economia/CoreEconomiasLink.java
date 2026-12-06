package br.com.coreplugins.minas.economia;

import br.com.coreplugins.api.ProductPlugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ponte com o produto coreEconomias (mesmo padrão do coreSpawners).
 *
 * <p>Cada produto da CorePlugins roda no seu próprio ClassLoader, então as classes do coreEconomias não
 * são visíveis aqui. Por isso o acesso é por reflexão: o produto é localizado no registro estático da
 * {@link ProductPlugin} (que vem do loader e é compartilhado) e os métodos públicos do serviço de economia
 * ({@code EconomyService}) e do gerenciador de moedas ({@code CurrencyManager}) são chamados por nome.</p>
 *
 * <p>Nada é guardado por muito tempo: se o coreEconomias for recarregado ({@code /coreplugins reload}) ou
 * trocar de versão, o link se refaz sozinho na próxima chamada.</p>
 */
public final class CoreEconomiasLink {

    public static final String PRODUTO = "coreEconomias";

    private final Logger logger;
    private final boolean debug;

    private volatile ProductPlugin produto;
    private volatile Object servico;
    private volatile Object moedas;
    private volatile Method svcAdd;
    private volatile Method svcRemove;
    private volatile Method svcGet;
    private volatile Method mgrGet;
    private volatile Method mgrAll;
    private volatile Method curId;
    private volatile Method curFormat;
    private volatile Method curUnit;
    private volatile Method curPlural;
    private boolean avisouEstrutura;
    private boolean avisouCobranca;

    public CoreEconomiasLink(Logger logger, boolean debug) {
        this.logger = logger;
        this.debug = debug;
    }

    /** {@code true} se o coreEconomias está habilitado e já terminou de iniciar (serviço e moedas prontos). */
    public synchronized boolean pronto() {
        ProductPlugin p = produto;
        if (p != null && p.isEnabled() && servico != null) {
            return true;
        }
        return ligar();
    }

    private boolean ligar() {
        produto = null;
        servico = null;
        moedas = null;
        ProductPlugin achado = procurar();
        if (achado == null) {
            return false;
        }
        try {
            Object svc = semArgumentos(achado, "getService");
            Object mgr = semArgumentos(achado, "getCurrencies");
            if (svc == null || mgr == null) {
                return false; // ainda iniciando (o coreEconomias começa 1 tick depois do onEnable)
            }
            Method[] sm = svc.getClass().getMethods();
            svcAdd = metodo(sm, "add", 3, UUID.class);
            // Cobrar e consultar saldo (usado para evoluir a picareta). Os nomes são descobertos por tentativa:
            // se o coreEconomias usar outros, a moeda dele só não serve para cobrar (o resto continua funcionando).
            svcRemove = metodoNomes(sm, new String[]{"remove", "withdraw", "take", "subtract", "del"}, 3, UUID.class, false);
            svcGet = metodoNomes(sm, new String[]{"get", "balance", "getBalance", "bal"}, 2, UUID.class, true);
            if (svcRemove == null || svcGet == null) {
                avisarCobranca(sm);
            }
            Method[] mm = mgr.getClass().getMethods();
            mgrGet = metodo(mm, "get", 1, String.class);
            mgrAll = metodo(mm, "all", 0, null);
            if (svcAdd == null || mgrGet == null || mgrAll == null) {
                avisar("métodos esperados não encontrados no coreEconomias (versão incompatível?)");
                return false;
            }
            produto = achado;
            servico = svc;
            moedas = mgr;
            return true;
        } catch (Throwable t) {
            avisar("falha ao ligar com o coreEconomias: " + t);
            if (debug) {
                logger.log(Level.WARNING, "Detalhes", t);
            }
            return false;
        }
    }

    private void avisar(String msg) {
        if (!avisouEstrutura) {
            avisouEstrutura = true;
            logger.warning("[economia] " + msg + ". Vou usar Vault/PlayerPoints se existirem.");
        }
    }

    /** Procura o produto no registro estático (campo privado INSTANCES da ProductPlugin). */
    private ProductPlugin procurar() {
        try {
            Field f = ProductPlugin.class.getDeclaredField("INSTANCES");
            f.setAccessible(true);
            Object mapa = f.get(null);
            if (!(mapa instanceof Map)) {
                return null;
            }
            for (Object v : ((Map<?, ?>) mapa).values()) {
                if (v instanceof ProductPlugin) {
                    ProductPlugin pp = (ProductPlugin) v;
                    if (PRODUTO.equalsIgnoreCase(pp.getName()) && pp.isEnabled()) {
                        return pp;
                    }
                }
            }
        } catch (Throwable t) {
            avisar("não consegui ler o registro de produtos do loader (" + t + ")");
        }
        return null;
    }

    /** Os métodos de Currency só podem ser resolvidos quando existe pelo menos uma moeda carregada. */
    private void resolverMoeda(Object moeda) {
        if (curId != null && curFormat != null && curUnit != null && curPlural != null) {
            return;
        }
        Method[] cm = moeda.getClass().getMethods();
        curId = metodo(cm, "getId", 0, null);
        curFormat = metodo(cm, "format", 1, double.class);
        curUnit = metodo(cm, "unit", 1, double.class);
        curPlural = metodo(cm, "getPlural", 0, null);
    }

    /** Primeiro método, na ordem dos nomes, com esse número de parâmetros e UUID como primeiro. */
    private static Method metodoNomes(Method[] metodos, String[] nomes, int params, Class<?> primeiro, boolean comRetorno) {
        for (String nome : nomes) {
            for (Method m : metodos) {
                if (!m.getName().equals(nome) || m.getParameterTypes().length != params
                        || m.getParameterTypes()[0] != primeiro) {
                    continue;
                }
                if (comRetorno && m.getReturnType() == void.class) {
                    continue;
                }
                if (!comRetorno && m.getParameterTypes()[params - 1] != double.class) {
                    continue;
                }
                return m;
            }
        }
        return null;
    }

    private void avisarCobranca(Method[] sm) {
        if (avisouCobranca) {
            return;
        }
        avisouCobranca = true;
        StringBuilder sb = new StringBuilder();
        for (Method m : sm) {
            if (m.getDeclaringClass() == Object.class) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(m.getName()).append('(');
            Class<?>[] t = m.getParameterTypes();
            for (int i = 0; i < t.length; i++) {
                sb.append(i > 0 ? "," : "").append(t[i].getSimpleName());
            }
            sb.append(")->").append(m.getReturnType().getSimpleName());
        }
        logger.warning("[economia] Não achei como consultar saldo/cobrar no coreEconomias; a picareta não vai cobrar nas moedas dele. "
                + "Métodos do serviço: " + sb);
    }

    private static Object semArgumentos(Object alvo, String nome) throws Exception {
        Method m = alvo.getClass().getMethod(nome);
        return m.invoke(alvo);
    }

    private static Method metodo(Method[] metodos, String nome, int params, Class<?> primeiro) {
        for (Method m : metodos) {
            if (!m.getName().equals(nome) || m.getParameterTypes().length != params) {
                continue;
            }
            if (primeiro != null && m.getParameterTypes()[0] != primeiro) {
                continue;
            }
            return m;
        }
        return null;
    }

    // ------------------------------------------------------------------ moedas

    /** Ids (minúsculos) de todas as moedas do coreEconomias. Vazio se ele não estiver pronto. */
    public List<String> idsMoedas() {
        List<String> ids = new ArrayList<String>();
        if (!pronto()) {
            return ids;
        }
        try {
            Collection<?> todas = (Collection<?>) mgrAll.invoke(moedas);
            if (todas != null) {
                for (Object c : todas) {
                    resolverMoeda(c);
                    if (curId != null) {
                        ids.add(String.valueOf(curId.invoke(c)).toLowerCase(Locale.ROOT));
                    }
                }
            }
        } catch (Throwable t) {
            registrarErro(t);
        }
        return ids;
    }

    /** Objeto Currency do coreEconomias, ou {@code null}. Sempre buscado de novo: o menu do coreEconomias pode recriar. */
    public Object moeda(String id) {
        if (!pronto()) {
            return null;
        }
        try {
            return mgrGet.invoke(moedas, id);
        } catch (Throwable t) {
            registrarErro(t);
            return null;
        }
    }

    public boolean adicionar(UUID jogador, Object moeda, double valor) {
        try {
            return Boolean.TRUE.equals(svcAdd.invoke(servico, jogador, moeda, valor));
        } catch (Throwable t) {
            registrarErro(t);
            return false;
        }
    }

    /** {@code true} se o coreEconomias expõe saldo e remoção (precisa de {@link #pronto()}). */
    public boolean podeCobrar() {
        return pronto() && svcRemove != null && svcGet != null;
    }

    public double saldo(UUID jogador, Object moeda) {
        try {
            Object r = svcGet.invoke(servico, jogador, moeda);
            return r instanceof Number ? ((Number) r).doubleValue() : 0D;
        } catch (Throwable t) {
            registrarErro(t);
            return 0D;
        }
    }

    public boolean remover(UUID jogador, Object moeda, double valor) {
        try {
            Object r = svcRemove.invoke(servico, jogador, moeda, valor);
            return r == null || !Boolean.FALSE.equals(r);
        } catch (Throwable t) {
            registrarErro(t);
            return false;
        }
    }

    public String formatar(Object moeda, double valor) {
        try {
            resolverMoeda(moeda);
            String v = String.valueOf(curFormat.invoke(moeda, valor));
            String unidade = String.valueOf(curUnit.invoke(moeda, valor));
            return v + " " + unidade;
        } catch (Throwable t) {
            return String.valueOf(valor);
        }
    }

    public String plural(Object moeda) {
        try {
            resolverMoeda(moeda);
            return String.valueOf(curPlural.invoke(moeda));
        } catch (Throwable t) {
            return "";
        }
    }

    private void registrarErro(Throwable t) {
        if (debug) {
            logger.log(Level.WARNING, "[economia] erro ao falar com o coreEconomias", t);
        }
    }
}
