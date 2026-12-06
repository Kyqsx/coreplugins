package br.com.coreplugins.minas.economia;

import org.bukkit.OfflinePlayer;

/** Uma moeda do coreEconomias, acessada pelo id a cada chamada (acompanha recargas do coreEconomias). */
public final class CoreMoeda implements Provedor {

    private final CoreEconomiasLink link;
    private final String id;

    public CoreMoeda(CoreEconomiasLink link, String id) {
        this.link = link;
        this.id = id;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String origem() {
        return CoreEconomiasLink.PRODUTO;
    }

    @Override
    public String nomeMoeda() {
        Object c = link.moeda(id);
        if (c == null) {
            return id;
        }
        String plural = link.plural(c);
        return plural.isEmpty() ? id : plural;
    }

    @Override
    public boolean disponivel() {
        return link.pronto() && link.moeda(id) != null;
    }

    @Override
    public boolean depositar(OfflinePlayer jogador, double valor) {
        Object c = link.moeda(id);
        return c != null && link.adicionar(jogador.getUniqueId(), c, valor);
    }

    @Override
    public boolean podeCobrar() {
        return link.podeCobrar();
    }

    @Override
    public double saldo(OfflinePlayer jogador) {
        Object c = link.moeda(id);
        return c == null ? 0D : link.saldo(jogador.getUniqueId(), c);
    }

    @Override
    public boolean sacar(OfflinePlayer jogador, double valor) {
        Object c = link.moeda(id);
        return c != null && link.remover(jogador.getUniqueId(), c, valor);
    }

    @Override
    public String formatar(double valor) {
        Object c = link.moeda(id);
        return c == null ? String.valueOf(valor) : link.formatar(c, valor);
    }
}
