package br.com.coreplugins.spawners.manager;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.economy.EconomyProvider;
import br.com.coreplugins.spawners.model.PlayerStats;
import br.com.coreplugins.spawners.model.Spawner;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class StatsManager {
   public static final String STACK = "stack";
   public static final String KILLS = "kills";
   public static final String SALES = "sales";
   private final SpawnersProduct plugin;
   private final Map<UUID, PlayerStats> stats = new ConcurrentHashMap();
   private volatile Snapshot snapshot = new Snapshot(Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), Collections.emptyMap(), "");

   public StatsManager(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public void load(List<PlayerStats> all) {
      for(PlayerStats s : all) {
         this.stats.put(s.id, s);
      }

   }

   public PlayerStats of(UUID id) {
      return this.stats.get(id);
   }

   private PlayerStats getOrCreate(Player p) {
      PlayerStats s = this.stats.get(p.getUniqueId());
      if (s == null) {
         s = new PlayerStats(p.getUniqueId(), p.getName());
         s.dirty = true;
         this.stats.put(p.getUniqueId(), s);
      }

      s.name(p.getName());
      return s;
   }

   public void addKills(Player p, long n) {
      if (p != null && n > 0L) {
         this.getOrCreate(p).addKills(n);
      }

   }

   public void addSale(Player p, long items, Map<EconomyProvider, Double> paid) {
      if (p != null) {
         PlayerStats s = this.getOrCreate(p);
         boolean first = true;

         for(Map.Entry<EconomyProvider, Double> e : paid.entrySet()) {
            s.addSold(first ? items : 0L, e.getKey().id(), e.getValue());
            first = false;
         }

         if (paid.isEmpty()) {
            s.addSold(items, (String)null, (double)0.0F);
         }

      }
   }

   public List<PlayerStats> drainDirty() {
      List<PlayerStats> out = new ArrayList();

      for(PlayerStats s : this.stats.values()) {
         if (s.dirty) {
            s.dirty = false;
            out.add(s.snapshot());
         }
      }

      return out;
   }

   public void requeue(List<PlayerStats> snaps) {
      for(PlayerStats snap : snaps) {
         PlayerStats s = this.stats.get(snap.id);
         if (s != null) {
            s.dirty = true;
         }
      }

   }

   public int dirtyCount() {
      int n = 0;

      for(PlayerStats s : this.stats.values()) {
         if (s.dirty) {
            ++n;
         }
      }

      return n;
   }

   public int players() {
      return this.stats.size();
   }

   public String salesCurrency() {
      String c = this.plugin.getConfig().getString("ranking.sales-currency", "auto").trim();
      EconomyProvider ep = null;
      if (this.plugin.economy() != null) {
         ep = !c.isEmpty() && !c.equalsIgnoreCase("auto") ? this.plugin.economy().get(c) : this.plugin.economy().defaultProvider();
      }

      if (ep != null) {
         return ep.id();
      } else {
         return c.equalsIgnoreCase("auto") ? "" : c.toLowerCase(Locale.ROOT);
      }
   }

   public int size() {
      return Math.max(1, Math.min(100, this.plugin.getConfig().getInt("ranking.size", 10)));
   }

   public void refresh() {
      Map<UUID, Owned> owners = new HashMap();
      Map<UUID, String> names = new HashMap();

      for(Spawner s : this.plugin.spawners().all()) {
         Owned o = (Owned)owners.get(s.owner);
         if (o == null) {
            o = new Owned();
            owners.put(s.owner, o);
         }

         o.stack += (long)s.stack;
         ++o.blocks;
         o.drops += s.totalDrops();
         if (s.ownerName != null) {
            names.put(s.owner, s.ownerName);
         }
      }

      String currency = this.salesCurrency();
      List<Entry> stackAll = new ArrayList();

      for(Map.Entry<UUID, Owned> e : owners.entrySet()) {
         if (e.getValue().stack > 0L) {
            String n = names.get(e.getKey());
            stackAll.add(new Entry(e.getKey(), n == null ? "?" : n, (double)e.getValue().stack));
         }
      }

      List<Entry> killsAll = new ArrayList();
      List<Entry> salesAll = new ArrayList();

      for(PlayerStats s : this.stats.values()) {
         if (s.kills() > 0L) {
            killsAll.add(new Entry(s.id, s.name(), (double)s.kills()));
         }

         double v = currency.isEmpty() ? (double)0.0F : s.sales(currency);
         if (v > (double)0.0F) {
            salesAll.add(new Entry(s.id, s.name(), v));
         }
      }

      Map<String, List<Entry>> tops = new HashMap();
      Map<String, Map<UUID, Integer>> positions = new HashMap();
      int size = this.size();
      rank("stack", stackAll, size, tops, positions);
      rank("kills", killsAll, size, tops, positions);
      rank("sales", salesAll, size, tops, positions);
      Map<UUID, Long> limits = new HashMap();

      for(Player p : Bukkit.getOnlinePlayers()) {
         limits.put(p.getUniqueId(), this.plugin.limits().limitOf(p));
      }

      this.snapshot = new Snapshot(owners, tops, positions, limits, currency);
   }

   private static void rank(String key, List<Entry> all, int size, Map<String, List<Entry>> tops, Map<String, Map<UUID, Integer>> positions) {
      Collections.sort(all, new Comparator<Entry>() {
         public int compare(Entry a, Entry b) {
            int c = Double.compare(b.value, a.value);
            return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
         }
      });
      Map<UUID, Integer> pos = new HashMap();

      for(int i = 0; i < all.size(); ++i) {
         pos.put(all.get(i).id, i + 1);
      }

      tops.put(key, Collections.unmodifiableList(new ArrayList<>(all.subList(0, Math.min(size, all.size())))));
      positions.put(key, pos);
   }

   public Snapshot snapshot() {
      return this.snapshot;
   }

   public Owned owned(UUID id) {
      Owned o = this.snapshot.owners.get(id);
      return o == null ? new Owned() : o;
   }

   public List<Entry> top(String category) {
      List<Entry> l = this.snapshot.tops.get(category);
      return l == null ? Collections.emptyList() : l;
   }

   public int position(String category, UUID id) {
      Map<UUID, Integer> m = this.snapshot.positions.get(category);
      Integer p = m == null ? null : m.get(id);
      return p == null ? 0 : p;
   }

   public double valueOf(String category, UUID id) {
      if ("stack".equals(category)) {
         return (double)this.owned(id).stack;
      } else {
         PlayerStats s = this.stats.get(id);
         if (s == null) {
            return (double)0.0F;
         } else {
            return "kills".equals(category) ? (double)s.kills() : (this.snapshot.salesCurrency.isEmpty() ? (double)0.0F : s.sales(this.snapshot.salesCurrency));
         }
      }
   }

   public long limitOf(UUID id) {
      Long l = this.snapshot.limits.get(id);
      return l == null ? -1L : l;
   }

   public static boolean isCategory(String c) {
      return "stack".equals(c) || "kills".equals(c) || "sales".equals(c);
   }

   public static final class Entry {
      public final UUID id;
      public final String name;
      public final double value;

      Entry(UUID id, String name, double value) {
         this.id = id;
         this.name = name;
         this.value = value;
      }
   }

   public static final class Owned {
      public long stack;
      public long blocks;
      public long drops;
   }

   public static final class Snapshot {
      final Map<UUID, Owned> owners;
      final Map<String, List<Entry>> tops;
      final Map<String, Map<UUID, Integer>> positions;
      final Map<UUID, Long> limits;
      public final String salesCurrency;

      Snapshot(Map<UUID, Owned> owners, Map<String, List<Entry>> tops, Map<String, Map<UUID, Integer>> positions, Map<UUID, Long> limits, String salesCurrency) {
         this.owners = owners;
         this.tops = tops;
         this.positions = positions;
         this.limits = limits;
         this.salesCurrency = salesCurrency;
      }
   }
}
