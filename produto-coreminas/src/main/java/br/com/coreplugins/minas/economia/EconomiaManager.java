package br.com.coreplugins.minas.economia;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Detecta sozinho as economias do servidor e resolve o nome gravado na mina ({@code moeda: coins}) para
 * um {@link Provedor}. Ordem de preferência: moedas do coreEconomias, depois Vault, depois PlayerPoints.
 *
 * <p>A detecção se repete (o coreEconomias pode terminar de iniciar depois deste plugin, ou ganhar moedas
 * novas pelo menu dele): basta chamar {@link #rescan()} de tempos em tempos.</p>
 */
public final class EconomiaManager {

    private final Logger logger;
    private final CoreEconomiasLink core;

    private final Map<String, Provedor> nomes = new LinkedHashMap<String, Provedor>();
    private final List<Provedor> lista = new ArrayList<Provedor>();
    private VaultProvedor vault;
    private PlayerPointsProvedor pontos;
    private String ultimoResumo = "";

    public EconomiaManager(Logger logger, boolean debug) {
        this.logger = logger;
        this.core = new CoreEconomiasLink(logger, debug);
    }

    /** Refaz a lista de economias detectadas. Barato: pode ser chamado a cada poucos segundos. */
    public synchronized void rescan() {
        Map<String, Provedor> achados = new LinkedHashMap<String, Provedor>();
        List<Provedor> canonicas = new ArrayList<Provedor>();

        for (String id : core.idsMoedas()) {
            Provedor existente = nomes.get(id);
            Provedor p = existente instanceof CoreMoeda ? existente : new CoreMoeda(core, id);
            achados.put(id, p);
            canonicas.add(p);
        }
        if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            if (vault == null) {
                vault = new VaultProvedor();
            }
            if (vault.disponivel()) {
                somar(achados, canonicas, vault, "vault", "money");
            }
        }
        if (Bukkit.getPluginManager().isPluginEnabled("PlayerPoints")) {
            if (pontos == null) {
                pontos = new PlayerPointsProvedor();
            }
            if (pontos.disponivel()) {
                somar(achados, canonicas, pontos, "playerpoints", "points");
            }
        }

        nomes.clear();
        nomes.putAll(achados);
        lista.clear();
        lista.addAll(canonicas);

        String resumo = resumo();
        if (!resumo.equals(ultimoResumo)) {
            ultimoResumo = resumo;
            if (lista.isEmpty()) {
                logger.warning("[economia] Nenhuma economia detectada ainda (coreEconomias, Vault ou PlayerPoints).");
            } else {
                logger.info("[economia] Detectadas: " + resumo);
            }
        }
    }

    private static void somar(Map<String, Provedor> achados, List<Provedor> canonicas, Provedor p, String... chaves) {
        boolean usou = false;
        for (String k : chaves) {
            if (!achados.containsKey(k)) {
                achados.put(k, p);
                usou = true;
            }
        }
        if (usou && !canonicas.contains(p)) {
            canonicas.add(p);
        }
    }

    private String resumo() {
        StringBuilder sb = new StringBuilder();
        for (Provedor p : lista) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(p.id()).append(" (").append(p.origem()).append(')');
        }
        Provedor d = padrao();
        return sb + (d == null ? "" : " | padrão: " + d.id());
    }

    /** Texto para o comando /minaadmin economias. */
    public synchronized String resumoAtual() {
        return lista.isEmpty() ? "" : resumo();
    }

    // ------------------------------------------------------------------ consulta

    /** Economia pelo nome gravado na mina. "auto" (ou vazio) = economia padrão. {@code null} se não existir. */
    public synchronized Provedor get(String nome) {
        if (nome == null) {
            return padrao();
        }
        String k = nome.trim().toLowerCase(Locale.ROOT);
        if (k.isEmpty() || k.equals("auto") || k.equals("default")) {
            return padrao();
        }
        return procurar(k, 0);
    }

    private Provedor procurar(String k, int profundidade) {
        if (profundidade > 2) {
            return null;
        }
        Provedor p = nomes.get(k);
        if (p != null) {
            return p;
        }
        // formatos de outros plugins: core:coins, coreeconomias:coins, economias-coins
        String[] prefixos = {"core:", "coreeconomias:", "economias-", "coreeconomias-"};
        for (String prefixo : prefixos) {
            if (k.startsWith(prefixo) && k.length() > prefixo.length()) {
                return procurar(k.substring(prefixo.length()), profundidade + 1);
            }
        }
        // moeda criada no coreEconomias depois da última varredura
        if (core.pronto() && core.moeda(k) != null) {
            Provedor criada = new CoreMoeda(core, k);
            nomes.put(k, criada);
            lista.add(criada);
            return criada;
        }
        return null;
    }

    /** A economia usada por {@code moeda: auto}: coins do coreEconomias, senão a 1ª moeda dele, senão Vault, senão PlayerPoints. */
    public synchronized Provedor padrao() {
        Provedor coins = nomes.get("coins");
        if (coins instanceof CoreMoeda) {
            return coins;
        }
        for (Provedor p : lista) {
            if (p instanceof CoreMoeda) {
                return p;
            }
        }
        for (Provedor p : lista) {
            if (p instanceof VaultProvedor) {
                return p;
            }
        }
        for (Provedor p : lista) {
            if (p instanceof PlayerPointsProvedor) {
                return p;
            }
        }
        return lista.isEmpty() ? null : lista.get(0);
    }

    public synchronized List<Provedor> todas() {
        return Collections.unmodifiableList(new ArrayList<Provedor>(lista));
    }

    // ------------------------------------------------------------------ pagamento

    /** Paga ao jogador (sempre na thread principal). Nunca lança exceção. */
    public boolean pagar(OfflinePlayer jogador, Provedor provedor, double valor) {
        try {
            return provedor.disponivel() && provedor.depositar(jogador, valor);
        } catch (Throwable t) {
            logger.warning("[economia] erro ao pagar em " + provedor.id() + ": " + t);
            return false;
        }
    }
}
