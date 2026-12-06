package br.com.coreplugins.minas.economia;

import org.bukkit.OfflinePlayer;

/** Uma moeda que a mina pode pagar (coreEconomias, Vault ou PlayerPoints). */
public interface Provedor {

    /** Nome canônico (minúsculo): o que fica gravado no arquivo da mina. */
    String id();

    /** Origem, para mostrar no menu (ex.: "coreEconomias"). */
    String origem();

    /** Nome da moeda para mensagens (ex.: "coins"). */
    String nomeMoeda();

    boolean disponivel();

    /** Pagamento. Sempre chamado na thread principal. */
    boolean depositar(OfflinePlayer jogador, double valor);

    /** Saldo atual do jogador (usado para cobrar, ex.: evoluir a picareta). */
    double saldo(OfflinePlayer jogador);

    /** Cobra do jogador. {@code false} se faltar saldo ou a economia não conseguir cobrar. Sempre na thread principal. */
    boolean sacar(OfflinePlayer jogador, double valor);

    /** {@code false} se esta economia não sabe consultar saldo/cobrar (então não serve para evoluir a picareta). */
    boolean podeCobrar();

    /** Valor + nome da moeda, como o plugin de economia mostraria (ex.: "1,5K coins"). */
    String formatar(double valor);
}
