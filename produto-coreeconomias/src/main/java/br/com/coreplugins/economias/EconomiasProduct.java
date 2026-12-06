package br.com.coreplugins.economias;

import br.com.coreplugins.api.ProductPlugin;
import br.com.coreplugins.economias.command.MainCommand;
import br.com.coreplugins.economias.economy.CurrencyManager;
import br.com.coreplugins.economias.economy.EconomyService;
import br.com.coreplugins.economias.economy.TopManager;
import br.com.coreplugins.economias.hook.PapiHook;
import br.com.coreplugins.economias.hook.VaultHook;
import br.com.coreplugins.economias.listener.PlayerListener;
import br.com.coreplugins.economias.menu.MenuManager;
import br.com.coreplugins.economias.menu.TopMenu;
import br.com.coreplugins.economias.storage.Storage;
import br.com.coreplugins.economias.sync.RedisSync;
import br.com.coreplugins.economias.util.Amounts;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

public final class EconomiasProduct extends ProductPlugin {
   private final List<BukkitTask> tasks = new ArrayList<>();
   private Messages messages;
   private Storage storage;
   private CurrencyManager currencies;
   private EconomyService service;
   private TopManager top;
   private MenuManager menus;
   private TopMenu topMenu;
   private RedisSync redis;
   private Object vaultProvider;
   private Object papiExpansion;
   private volatile boolean disabled;

   public void onEnable() {
      if (!this.isLoadedByLoader()) {
         this.getLogger().severe("Este plugin precisa do corePlugins.");
      } else {
         this.saveDefaultConfig();
         this.tasks.add(Bukkit.getScheduler().runTaskLater(this.getLoader(), new Runnable() {
            public void run() {
               EconomiasProduct.this.start();
            }
         }, 1L));
      }
   }

   private void start() {
      if (!this.disabled) {
         try {
            Amounts.setSuffixes(this.getConfig().getStringList("suffixes"));
            this.messages = new Messages(this);
            ConfigurationSection db = this.getConfig().getConfigurationSection("database");
            if (db == null) {
               throw new IllegalStateException("Seção 'database' ausente no config.yml");
            }

            this.storage = new Storage(this.getLogger(), this.getDataFolder(), db);
            this.storage.init();
            this.currencies = new CurrencyManager(this);
            this.currencies.load();
            this.service = new EconomyService(this.getLogger(), this.storage, this.currencies, this.getDataFolder());
            this.top = new TopManager(this.storage, this.currencies, this.service);
            this.configureSafety(db);
            this.startRedis(db);
            this.registerEvents(new PlayerListener(this));
            this.menus = new MenuManager(this);
            this.registerEvents(this.menus);
            this.topMenu = new TopMenu(this.getLogger());
            this.registerEvents(this.topMenu);
            if (this.getCommand("economies") != null) {
               MainCommand main = new MainCommand(this);
               this.getCommand("economies").setExecutor(main);
               this.getCommand("economies").setTabCompleter(main);
            }

            this.currencies.registerAll();
         } catch (Exception e) {
            this.getLogger().log(Level.SEVERE, "Falha ao iniciar o coreEconomias.", e);
            return;
         }

         long saveTicks = (long)Math.max(5, this.getConfig().getInt("save-interval-seconds", 30)) * 20L;
         long resyncTicks = (long)Math.max(2, this.getConfig().getInt("resync-seconds", 30)) * 20L;
         long topTicks = (long)Math.max(1, this.getConfig().getInt("top-refresh-minutes", 10)) * 60L * 20L;
         this.tasks.add(Bukkit.getScheduler().runTaskTimerAsynchronously(this.getLoader(), new Runnable() {
            public void run() {
               EconomiasProduct.this.service.maintenance();
            }
         }, saveTicks, saveTicks));
         this.tasks.add(Bukkit.getScheduler().runTaskTimerAsynchronously(this.getLoader(), new Runnable() {
            public void run() {
               EconomiasProduct.this.service.resyncOnline();
            }
         }, resyncTicks, resyncTicks));
         this.tasks.add(Bukkit.getScheduler().runTaskTimerAsynchronously(this.getLoader(), new Runnable() {
            public void run() {
               EconomiasProduct.this.top.refresh();
            }
         }, 20L, topTicks));

         for(final Player p : Bukkit.getOnlinePlayers()) {
            Bukkit.getScheduler().runTaskAsynchronously(this.getLoader(), new Runnable() {
               public void run() {
                  try {
                     EconomiasProduct.this.service.load(p.getUniqueId(), p.getName());
                  } catch (Exception e) {
                     EconomiasProduct.this.getLogger().log(Level.SEVERE, "Falha ao carregar " + p.getName(), e);
                  }

               }
            });
         }

         this.hookVault();
         this.hookPlaceholderApi();
         this.getLogger().info(this.currencies.all().size() + " economia(s) carregada(s).");
      }
   }

   private void configureSafety(ConfigurationSection db) {
      boolean mysql = "MYSQL".equalsIgnoreCase(db.getString("type", "SQLITE"));
      boolean wanted = this.getConfig().getBoolean("safety.strict-debit", true);
      long timeout = this.getConfig().getLong("safety.debit-timeout-ms", 3000L);
      this.service.setStrict(mysql && wanted, timeout);
      if (mysql && !wanted) {
         this.getLogger().warning("safety.strict-debit desligado: com vários servidores no mesmo MySQL, o saldo pode ficar negativo em gasto simultâneo.");
      }

   }

   private void startRedis(ConfigurationSection db) {
      ConfigurationSection rc = this.getConfig().getConfigurationSection("redis");
      if (rc != null && rc.getBoolean("enabled", false)) {
         if (!"MYSQL".equalsIgnoreCase(db.getString("type", "SQLITE"))) {
            this.getLogger().warning("Redis ligado com SQLITE: só faz sentido com um MySQL compartilhado entre servidores.");
         }

         final EconomyService svc = this.service;
         this.redis = new RedisSync(this.getLogger(), rc, new RedisSync.Listener() {
            public void onRemoteChange(UUID player) {
               svc.onRemoteChange(player);
            }

            public void onReconnected() {
               svc.resyncOnline();
            }
         });
         this.service.setSync(this.redis);
         this.redis.start();
      }
   }

   private void hookVault() {
      if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
         try {
            this.vaultProvider = VaultHook.register(this, this.getConfig().getString("vault-currency", ""));
         } catch (Throwable t) {
            this.getLogger().log(Level.WARNING, "Não foi possível integrar com o Vault.", t);
         }

      }
   }

   private void hookPlaceholderApi() {
      if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
         try {
            this.papiExpansion = PapiHook.register(this);
         } catch (Throwable t) {
            this.getLogger().log(Level.WARNING, "Não foi possível integrar com o PlaceholderAPI.", t);
         }

      }
   }

   public void reloadAll() {
      this.reloadConfig();
      Amounts.setSuffixes(this.getConfig().getStringList("suffixes"));
      this.messages.reload();
      this.currencies.reload();
      Bukkit.getScheduler().runTaskAsynchronously(this.getLoader(), new Runnable() {
         public void run() {
            EconomiasProduct.this.top.refresh();
         }
      });
   }

   public void onDisable() {
      this.disabled = true;

      for(BukkitTask task : this.tasks) {
         task.cancel();
      }

      this.tasks.clear();
      if (this.vaultProvider != null) {
         this.getServer().getServicesManager().unregister(this.vaultProvider);
         this.vaultProvider = null;
      }

      if (this.papiExpansion != null) {
         try {
            PapiHook.unregister(this.papiExpansion);
         } catch (Throwable var3) {
         }

         this.papiExpansion = null;
      }

      if (this.currencies != null) {
         this.currencies.unregisterAll();
      }

      if (this.service != null) {
         this.service.shutdown();
      }

      if (this.redis != null) {
         this.redis.close();
         this.redis = null;
      }

      if (this.storage != null) {
         this.storage.close();
      }

   }

   public Messages getMessages() {
      return this.messages;
   }

   public CurrencyManager getCurrencies() {
      return this.currencies;
   }

   public EconomyService getService() {
      return this.service;
   }

   public TopManager getTop() {
      return this.top;
   }

   public MenuManager getMenus() {
      return this.menus;
   }

   public TopMenu getTopMenu() {
      return this.topMenu;
   }
}
