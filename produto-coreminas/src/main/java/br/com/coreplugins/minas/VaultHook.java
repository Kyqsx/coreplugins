package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;

/**
 * Ligação opcional com o Vault, por reflexão (sem dependência de compilação).
 * A busca é preguiçosa porque o plugin de economia pode registrar o serviço depois de nós.
 */
final class VaultHook {

    private Object economia;
    private Method deposito;
    private long proximaBusca;

    /** Deposita o valor. Devolve false se não há economia ou se o depósito falhou. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    boolean depositar(Player jogador, double valor) {
        if (!resolver()) {
            return false;
        }
        try {
            Object resposta = deposito.invoke(economia, jogador, valor);
            return sucesso(resposta);
        } catch (Throwable t) {
            economia = null;
            return false;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private boolean resolver() {
        if (economia != null) {
            return true;
        }
        long agora = System.currentTimeMillis();
        if (agora < proximaBusca) {
            return false;
        }
        proximaBusca = agora + 10000L;
        try {
            if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
                return false;
            }
            Class<?> tipo = Class.forName("net.milkbowl.vault.economy.Economy", true, VaultHook.class.getClassLoader());
            RegisteredServiceProvider rsp = Bukkit.getServicesManager().getRegistration((Class) tipo);
            if (rsp == null) {
                return false;
            }
            economia = rsp.getProvider();
            deposito = tipo.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            return economia != null;
        } catch (Throwable t) {
            economia = null;
            return false;
        }
    }

    private boolean sucesso(Object resposta) {
        if (resposta == null) {
            return true;
        }
        try {
            Method m = resposta.getClass().getMethod("transactionSuccess");
            return Boolean.TRUE.equals(m.invoke(resposta));
        } catch (Throwable t) {
            return true;
        }
    }
}
