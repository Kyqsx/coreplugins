package br.com.coreplugins.plots;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import br.com.coreplugins.api.ProductPlugin;

/**
 * Detecta sozinho a economia do servidor. Ordem (fonte: auto):
 *  1) produto coreEconomias (várias moedas), localizado pelo registro de produtos da CorePlugins e chamado por reflexão,
 *     no mesmo padrão que o coreSpawners usa;
 *  2) Vault (serviço registrado), que é o que o coreEconomias também expõe para a moeda principal.
 * A detecção é refeita a cada 5 s, porque o coreEconomias monta o serviço 1 tick depois do onEnable.
 */
public final class EconomyLink {
    private final CorePlots pl;
    private final CoreEco core;
    private final VaultEco vault;
    private String fonte = "nenhuma";

    public EconomyLink(CorePlots pl) {
        this.pl = pl;
        this.core = new CoreEco(pl);
        this.vault = new VaultEco();
    }

    public void refresh() {
        String pref = pl.getConfig().getString("economia.fonte", "auto").toLowerCase();
        String nova;
        if (pref.equals("nenhuma")) nova = "nenhuma";
        else if (!pref.equals("vault") && core.attach() && core.ready()) nova = "coreEconomias";
        else if (!pref.equals("coreeconomias") && vault.attach()) nova = "Vault";
        else nova = "nenhuma";
        if (!nova.equals(fonte)) {
            fonte = nova;
            pl.getLogger().info("Economia detectada: " + fonte
                + (fonte.equals("coreEconomias") ? " (moedas: " + core.currencies() + ")" : ""));
        }
    }

    /** Por que cada fonte foi (ou não) aceita; usado pelo /plot admin economia debug. */
    public List<String> diagnostico() {
        List<String> l = new ArrayList<String>();
        core.attach();
        l.add("coreEconomias: " + core.motivo());
        vault.attach();
        l.add("Vault: " + vault.motivo);
        l.add("fonte escolhida: " + fonte + " (economia.fonte=" + pl.getConfig().getString("economia.fonte", "auto") + ")");
        return l;
    }

    public String fonte() { return fonte; }
    public boolean ativa() { return !fonte.equals("nenhuma"); }
    public CoreEco core() { return core; }

    /** Moedas disponíveis para escolher (vazio no Vault: só existe a moeda principal). */
    public List<String> moedas() {
        return fonte.equals("coreEconomias") ? core.currencies() : new ArrayList<String>();
    }

    /** Moeda em uso: a do config ou a primeira detectada. */
    public String moeda() {
        String c = pl.getConfig().getString("economia.moeda", "");
        if (c != null && !c.isEmpty()) return c;
        List<String> l = moedas();
        return l.isEmpty() ? "" : l.get(0);
    }

    public void setMoeda(String m) {
        pl.getConfig().set("economia.moeda", m);
        pl.saveConfig();
    }

    // ---- economias escolhíveis (ex.: na venda de terrenos). Id: "core:<moeda>" ou "vault".

    /** Todas as economias detectadas agora: cada moeda do coreEconomias e o Vault (se não for só o espelho do coreEconomias). */
    public List<String> opcoes() {
        List<String> l = new ArrayList<String>();
        String pref = pl.getConfig().getString("economia.fonte", "auto").toLowerCase();
        if (pref.equals("nenhuma")) return l;
        boolean coreOk = false;
        if (!pref.equals("vault") && core.attach() && core.ready()) {
            coreOk = true;
            for (String c : core.currencies()) l.add("core:" + c);
        }
        if (!pref.equals("coreeconomias") && vault.attach()) {
            // o coreEconomias também registra a moeda principal no Vault: não repete
            boolean espelho = coreOk && vault.provider.toLowerCase(Locale.ROOT).contains("core");
            if (!espelho) l.add("vault");
        }
        return l;
    }

    /** Economia usada quando ninguém escolheu (a configurada em economia.moeda / primeira detectada). */
    public String padrao() {
        if (fonte.equals("coreEconomias")) return "core:" + moeda();
        if (fonte.equals("Vault")) return "vault";
        return "";
    }

    public boolean disponivel(String id) {
        return id == null || id.isEmpty() ? ativa() : opcoes().contains(id);
    }

    /** Nome para mostrar: a moeda, ou "Vault (plugin)". */
    public String rotulo(String id) {
        if (id == null || id.isEmpty()) id = padrao();
        if (id.startsWith("core:")) return id.substring(5);
        if (id.equals("vault")) return "Vault" + (vault.provider.isEmpty() ? "" : " (" + vault.provider + ")");
        return "-";
    }

    /** Acha uma opção pelo que o jogador digitou (id ou nome da moeda). */
    public String achar(String txt) {
        if (txt == null) return null;
        for (String o : opcoes()) {
            if (o.equalsIgnoreCase(txt) || rotulo(o).equalsIgnoreCase(txt) || (o.startsWith("core:") && o.substring(5).equalsIgnoreCase(txt))) return o;
        }
        return null;
    }

    public double saldo(OfflinePlayer p, String id) {
        if (id == null || id.isEmpty()) return saldo(p);
        if (id.startsWith("core:")) return core.balance(p, id.substring(5));
        if (id.equals("vault")) return vault.balance(p);
        return 0;
    }

    public boolean cobrar(OfflinePlayer p, double v, String id) {
        if (id == null || id.isEmpty()) return cobrar(p, v);
        if (v <= 0) return true;
        try {
            if (id.startsWith("core:")) return core.has(p, id.substring(5), v) && core.withdraw(p, id.substring(5), v);
            if (id.equals("vault")) return vault.has(p, v) && vault.withdraw(p, v);
        } catch (Throwable t) {
            pl.getLogger().warning("Falha ao cobrar: " + t);
        }
        return false;
    }

    public void pagar(OfflinePlayer p, double v, String id) {
        if (id == null || id.isEmpty()) { pagar(p, v); return; }
        if (v <= 0) return;
        try {
            if (id.startsWith("core:")) core.deposit(p, id.substring(5), v);
            else if (id.equals("vault")) vault.deposit(p, v);
        } catch (Throwable t) {
            pl.getLogger().warning("Falha ao pagar: " + t);
        }
    }

    public String fmt(double v, String id) {
        if (id == null || id.isEmpty()) return fmt(v);
        try {
            if (id.startsWith("core:")) return core.format(v, id.substring(5));
            if (id.equals("vault")) return vault.format(v);
        } catch (Throwable ignored) {
            // cai no formato simples
        }
        return String.format("%,.2f", v);
    }

    public double saldo(OfflinePlayer p) {
        if (fonte.equals("coreEconomias")) return core.balance(p, moeda());
        if (fonte.equals("Vault")) return vault.balance(p);
        return 0;
    }

    public boolean cobrar(OfflinePlayer p, double v) {
        if (v <= 0) return true;
        try {
            if (fonte.equals("coreEconomias")) return core.has(p, moeda(), v) && core.withdraw(p, moeda(), v);
            if (fonte.equals("Vault")) return vault.has(p, v) && vault.withdraw(p, v);
        } catch (Throwable t) {
            pl.getLogger().warning("Falha ao cobrar: " + t);
        }
        return false;
    }

    public void pagar(OfflinePlayer p, double v) {
        if (v <= 0) return;
        try {
            if (fonte.equals("coreEconomias")) core.deposit(p, moeda(), v);
            else if (fonte.equals("Vault")) vault.deposit(p, v);
        } catch (Throwable t) {
            pl.getLogger().warning("Falha ao pagar: " + t);
        }
    }

    public String fmt(double v) {
        try {
            if (fonte.equals("coreEconomias")) return core.format(v, moeda());
            if (fonte.equals("Vault")) return vault.format(v);
        } catch (Throwable ignored) {
            // cai no formato simples
        }
        return String.format("%,.2f", v);
    }

    // ------------------------------------------------------------------ Vault

    /** Vault por reflexão (a classe vem do plugin Vault, visível pelo loader via softdepend). */
    static final class VaultEco {
        private Object eco;
        private Method getBalance;
        private Method has;
        private Method withdraw;
        private Method deposit;
        private Method format;
        private Method success;

        String motivo = "ainda não tentou";
        String provider = "";

        boolean attach() {
            try {
                // procura o serviço pelo NOME da classe: não depende de qual classloader enxerga o Vault
                Class<?> c = null;
                for (Class<?> k : Bukkit.getServicesManager().getKnownServices()) {
                    if (k.getName().equals("net.milkbowl.vault.economy.Economy")) {
                        c = k;
                        break;
                    }
                }
                if (c == null) {
                    eco = null;
                    motivo = Bukkit.getPluginManager().getPlugin("Vault") == null
                        ? "plugin Vault não está instalado"
                        : "Vault instalado, mas nenhum plugin de economia registrou o serviço Economy";
                    return false;
                }
                @SuppressWarnings({"unchecked", "rawtypes"})
                RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration((Class) c);
                if (rsp == null) {
                    eco = null;
                    motivo = "serviço Economy conhecido, mas sem provedor registrado";
                    return false;
                }
                Object p = rsp.getProvider();
                if (p == eco && getBalance != null) return true;
                eco = p;
                getBalance = c.getMethod("getBalance", OfflinePlayer.class);
                has = c.getMethod("has", OfflinePlayer.class, double.class);
                withdraw = c.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
                deposit = c.getMethod("depositPlayer", OfflinePlayer.class, double.class);
                format = c.getMethod("format", double.class);
                success = withdraw.getReturnType().getMethod("transactionSuccess");
                provider = rsp.getPlugin().getName();
                motivo = "ok (" + provider + ")";
                return true;
            } catch (Throwable t) {
                eco = null;
                motivo = "erro ao ligar no Vault: " + t;
                return false;
            }
        }

        double balance(OfflinePlayer p) {
            try { return ((Number) getBalance.invoke(eco, p)).doubleValue(); } catch (Throwable t) { return 0; }
        }

        boolean has(OfflinePlayer p, double v) {
            try { return (Boolean) has.invoke(eco, p, v); } catch (Throwable t) { return false; }
        }

        boolean withdraw(OfflinePlayer p, double v) {
            try { return (Boolean) success.invoke(withdraw.invoke(eco, p, v)); } catch (Throwable t) { return false; }
        }

        boolean deposit(OfflinePlayer p, double v) {
            try { return (Boolean) success.invoke(deposit.invoke(eco, p, v)); } catch (Throwable t) { return false; }
        }

        String format(double v) {
            try { return String.valueOf(format.invoke(eco, v)); } catch (Throwable t) { return String.format("%,.2f", v); }
        }
    }

    // ------------------------------------------------------------ coreEconomias

    /**
     * Ponte por reflexão com o produto coreEconomias, no mesmo contrato que o coreSpawners usa (CoreEconomiasLink):
     * produto.getService() -> get(UUID, moeda), add(UUID, moeda, double), tryRemove(UUID, moeda, double) (enum OK/INSUFFICIENT);
     * produto.getCurrencies() -> all(), get(String); moeda -> getId(), format(double), unit(double), getPlural().
     */
    public static final class CoreEco {
        private final CorePlots pl;
        private Object product;
        private Object service;
        private Object manager;
        private Method svcGet;
        private Method svcAdd;
        private Method svcTryRemove;
        private Method mgrGet;
        private Method mgrAll;
        private Method curId;
        private Method curFormat;
        private Method curUnit;
        private String erro = "ainda não tentou";
        private final List<String> vistos = new ArrayList<String>();

        CoreEco(CorePlots pl) { this.pl = pl; }

        public String motivo() { return erro; }

        boolean attach() {
            Object found = findProduct("coreEconomias");
            if (found == null) {
                product = null;
                service = null;
                manager = null;
                return false;
            }
            if (found == product && service != null && manager != null) return true;
            try {
                Object svc = found.getClass().getMethod("getService").invoke(found);
                Object mgr = found.getClass().getMethod("getCurrencies").invoke(found);
                if (svc == null || mgr == null) {
                    erro = "coreEconomias ainda não montou o serviço/moedas (tenta de novo em 5 s)";
                    return false;
                }
                Method[] sm = svc.getClass().getMethods();
                svcGet = method(sm, "get", 2, UUID.class);
                svcAdd = method(sm, "add", 3, UUID.class);
                svcTryRemove = method(sm, "tryRemove", 3, UUID.class);
                Method[] mm = mgr.getClass().getMethods();
                mgrGet = method(mm, "get", 1, String.class);
                mgrAll = method(mm, "all", 0, null);
                if (svcGet == null || svcAdd == null || svcTryRemove == null || mgrGet == null || mgrAll == null) {
                    erro = "métodos esperados não encontrados no coreEconomias (versão incompatível?)";
                    return false;
                }
                product = found;
                service = svc;
                manager = mgr;
                erro = "ok";
                return true;
            } catch (Throwable t) {
                erro = "falha ao ligar com o coreEconomias: " + t;
                return false;
            }
        }

        private Object findProduct(String name) {
            vistos.clear();
            try {
                java.lang.reflect.Field f = ProductPlugin.class.getDeclaredField("INSTANCES");
                f.setAccessible(true);
                Object v = f.get(null);
                if (!(v instanceof Map)) {
                    erro = "registro de produtos (INSTANCES) não é um Map";
                    return null;
                }
                Object found = null;
                for (Object o : new ArrayList<Object>(((Map<?, ?>) v).values())) {
                    if (o instanceof ProductPlugin) {
                        ProductPlugin pp = (ProductPlugin) o;
                        vistos.add(pp.getName() + (pp.isEnabled() ? "" : " (desligado)"));
                        if (found == null && pp.getName().equalsIgnoreCase(name) && pp.isEnabled()) found = pp;
                    }
                }
                if (found == null) erro = "produto '" + name + "' não está entre os produtos ativos: " + vistos;
                return found;
            } catch (Throwable t) {
                erro = "não consegui ler o registro de produtos do loader: " + t;
                return null;
            }
        }

        private static Method method(Method[] ms, String name, int params, Class<?> first) {
            for (Method m : ms) {
                if (m.getName().equals(name) && m.getParameterTypes().length == params
                    && (first == null || m.getParameterTypes()[0] == first)) return m;
            }
            return null;
        }

        /** Pronto = serviço e moedas ligados e pelo menos uma moeda existente. */
        boolean ready() {
            return service != null && manager != null && !currencies().isEmpty();
        }

        public List<String> currencies() {
            List<String> ids = new ArrayList<String>();
            if (service == null || manager == null) return ids;
            try {
                Object all = mgrAll.invoke(manager);
                if (all instanceof Collection) {
                    for (Object c : (Collection<?>) all) {
                        ensureCur(c);
                        if (curId != null) ids.add(String.valueOf(curId.invoke(c)).toLowerCase(Locale.ROOT));
                    }
                }
            } catch (Throwable t) {
                pl.getLogger().fine("coreEconomias.all falhou: " + t);
            }
            return ids;
        }

        private void ensureCur(Object c) {
            if (curId != null && curFormat != null && curUnit != null) return;
            Method[] cm = c.getClass().getMethods();
            curId = method(cm, "getId", 0, null);
            curFormat = method(cm, "format", 1, double.class);
            curUnit = method(cm, "unit", 1, double.class);
        }

        private Object currency(String id) {
            if (service == null || manager == null || id == null || id.isEmpty()) return null;
            try {
                return mgrGet.invoke(manager, id);
            } catch (Throwable t) {
                return null;
            }
        }

        public double balance(OfflinePlayer p, String cur) {
            Object c = currency(cur);
            if (c == null) return 0;
            try {
                Object r = svcGet.invoke(service, p.getUniqueId(), c);
                return r instanceof Number ? ((Number) r).doubleValue() : 0;
            } catch (Throwable t) {
                return 0;
            }
        }

        public boolean has(OfflinePlayer p, String cur, double v) {
            return balance(p, cur) >= v;
        }

        public boolean withdraw(OfflinePlayer p, String cur, double v) {
            Object c = currency(cur);
            if (c == null) return false;
            try {
                Object r = svcTryRemove.invoke(service, p.getUniqueId(), c, v);
                return r instanceof Enum && "OK".equals(((Enum<?>) r).name());
            } catch (Throwable t) {
                return false;
            }
        }

        public boolean deposit(OfflinePlayer p, String cur, double v) {
            Object c = currency(cur);
            if (c == null) return false;
            try {
                return Boolean.TRUE.equals(svcAdd.invoke(service, p.getUniqueId(), c, v));
            } catch (Throwable t) {
                return false;
            }
        }

        public String format(double v, String cur) {
            Object c = currency(cur);
            if (c == null) return String.format("%,.2f", v);
            try {
                ensureCur(c);
                return String.valueOf(curFormat.invoke(c, v)) + " " + String.valueOf(curUnit.invoke(c, v));
            } catch (Throwable t) {
                return String.format("%,.2f", v);
            }
        }

        /** Texto de diagnóstico: o que o produto expõe de fato. */
        public List<String> debug() {
            List<String> l = new ArrayList<String>();
            l.add("produtos ativos no loader: " + vistos);
            if (product == null) {
                l.add("coreEconomias não ligado: " + erro);
                return l;
            }
            l.add("service: " + service.getClass().getName() + " | currencies: " + manager.getClass().getName());
            l.add("moedas detectadas: " + currencies());
            return l;
        }
    }
}
