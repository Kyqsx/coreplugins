package br.com.coreplugins.minas.economia;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;

/**
 * Economia principal do Vault, por reflexão (sem dependência de compilação). Os plugins de economia do
 * Vault não garantem thread-safety, então tudo roda na thread principal.
 */
public final class VaultProvedor implements Provedor {

    private Object economia;
    private Method deposito;
    private Method formato;
    private Method nomePlural;
    private Method nomeEconomia;
    private Method saldoMetodo;
    private Method retirada;
    private long proximaBusca;

    @SuppressWarnings({"unchecked", "rawtypes"})
    private boolean resolver() {
        if (economia != null) {
            return true;
        }
        long agora = System.currentTimeMillis();
        if (agora < proximaBusca) {
            return false;
        }
        proximaBusca = agora + 5000L;
        try {
            if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
                return false;
            }
            Class<?> tipo = Class.forName("net.milkbowl.vault.economy.Economy", true, VaultProvedor.class.getClassLoader());
            RegisteredServiceProvider rsp = Bukkit.getServicesManager().getRegistration((Class) tipo);
            if (rsp == null) {
                return false;
            }
            Object provedor = rsp.getProvider();
            if (provedor == null) {
                return false;
            }
            deposito = tipo.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            formato = tipo.getMethod("format", double.class);
            nomePlural = tipo.getMethod("currencyNamePlural");
            nomeEconomia = tipo.getMethod("getName");
            try {
                saldoMetodo = tipo.getMethod("getBalance", OfflinePlayer.class);
                retirada = tipo.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            } catch (Throwable ignorado) {
                saldoMetodo = null;
                retirada = null;
            }
            economia = provedor;
            return true;
        } catch (Throwable t) {
            economia = null;
            return false;
        }
    }

    @Override
    public String id() {
        return "vault";
    }

    @Override
    public String origem() {
        if (!resolver()) {
            return "Vault";
        }
        try {
            return "Vault (" + nomeEconomia.invoke(economia) + ")";
        } catch (Throwable t) {
            return "Vault";
        }
    }

    @Override
    public String nomeMoeda() {
        if (resolver()) {
            try {
                Object n = nomePlural.invoke(economia);
                if (n != null && !String.valueOf(n).isEmpty()) {
                    return String.valueOf(n);
                }
            } catch (Throwable ignored) {
                // usa o nome padrão
            }
        }
        return "dinheiro";
    }

    @Override
    public boolean disponivel() {
        return resolver();
    }

    @Override
    public boolean depositar(OfflinePlayer jogador, double valor) {
        if (!resolver()) {
            return false;
        }
        try {
            Object resposta = deposito.invoke(economia, jogador, valor);
            if (resposta == null) {
                return true;
            }
            Method ok = resposta.getClass().getMethod("transactionSuccess");
            return Boolean.TRUE.equals(ok.invoke(resposta));
        } catch (Throwable t) {
            economia = null;
            return false;
        }
    }

    @Override
    public boolean podeCobrar() {
        return resolver() && saldoMetodo != null && retirada != null;
    }

    @Override
    public double saldo(OfflinePlayer jogador) {
        if (!podeCobrar()) {
            return 0D;
        }
        try {
            Object r = saldoMetodo.invoke(economia, jogador);
            return r instanceof Number ? ((Number) r).doubleValue() : 0D;
        } catch (Throwable t) {
            economia = null;
            return 0D;
        }
    }

    @Override
    public boolean sacar(OfflinePlayer jogador, double valor) {
        if (!podeCobrar()) {
            return false;
        }
        try {
            Object resposta = retirada.invoke(economia, jogador, valor);
            if (resposta == null) {
                return true;
            }
            Method ok = resposta.getClass().getMethod("transactionSuccess");
            return Boolean.TRUE.equals(ok.invoke(resposta));
        } catch (Throwable t) {
            economia = null;
            return false;
        }
    }

    @Override
    public String formatar(double valor) {
        if (resolver()) {
            try {
                return String.valueOf(formato.invoke(economia, valor));
            } catch (Throwable ignored) {
                // cai para o formato simples
            }
        }
        return String.valueOf(valor);
    }
}
