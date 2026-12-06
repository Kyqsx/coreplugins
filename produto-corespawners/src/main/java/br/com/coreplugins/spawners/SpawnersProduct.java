package br.com.coreplugins.spawners;

import br.com.coreplugins.api.ProductPlugin;
import br.com.coreplugins.spawners.command.SpawnersCommand;
import br.com.coreplugins.spawners.economy.EconomyManager;
import br.com.coreplugins.spawners.listener.BlockListener;
import br.com.coreplugins.spawners.listener.MobListener;
import br.com.coreplugins.spawners.listener.WorldListener;
import br.com.coreplugins.spawners.manager.BonusManager;
import br.com.coreplugins.spawners.manager.BoosterManager;
import br.com.coreplugins.spawners.manager.HologramManager;
import br.com.coreplugins.spawners.manager.LimitManager;
import br.com.coreplugins.spawners.manager.SpawnerManager;
import br.com.coreplugins.spawners.manager.StatsManager;
import br.com.coreplugins.spawners.manager.TypeManager;
import br.com.coreplugins.spawners.menu.MenuManager;
import br.com.coreplugins.spawners.model.PlayerStats;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.placeholder.PapiHook;
import br.com.coreplugins.spawners.service.DropService;
import br.com.coreplugins.spawners.service.UpgradeService;
import br.com.coreplugins.spawners.storage.Database;
import br.com.coreplugins.spawners.util.Amounts;
import br.com.coreplugins.spawners.util.BuildInfo;
import br.com.coreplugins.spawners.util.Items;
import br.com.coreplugins.spawners.util.RecentErrors;
import br.com.coreplugins.spawners.util.Text;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

public final class SpawnersProduct extends ProductPlugin {
   private final List<BukkitTask> tasks = new ArrayList();
   private Messages messages;
   private TypeManager types;
   private EconomyManager economy;
   private BonusManager bonus;
   private BoosterManager boosters;
   private HologramManager holograms;
   private SpawnerManager spawners;
   private DropService drops;
   private UpgradeService upgrades;
   private MenuManager menus;
   private Database database;
   private StatsManager stats;
   private LimitManager limits;
   private ThreadPoolExecutor dbExecutor;
   private volatile boolean disabled;
   private boolean started;
   private boolean papiRegistered;
   private final RecentErrors recentErrors = new RecentErrors(15);
   private BuildInfo buildInfo;
   private long startedAt;
   private volatile long lastFlushAt;
   private volatile long lastFlushMs;
   private volatile int lastFlushItems;
   private volatile String lastFlushError;

   public void onEnable() {
      if (!this.isLoadedByLoader()) {
         this.getLogger().severe("Este plugin precisa do corePlugins.");
      } else {
         this.getLogger().addHandler(this.recentErrors);
         this.buildInfo = BuildInfo.read(this.getClass(), this.getResource("build.properties"));
         this.getLogger().info("Build " + this.buildInfo.version + " (compilado em " + this.buildInfo.built + ") - jar " + this.buildInfo.jarName + " [" + this.buildInfo.jarSha + "]");
         this.saveDefaultConfig();
         this.tasks.add(Bukkit.getScheduler().runTaskLater(this.getLoader(), new Runnable() {
            public void run() {
               SpawnersProduct.this.start();
            }
         }, 1L));
      }
   }

   private void start() {
      if (!this.disabled) {
         try {
            this.messages = new Messages(this);
            this.types = new TypeManager(this);
            this.types.load();
            this.economy = new EconomyManager(this);
            this.economy.reload(YamlConfiguration.loadConfiguration(new File(this.getDataFolder(), "economies.yml")));
            this.economy.rescan();
            this.bonus = new BonusManager(this);
            this.bonus.load();
            this.boosters = new BoosterManager(this);
            this.boosters.load();
            this.holograms = new HologramManager(this);
            this.spawners = new SpawnerManager(this);
            this.drops = new DropService(this);
            this.upgrades = new UpgradeService(this);
            ConfigurationSection db = this.getConfig().getConfigurationSection("database");
            if (db == null) {
               throw new IllegalStateException("Seção 'database' ausente no config.yml");
            }

            this.database = new Database(this.getDataFolder(), db);
            this.database.init();
            this.spawners.load(this.database.loadAll());
            this.stats = new StatsManager(this);
            this.stats.load(this.database.loadStats());
            this.limits = new LimitManager(this);
            this.dbExecutor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue(), new ThreadFactory() {
               public Thread newThread(Runnable r) {
                  Thread t = new Thread(r, "coreSpawners-db");
                  t.setDaemon(true);
                  return t;
               }
            });
            this.menus = new MenuManager(this);
            this.registerEvents(this.menus);
            this.registerEvents(new BlockListener(this));
            this.registerEvents(new MobListener(this));
            this.registerEvents(new WorldListener(this));
            if (this.getCommand("spawners") != null) {
               SpawnersCommand cmd = new SpawnersCommand(this);
               this.getCommand("spawners").setExecutor(cmd);
               this.getCommand("spawners").setTabCompleter(cmd);
            }
         } catch (Exception e) {
            this.getLogger().log(Level.SEVERE, "Falha ao iniciar o coreSpawners.", e);
            return;
         }

         this.started = true;
         this.startedAt = System.currentTimeMillis();
         this.stats.refresh();
         this.tryPapi();
         this.tasks.add(Bukkit.getScheduler().runTaskTimer(this.getLoader(), new Runnable() {
            public void run() {
               SpawnersProduct.this.spawners.tick();
            }
         }, 20L, 20L));
         long saveTicks = (long)Math.max(5, this.getConfig().getInt("save-interval-seconds", 30)) * 20L;
         this.tasks.add(Bukkit.getScheduler().runTaskTimer(this.getLoader(), new Runnable() {
            public void run() {
               SpawnersProduct.this.flush(false);
            }
         }, saveTicks, saveTicks));
         this.tasks.add(Bukkit.getScheduler().runTaskTimer(this.getLoader(), new Runnable() {
            public void run() {
               SpawnersProduct.this.economy.rescan();
               SpawnersProduct.this.tryPapi();
            }
         }, 40L, 100L));
         long rankTicks = (long)Math.max(1, this.getConfig().getInt("ranking.refresh-seconds", 10)) * 20L;
         this.tasks.add(Bukkit.getScheduler().runTaskTimer(this.getLoader(), new Runnable() {
            public void run() {
               SpawnersProduct.this.stats.refresh();
            }
         }, rankTicks, rankTicks));
         this.tasks.add(Bukkit.getScheduler().runTaskLater(this.getLoader(), new Runnable() {
            public void run() {
               SpawnersProduct.this.types.validateEconomies(SpawnersProduct.this.economy);
            }
         }, 200L));
         this.tasks.add(Bukkit.getScheduler().runTaskLater(this.getLoader(), new Runnable() {
            public void run() {
               SpawnersProduct.this.spawners.refreshAllLoaded();
            }
         }, 5L));
         this.getLogger().info(this.types.all().size() + " tipo(s) de gerador e " + this.spawners.count() + " gerador(es) carregado(s).");
      }
   }

   private void tryPapi() {
      if (!this.papiRegistered && Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
         try {
            if (PapiHook.register(this)) {
               this.papiRegistered = true;
               this.getLogger().info("Placeholders do PlaceholderAPI registrados (%corespawners_...%).");
            }
         } catch (Throwable t) {
            this.papiRegistered = true;
            this.getLogger().log(Level.WARNING, "Não foi possível registrar os placeholders do PlaceholderAPI.", t);
         }

      }
   }

   private void flush(boolean sync) {
      if (this.started && this.spawners != null && this.database != null) {
         final List<Spawner> snaps = this.spawners.drainDirty();
         final List<Long> del = this.spawners.drainDeleted();
         final List<PlayerStats> statSnaps = this.stats.drainDirty();
         if (!snaps.isEmpty() || !del.isEmpty() || !statSnaps.isEmpty()) {
            Runnable job = new Runnable() {
               public void run() {
                  long t0 = System.currentTimeMillis();

                  try {
                     SpawnersProduct.this.database.write(snaps, del, statSnaps);
                     SpawnersProduct.this.lastFlushError = null;
                     SpawnersProduct.this.lastFlushMs = System.currentTimeMillis() - t0;
                     SpawnersProduct.this.lastFlushItems = snaps.size() + del.size() + statSnaps.size();
                     SpawnersProduct.this.lastFlushAt = System.currentTimeMillis();
                  } catch (Exception var6) {
                     SpawnersProduct.this.lastFlushError = var6.getClass().getSimpleName() + (var6.getMessage() == null ? "" : ": " + var6.getMessage());
                     SpawnersProduct.this.lastFlushAt = System.currentTimeMillis();
                     SpawnersProduct.this.getLogger().log(Level.SEVERE, "Falha ao gravar os geradores; tentarei de novo.", var6);

                     try {
                        Bukkit.getScheduler().runTask(SpawnersProduct.this.getLoader(), new Runnable() {
                           public void run() {
                              SpawnersProduct.this.spawners.requeue(snaps, del);
                              SpawnersProduct.this.stats.requeue(statSnaps);
                           }
                        });
                     } catch (RuntimeException var5) {
                     }
                  }

               }
            };
            if (!sync && this.dbExecutor != null) {
               this.dbExecutor.execute(job);
            } else {
               job.run();
            }

         }
      }
   }

   public void reloadAll() {
      if (this.started) {
         this.reloadConfig();
         this.messages.reload();
         this.types.load();
         this.menus.reload();
         this.bonus.load();
         this.boosters.load();
         this.economy.reload(YamlConfiguration.loadConfiguration(new File(this.getDataFolder(), "economies.yml")));
         this.economy.rescan();
         this.types.validateEconomies(this.economy);
         this.spawners.refreshAllLoaded();
         this.stats.refresh();
      }
   }

   public void onDisable() {
      this.disabled = true;
      if (this.papiRegistered) {
         try {
            PapiHook.unregister();
         } catch (Throwable var4) {
         }

         this.papiRegistered = false;
      }

      for(BukkitTask t : this.tasks) {
         t.cancel();
      }

      this.tasks.clear();
      if (this.spawners != null) {
         this.spawners.shutdown();
      }

      if (this.dbExecutor != null) {
         this.dbExecutor.shutdown();

         try {
            this.dbExecutor.awaitTermination(10L, TimeUnit.SECONDS);
         } catch (InterruptedException var3) {
            Thread.currentThread().interrupt();
         }
      }

      this.flush(true);
      if (this.database != null) {
         this.database.close();
      }

      this.getLogger().removeHandler(this.recentErrors);
   }

   public boolean canAccess(Player p, Spawner s) {
      return s.owner.equals(p.getUniqueId()) || s.isFriend(p.getUniqueId()) || s.isPublic || p.hasPermission("corespawners.admin");
   }

   public boolean perm(Player p, String action) {
      if (p.hasPermission("corespawners." + action)) {
         return true;
      } else {
         this.messages().send(p, "general.no-permission", Text.vars("permission", "corespawners." + action));
         return false;
      }
   }

   public boolean canManage(Player p, Spawner s) {
      return s.owner.equals(p.getUniqueId()) || p.hasPermission("corespawners.admin");
   }

   public boolean eggRequired() {
      return this.getConfig().getBoolean("general.require-egg", false);
   }

   public boolean dropsEnabled(SpawnerType t) {
      return this.getConfig().getBoolean("general.drops-enabled", true) && t.dropsEnabled;
   }

   public ItemStack createItem(SpawnerType t, int stack, int amount, boolean egg) {
      boolean hasEgg = egg || !this.eggRequired();
      ItemStack it = Items.parse(t.itemMaterial, Math.max(1, amount));
      if (hasEgg) {
         Items.spawnerType(it, t.entity);
      }

      Items.decorate(it, t.itemName, t.itemLore, Text.vars("stack", Amounts.number((double)stack), "type", Text.color(t.display), "entity", Text.color(t.entityName)), false);
      return Items.withMark(this.getLoader(), it, t.id, stack, hasEgg);
   }

   public Messages messages() {
      return this.messages;
   }

   public TypeManager types() {
      return this.types;
   }

   public EconomyManager economy() {
      return this.economy;
   }

   public BonusManager bonus() {
      return this.bonus;
   }

   public BoosterManager boosters() {
      return this.boosters;
   }

   public HologramManager holograms() {
      return this.holograms;
   }

   public SpawnerManager spawners() {
      return this.spawners;
   }

   public DropService drops() {
      return this.drops;
   }

   public UpgradeService upgrades() {
      return this.upgrades;
   }

   public MenuManager menus() {
      return this.menus;
   }

   public StatsManager stats() {
      return this.stats;
   }

   public LimitManager limits() {
      return this.limits;
   }

   public BuildInfo buildInfo() {
      return this.buildInfo;
   }

   public RecentErrors recentErrors() {
      return this.recentErrors;
   }

   public Database database() {
      return this.database;
   }

   public long startedAt() {
      return this.startedAt;
   }

   public boolean papiRegistered() {
      return this.papiRegistered;
   }

   public long lastFlushAt() {
      return this.lastFlushAt;
   }

   public long lastFlushMs() {
      return this.lastFlushMs;
   }

   public int lastFlushItems() {
      return this.lastFlushItems;
   }

   public String lastFlushError() {
      return this.lastFlushError;
   }

   public int dbQueued() {
      return this.dbExecutor == null ? 0 : this.dbExecutor.getQueue().size();
   }

   public int dbActive() {
      return this.dbExecutor == null ? 0 : this.dbExecutor.getActiveCount();
   }
}
