package br.com.coreplugins.minas.economia;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/** PlayerPoints por reflexão (sem dependência de compilação). Pontos são inteiros: o pagamento arredonda para baixo. */
public final class PlayerPointsProvedor implements Provedor {

    private Object api() {
        try {
            Plugin pl = Bukkit.getPluginManager().getPlugin("PlayerPoints");
            if (pl == null || !pl.isEnabled()) {
                return null;
            }
            return pl.getClass().getMethod("getAPI").invoke(pl);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method achar(Object api, String nome, int params) {
        for (Method m : api.getClass().getMethods()) {
            if (m.getName().equals(nome) && m.getParameterTypes().length == params) {
                return m;
            }
        }
        return null;
    }

    @Override
    public String id() {
        return "playerpoints";
    }

    @Override
    public String origem() {
        return "PlayerPoints";
    }

    @Override
    public String nomeMoeda() {
        return "pontos";
    }

    @Override
    public boolean disponivel() {
        return api() != null;
    }

    @Override
    public boolean depositar(OfflinePlayer jogador, double valor) {
        try {
            Object api = api();
            Method dar = api == null ? null : achar(api, "give", 2);
            if (dar == null) {
                return false;
            }
            int pontos = (int) Math.floor(valor);
            return pontos <= 0 || Boolean.TRUE.equals(dar.invoke(api, jogador.getUniqueId(), pontos));
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public boolean podeCobrar() {
        Object api = api();
        return api != null && achar(api, "look", 1) != null && achar(api, "take", 2) != null;
    }

    @Override
    public double saldo(OfflinePlayer jogador) {
        try {
            Object api = api();
            Method ver = api == null ? null : achar(api, "look", 1);
            if (ver == null) {
                return 0D;
            }
            Object r = ver.invoke(api, jogador.getUniqueId());
            return r instanceof Number ? ((Number) r).doubleValue() : 0D;
        } catch (Throwable t) {
            return 0D;
        }
    }

    @Override
    public boolean sacar(OfflinePlayer jogador, double valor) {
        try {
            Object api = api();
            Method tirar = api == null ? null : achar(api, "take", 2);
            if (tirar == null) {
                return false;
            }
            int pontos = (int) Math.ceil(valor);
            return pontos <= 0 || Boolean.TRUE.equals(tirar.invoke(api, jogador.getUniqueId(), pontos));
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public String formatar(double valor) {
        return String.format(java.util.Locale.ROOT, "%d pontos", (long) Math.floor(valor));
    }
}
