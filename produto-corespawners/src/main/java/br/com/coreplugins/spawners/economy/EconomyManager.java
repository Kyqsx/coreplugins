package br.com.coreplugins.spawners.economy;

import br.com.coreplugins.spawners.SpawnersProduct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

public final class EconomyManager {
   private final SpawnersProduct plugin;
   private final CoreEconomiasLink core;
   private final Map<String, EconomyProvider> names = new LinkedHashMap();
   private final List<EconomyProvider> list = new ArrayList();
   private final Map<String, String> aliasConfig = new HashMap();
   private final List<CommandProvider> customs = new ArrayList();
   private boolean autoDetect = true;
   private String defaultName = "auto";
   private VaultProvider vault;
   private PlayerPointsProvider points;
   private String lastSummary = "";

   public EconomyManager(SpawnersProduct plugin) {
      this.plugin = plugin;
      this.core = new CoreEconomiasLink(plugin.getLogger(), plugin.getConfig().getBoolean("debug-mode", false));
   }

   public void reload(YamlConfiguration cfg) {
      this.autoDetect = cfg.getBoolean("auto-detect", true);
      this.defaultName = cfg.getString("default", "auto").trim().toLowerCase(Locale.ROOT);
      this.aliasConfig.clear();
      ConfigurationSection al = cfg.getConfigurationSection("aliases");
      if (al != null) {
         for(String key : al.getKeys(false)) {
            String target = al.getString(key);
            if (target != null && !target.trim().isEmpty()) {
               this.aliasConfig.put(key.toLowerCase(Locale.ROOT), target.trim().toLowerCase(Locale.ROOT));
            }
         }
      }

      this.customs.clear();
      ConfigurationSection cs = cfg.getConfigurationSection("custom");
      if (cs != null) {
         for(String key : cs.getKeys(false)) {
            ConfigurationSection c = cs.getConfigurationSection(key);
            if (c != null) {
               this.customs.add(new CommandProvider(key, c.getString("display", key), c.getString("balance-placeholder", ""), c.getString("give-command", ""), c.getString("take-command", "")));
            }
         }
      }

      this.lastSummary = "";
   }

   public void rescan() {
      Map<String, EconomyProvider> found = new LinkedHashMap();
      List<EconomyProvider> canonical = new ArrayList();
      if (this.autoDetect) {
         for(String id : this.core.currencyIds()) {
            EconomyProvider existing = this.names.get(id);
            EconomyProvider p = (EconomyProvider)(existing instanceof CoreCurrencyProvider ? existing : new CoreCurrencyProvider(this.core, id));
            found.put(id, p);
            canonical.add(p);
         }

         if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            try {
               if (this.vault == null) {
                  this.vault = new VaultProvider();
               }

               if (this.vault.isAvailable()) {
                  add(found, canonical, this.vault, "vault", "money");
               }
            } catch (Throwable t) {
               this.plugin.getLogger().warning("[economia] Vault presente, mas não foi possível usá-lo: " + t);
            }
         }

         if (Bukkit.getPluginManager().isPluginEnabled("PlayerPoints")) {
            if (this.points == null) {
               this.points = new PlayerPointsProvider();
            }

            if (this.points.isAvailable()) {
               add(found, canonical, this.points, "playerpoints", "points");
            }
         }
      }

      for(CommandProvider cp : this.customs) {
         add(found, canonical, cp, cp.id());
      }

      this.names.clear();
      this.names.putAll(found);
      this.list.clear();
      this.list.addAll(canonical);
      String summary = this.summary();
      if (!summary.equals(this.lastSummary)) {
         this.lastSummary = summary;
         if (this.list.isEmpty()) {
            this.plugin.getLogger().warning("[economia] Nenhuma economia detectada ainda (coreEconomias, Vault ou PlayerPoints).");
         } else {
            this.plugin.getLogger().info("[economia] Detectadas: " + summary);
         }
      }

   }

   private static void add(Map<String, EconomyProvider> found, List<EconomyProvider> canonical, EconomyProvider p, String... keys) {
      boolean used = false;

      for(String k : keys) {
         if (!found.containsKey(k)) {
            found.put(k, p);
            used = true;
         }
      }

      if (used && !canonical.contains(p)) {
         canonical.add(p);
      }

   }

   private String summary() {
      StringBuilder sb = new StringBuilder();

      for(EconomyProvider p : this.list) {
         if (sb.length() > 0) {
            sb.append(", ");
         }

         sb.append(p.id()).append(" (").append(p.source()).append(')');
      }

      EconomyProvider d = this.defaultProvider();
      return sb + (d == null ? "" : " | padrão: " + d.id());
   }

   public EconomyProvider get(String name) {
      if (name == null) {
         return this.defaultProvider();
      } else {
         String k = name.trim().toLowerCase(Locale.ROOT);
         return !k.isEmpty() && !k.equals("auto") && !k.equals("default") ? this.lookup(k, 0) : this.defaultProvider();
      }
   }

   private EconomyProvider lookup(String k, int depth) {
      if (depth > 4) {
         return null;
      } else {
         EconomyProvider p = this.names.get(k);
         if (p != null) {
            return p;
         } else {
            String target = this.aliasConfig.get(k);
            if (target != null && !target.equals(k)) {
               return this.lookup(target, depth + 1);
            } else {
               String[] prefixes = new String[]{"core:", "coreeconomias:", "economias-", "coreeconomias-"};

               for(String prefix : prefixes) {
                  if (k.startsWith(prefix) && k.length() > prefix.length()) {
                     return this.lookup(k.substring(prefix.length()), depth + 1);
                  }
               }

               if (this.autoDetect && this.core.ready() && this.core.currency(k) != null) {
                  EconomyProvider created = new CoreCurrencyProvider(this.core, k);
                  this.names.put(k, created);
                  this.list.add(created);
                  return created;
               } else {
                  return null;
               }
            }
         }
      }
   }

   public EconomyProvider defaultProvider() {
      if (!this.defaultName.equals("auto")) {
         EconomyProvider p = this.lookup(this.defaultName, 0);
         if (p != null) {
            return p;
         }
      }

      EconomyProvider coins = this.names.get("coins");
      if (coins instanceof CoreCurrencyProvider) {
         return coins;
      } else {
         for(EconomyProvider p : this.list) {
            if (p instanceof CoreCurrencyProvider) {
               return p;
            }
         }

         for(EconomyProvider p : this.list) {
            if (p instanceof VaultProvider) {
               return p;
            }
         }

         for(EconomyProvider p : this.list) {
            if (p instanceof PlayerPointsProvider) {
               return p;
            }
         }

         return this.list.isEmpty() ? null : this.list.get(0);
      }
   }

   public List<EconomyProvider> all() {
      return Collections.unmodifiableList(new ArrayList(this.list));
   }

   public void charge(final Player player, final EconomyProvider provider, final double amount, final Consumer<EconomyProvider.Result> done) {
      if (!provider.threadSafe()) {
         done.accept(this.safeWithdraw(provider, player, amount));
      } else {
         Bukkit.getScheduler().runTaskAsynchronously(this.plugin.getLoader(), new Runnable() {
            public void run() {
               final EconomyProvider.Result r = EconomyManager.this.safeWithdraw(provider, player, amount);

               try {
                  Bukkit.getScheduler().runTask(EconomyManager.this.plugin.getLoader(), new Runnable() {
                     public void run() {
                        done.accept(r);
                     }
                  });
               } catch (RuntimeException var3) {
                  if (r == EconomyProvider.Result.OK) {
                     EconomyManager.this.plugin.getLogger().severe("Débito de " + amount + " (" + provider.id() + ") de " + player.getName() + " feito, mas o plugin foi desligado antes de entregar o resultado.");
                  }
               }

            }
         });
      }
   }

   private EconomyProvider.Result safeWithdraw(EconomyProvider provider, OfflinePlayer player, double amount) {
      try {
         return !provider.isAvailable() ? EconomyProvider.Result.ERROR : provider.withdraw(player, amount);
      } catch (Throwable t) {
         this.plugin.getLogger().warning("[economia] erro ao cobrar em " + provider.id() + ": " + t);
         return EconomyProvider.Result.ERROR;
      }
   }

   public boolean pay(OfflinePlayer player, EconomyProvider provider, double amount) {
      try {
         return provider.isAvailable() && provider.deposit(player, amount);
      } catch (Throwable t) {
         this.plugin.getLogger().warning("[economia] erro ao pagar em " + provider.id() + ": " + t);
         return false;
      }
   }
}
