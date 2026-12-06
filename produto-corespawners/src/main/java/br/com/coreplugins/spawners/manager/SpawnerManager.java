package br.com.coreplugins.spawners.manager;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.model.BoosterType;
import br.com.coreplugins.spawners.model.DropType;
import br.com.coreplugins.spawners.model.Spawner;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.util.Amounts;
import br.com.coreplugins.spawners.util.Compat;
import br.com.coreplugins.spawners.util.Text;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Zombie;

public final class SpawnerManager {
   private static final int[] SIDE_DX = new int[]{0, -1, 0, 1};
   private static final int[] SIDE_DZ = new int[]{1, 0, -1, 0};
   private final SpawnersProduct plugin;
   private final Map<Long, Spawner> byId = new HashMap();
   private final Map<String, Spawner> byLoc = new HashMap();
   private final Map<String, Set<Spawner>> byChunk = new HashMap();
   private final Map<UUID, Spawner> byEntity = new HashMap();
   private final Set<Long> deleted = new HashSet();
   private final Random random = new Random();
   private long nextId = 1L;

   public static int sideOf(float yaw) {
      return Math.round(yaw / 90.0F) & 3;
   }

   public SpawnerManager(SpawnersProduct plugin) {
      this.plugin = plugin;
   }

   public void load(List<Spawner> all) {
      for(Spawner s : all) {
         this.index(s);
         this.nextId = Math.max(this.nextId, s.id + 1L);
      }

   }

   private void index(Spawner s) {
      this.byId.put(s.id, s);
      this.byLoc.put(Spawner.locKey(s.world, s.x, s.y, s.z), s);
      String ck = Spawner.chunkKey(s.world, s.chunkX(), s.chunkZ());
      Set<Spawner> set = this.byChunk.get(ck);
      if (set == null) {
         set = new HashSet();
         this.byChunk.put(ck, set);
      }

      set.add(s);
   }

   public Spawner get(long id) {
      return this.byId.get(id);
   }

   public Spawner at(Location l) {
      return l != null && l.getWorld() != null ? this.byLoc.get(Spawner.locKey(l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ())) : null;
   }

   public Spawner ofEntity(Entity e) {
      return e == null ? null : this.byEntity.get(e.getUniqueId());
   }

   public int count() {
      return this.byId.size();
   }

   public Collection<Spawner> all() {
      return Collections.unmodifiableCollection(this.byId.values());
   }

   public long[] totalsOf(UUID owner) {
      long stack = 0L;
      long blocks = 0L;

      for(Spawner s : this.byId.values()) {
         if (s.owner.equals(owner)) {
            stack += (long)s.stack;
            ++blocks;
         }
      }

      return new long[]{stack, blocks};
   }

   public long[] globalTotals() {
      long stack = 0L;
      long mobs = 0L;

      for(Spawner s : this.byId.values()) {
         stack += (long)s.stack;
         mobs += s.mobs;
      }

      return new long[]{stack, mobs};
   }

   public int dirtyCount() {
      int n = 0;

      for(Spawner s : this.byId.values()) {
         if (s.dirty) {
            ++n;
         }
      }

      return n;
   }

   public int deletedCount() {
      return this.deleted.size();
   }

   public Spawner create(SpawnerType t, Player owner, Location loc, int stack, boolean egg) {
      Spawner s = new Spawner((long)(this.nextId++), t.id, owner.getUniqueId(), owner.getName(), loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), stack);
      s.isPublic = this.plugin.getConfig().getBoolean("general.public-default", false);
      s.hologram = this.plugin.getConfig().getBoolean("general.hologram-default", true);
      s.autosell = this.plugin.getConfig().getBoolean("general.autosell-default", false);
      s.egg = egg || !this.plugin.eggRequired();
      s.dirty = true;
      this.index(s);
      return s;
   }

   public void remove(Spawner s) {
      this.byId.remove(s.id);
      this.byLoc.remove(Spawner.locKey(s.world, s.x, s.y, s.z));
      Set<Spawner> set = this.byChunk.get(Spawner.chunkKey(s.world, s.chunkX(), s.chunkZ()));
      if (set != null) {
         set.remove(s);
      }

      this.removeEntity(s);
      this.plugin.holograms().remove(s);
      this.deleted.add(s.id);
   }

   public Spawner findMergeTarget(UUID owner, String typeId, Location loc, int radius) {
      if (radius <= 0) {
         return null;
      } else {
         String w = loc.getWorld().getName();
         int cx = loc.getBlockX() >> 4;
         int cz = loc.getBlockZ() >> 4;
         int span = (radius >> 4) + 1;
         Spawner best = null;
         double bestDist = Double.MAX_VALUE;

         for(int dx = -span; dx <= span; ++dx) {
            for(int dz = -span; dz <= span; ++dz) {
               Set<Spawner> set = this.byChunk.get(Spawner.chunkKey(w, cx + dx, cz + dz));
               if (set != null) {
                  for(Spawner s : set) {
                     if (s.owner.equals(owner) && s.typeId.equals(typeId)) {
                        double d = (double)Math.max(Math.abs(s.x - loc.getBlockX()), Math.max(Math.abs(s.y - loc.getBlockY()), Math.abs(s.z - loc.getBlockZ())));
                        if (d <= (double)radius && d < bestDist) {
                           best = s;
                           bestDist = d;
                        }
                     }
                  }
               }
            }
         }

         return best;
      }
   }

   public boolean nearManaged(Location loc) {
      if (loc != null && loc.getWorld() != null) {
         String w = loc.getWorld().getName();
         int cx = loc.getBlockX() >> 4;
         int cz = loc.getBlockZ() >> 4;

         for(int dx = -1; dx <= 1; ++dx) {
            for(int dz = -1; dz <= 1; ++dz) {
               Set<Spawner> set = this.byChunk.get(Spawner.chunkKey(w, cx + dx, cz + dz));
               if (set != null) {
                  for(Spawner s : set) {
                     if (Math.abs((double)s.x + (double)0.5F - loc.getX()) <= (double)6.0F && Math.abs((double)s.y - loc.getY()) <= (double)5.0F && Math.abs((double)s.z + (double)0.5F - loc.getZ()) <= (double)6.0F) {
                        return true;
                     }
                  }
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public int unitsInChunk(Spawner of) {
      Set<Spawner> set = this.byChunk.get(Spawner.chunkKey(of.world, of.chunkX(), of.chunkZ()));
      int total = 0;
      if (set != null) {
         for(Spawner s : set) {
            if (s.typeId.equals(of.typeId)) {
               total += s.stack;
            }
         }
      }

      return total;
   }

   public List<Spawner> drainDirty() {
      List<Spawner> out = new ArrayList();

      for(Spawner s : this.byId.values()) {
         if (s.dirty) {
            s.dirty = false;
            out.add(s.snapshot());
         }
      }

      return out;
   }

   public List<Long> drainDeleted() {
      List<Long> out = new ArrayList(this.deleted);
      this.deleted.clear();
      return out;
   }

   public void requeue(List<Spawner> snapshots, List<Long> ids) {
      for(Spawner snap : snapshots) {
         Spawner s = this.byId.get(snap.id);
         if (s != null) {
            s.dirty = true;
         }
      }

      this.deleted.addAll(ids);
   }

   public int interval(Spawner s, SpawnerType t) {
      double v = Math.max(t.speedUpgrade.minSeconds, (double)t.intervalSeconds - (double)s.speedLevel * t.speedUpgrade.perLevel);
      v /= this.plugin.boosters().multiplier(s, BoosterType.Kind.SPEED);
      return (int)Math.max((double)1.0F, Math.ceil(v));
   }

   public long dropsPerMob(Spawner s, SpawnerType t) {
      return Math.max(1L, (long)((double)1.0F + (double)s.dropsLevel * t.dropsUpgrade.perLevel));
   }

   public Map<String, String> vars(Spawner s) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      Map<String, String> v = new LinkedHashMap();
      v.put("id", String.valueOf(s.id));
      v.put("type", t == null ? s.typeId : Text.color(t.display));
      v.put("entity", t == null ? "?" : Text.color(t.entityName));
      v.put("owner", s.ownerName == null ? "?" : s.ownerName);
      v.put("stack", Amounts.number((double)s.stack));
      v.put("mobs", Amounts.number((double)s.mobs));
      v.put("amount", Amounts.number((double)s.mobs));
      v.put("status", this.plugin.messages().on(s.enabled));
      v.put("public", this.plugin.messages().on(s.isPublic));
      v.put("hologram", this.plugin.messages().on(s.hologram));
      v.put("autosell", this.plugin.messages().on(s.autosell));
      v.put("drops_total", Amounts.letter((double)s.totalDrops()));
      v.put("drops", Amounts.letter((double)s.totalDrops()));
      v.put("drops_per_mob", t == null ? "1" : String.valueOf(this.dropsPerMob(s, t)));
      v.put("interval", t == null ? "?" : String.valueOf(this.interval(s, t)));
      v.put("friends", String.valueOf(s.friends.size()));
      v.put("egg", this.plugin.messages().text(!s.egg && this.plugin.eggRequired() ? "words.egg-missing" : "words.yes"));
      return v;
   }

   /**
    * Remove os registros cujo bloco sumiu do mundo (terreno limpo/abandonado, WorldEdit, /setblock...).
    * Sem isto o gerador continuava existindo "no ar": o holograma voltava e os mobs continuavam sendo gerados.
    * Só age em chunk carregado e depois de 2 verificações seguidas sem o bloco (evita falso positivo ao colocar).
    */
   private void validateBlocks() {
      if (!this.plugin.getConfig().getBoolean("general.remove-orphans", true)) {
         return;
      }

      List<Spawner> gone = null;

      for(Spawner s : this.byId.values()) {
         World w = s.world();
         if (w != null && w.isChunkLoaded(s.chunkX(), s.chunkZ())) {
            if (w.getBlockAt(s.x, s.y, s.z).getType().name().endsWith("SPAWNER")) {
               s.missing = 0;
            } else if (++s.missing >= 2) {
               if (gone == null) {
                  gone = new ArrayList();
               }

               gone.add(s);
            }
         } else {
            s.missing = 0;
         }
      }

      if (gone != null) {
         for(Spawner s : gone) {
            this.dropRecord(s);
            this.plugin.getLogger().info("Gerador #" + s.id + " removido: o bloco não existe mais em " + s.world + " " + s.x + " " + s.y + " " + s.z + ".");
         }
      }
   }

   private void dropRecord(Spawner s) {
      try {
         this.plugin.menus().closeFor(s.id);
      } catch (Throwable var3) {
      }

      this.remove(s);
   }

   /**
    * Remove todos os geradores (registro, mob e holograma) dentro de um retângulo de blocos.
    * Chamado pelo corePlots antes de limpar/abandonar um terreno. Devolve quantos foram removidos.
    */
   public int removeInArea(String world, int x0, int z0, int x1, int z1) {
      int minX = Math.min(x0, x1);
      int maxX = Math.max(x0, x1);
      int minZ = Math.min(z0, z1);
      int maxZ = Math.max(z0, z1);
      List<Spawner> found = new ArrayList();

      for(int cx = minX >> 4; cx <= maxX >> 4; ++cx) {
         for(int cz = minZ >> 4; cz <= maxZ >> 4; ++cz) {
            Set<Spawner> set = this.byChunk.get(Spawner.chunkKey(world, cx, cz));
            if (set != null) {
               for(Spawner s : set) {
                  if (s.x >= minX && s.x <= maxX && s.z >= minZ && s.z <= maxZ) {
                     found.add(s);
                  }
               }
            }
         }
      }

      for(Spawner s : found) {
         this.dropRecord(s);
      }

      return found.size();
   }

   public void tick() {
      this.validateBlocks();
      for(Spawner s : this.byId.values()) {
         SpawnerType t = this.plugin.types().get(s.typeId);
         World w = s.world();
         if (t != null && w != null && s.enabled && w.isChunkLoaded(s.chunkX(), s.chunkZ()) && (s.egg || !this.plugin.eggRequired()) && (!t.generateOnline || Bukkit.getPlayer(s.owner) != null)) {
            ++s.countdown;
            if (s.countdown >= this.interval(s, t)) {
               s.countdown = 0;
               this.wave(s, t);
            }
         }
      }

   }

   private void wave(Spawner s, SpawnerType t) {
      long add = (long)s.stack;
      if (t.mobsMax > 0L) {
         add = Math.min(add, t.mobsMax - s.mobs);
      }

      if (add > 0L) {
         s.mobs += add;
         s.dirty = true;
         this.ensureEntity(s);
         this.plugin.holograms().update(s);
      }
   }

   private Location spawnLocation(Spawner s, SpawnerType t, World w) {
      Location above = new Location(w, (double)s.x + (double)0.5F, (double)s.y + (double)1.0F, (double)s.z + (double)0.5F);
      if (t.above) {
         return above;
      } else {
         for(int i = 0; i < 4; ++i) {
            int side = s.facing + i & 3;
            int bx = s.x + SIDE_DX[side] * t.distance;
            int bz = s.z + SIDE_DZ[side] * t.distance;
            if (w.getBlockAt(bx, s.y, bz).getType() == Material.AIR && w.getBlockAt(bx, s.y + 1, bz).getType() == Material.AIR) {
               return new Location(w, (double)bx + (double)0.5F, (double)s.y, (double)bz + (double)0.5F);
            }
         }

         return above;
      }
   }

   public void ensureEntity(Spawner s) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      World w = s.world();
      if (t != null && w != null && s.mobs > 0L && w.isChunkLoaded(s.chunkX(), s.chunkZ())) {
         if (s.entity != null && s.entity.isValid()) {
            this.refreshEntity(s, t);
         } else {
            this.removeEntity(s);

            try {
               Entity spawned = w.spawnEntity(this.spawnLocation(s, t, w), t.entity);
               if (!(spawned instanceof LivingEntity)) {
                  spawned.remove();
                  return;
               }

               LivingEntity e = (LivingEntity)spawned;
               Compat.freeze(e);
               Compat.tag(e);
               Compat.setMaxHealth(e, t.health);
               if (e instanceof Slime) {
                  ((Slime)e).setSize(t.slimeSize);
               }

               if (t.baby) {
                  if (e instanceof Ageable) {
                     ((Ageable)e).setBaby();
                  } else if (e instanceof Zombie) {
                     ((Zombie)e).setBaby(true);
                  }
               }

               e.setCustomNameVisible(true);
               s.entity = e;
               this.byEntity.put(e.getUniqueId(), s);
               this.refreshEntity(s, t);
            } catch (Throwable ex) {
               this.plugin.getLogger().warning("Não foi possível gerar o mob do gerador #" + s.id + ": " + ex);
            }

         }
      } else {
         if (s.mobs <= 0L) {
            this.removeEntity(s);
         }

      }
   }

   private void refreshEntity(Spawner s, SpawnerType t) {
      LivingEntity e = s.entity;
      if (e != null && e.isValid()) {
         e.setCustomName(Text.render(t.mobName, this.vars(s)));
         e.setHealth(Math.min(Compat.maxHealth(e), t.health > (double)0.0F ? t.health : Compat.maxHealth(e)));
      }
   }

   public void removeEntity(Spawner s) {
      if (s.entity != null) {
         this.byEntity.remove(s.entity.getUniqueId());
         s.entity.remove();
         s.entity = null;
      }

   }

   public void entityGone(Entity e) {
      Spawner s = (Spawner)this.byEntity.remove(e.getUniqueId());
      if (s != null && s.entity != null && s.entity.getUniqueId().equals(e.getUniqueId())) {
         s.entity = null;
      }

   }

   public void applyVisual(Spawner s) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      World w = s.world();
      if (t != null && w != null && s.egg && w.isChunkLoaded(s.chunkX(), s.chunkZ())) {
         try {
            BlockState st = w.getBlockAt(s.x, s.y, s.z).getState();
            if (st instanceof CreatureSpawner) {
               ((CreatureSpawner)st).setSpawnedType(t.entity);
               st.update(true, false);
            }
         } catch (Throwable var5) {
         }

      }
   }

   public void onChunkLoad(Chunk c) {
      String key = Spawner.chunkKey(c.getWorld().getName(), c.getX(), c.getZ());
      boolean has = this.byChunk.get(key) != null && !this.byChunk.get(key).isEmpty();
      this.cleanStray(c);
      if (has) {
         for(Spawner s : new ArrayList<>(this.byChunk.get(key))) {
            this.applyVisual(s);
            this.ensureEntity(s);
            this.plugin.holograms().update(s);
         }
      }

   }

   private void cleanStray(Chunk c) {
      for(Entity e : c.getEntities()) {
         if (Compat.tagged(e) && !this.byEntity.containsKey(e.getUniqueId()) && !(e instanceof Player)) {
            e.remove();
         }
      }

   }

   public void onChunkUnload(Chunk c) {
      Set<Spawner> set = this.byChunk.get(Spawner.chunkKey(c.getWorld().getName(), c.getX(), c.getZ()));
      if (set != null) {
         for(Spawner s : set) {
            this.removeEntity(s);
            this.plugin.holograms().remove(s);
         }
      }

      for(Entity e : c.getEntities()) {
         if (Compat.tagged(e) && !(e instanceof Player)) {
            e.remove();
         }
      }

   }

   public void refreshAllLoaded() {
      for(World w : Bukkit.getWorlds()) {
         for(Chunk c : w.getLoadedChunks()) {
            this.onChunkLoad(c);
         }
      }

   }

   public void shutdown() {
      for(Spawner s : new ArrayList<>(this.byId.values())) {
         this.removeEntity(s);
      }

      this.byEntity.clear();
      this.plugin.holograms().removeAll();
   }

   public void kill(Player p, Spawner s, boolean sneaking) {
      SpawnerType t = this.plugin.types().get(s.typeId);
      if (t != null && s.mobs > 0L) {
         long units = !sneaking && t.killAllWithoutShift ? s.mobs : 1L;
         this.plugin.stats().addKills(p, units);
         s.mobs -= units;
         s.dirty = true;
         if (s.mobs <= 0L) {
            s.mobs = 0L;
            this.removeEntity(s);
         } else {
            this.refreshEntity(s, t);
         }

         Map<DropType, Long> gained = new LinkedHashMap();
         double mult = this.plugin.bonus().chunkMultiplier(this.unitsInChunk(s)) * this.plugin.boosters().multiplier(s, BoosterType.Kind.DROPS);
         long perMob = this.dropsPerMob(s, t);

         for(DropType d : this.plugin.dropsEnabled(t) ? t.drops().values() : Collections.<DropType>emptyList()) {
            double expected = (double)units * (double)perMob * (d.chance / (double)100.0F) * mult;
            long amount = (long)Math.floor(expected);
            if (this.random.nextDouble() < expected - (double)amount) {
               ++amount;
            }

            if (amount > 0L) {
               gained.put(d, amount);
            }
         }

         if (!gained.isEmpty()) {
            this.plugin.drops().handleKill(p, s, t, gained);
         }

         long xp = (long)t.exp * units;
         if (xp > 0L) {
            p.giveExp((int)Math.min(xp, 2147483647L));
         }

         this.plugin.holograms().update(s);
      }
   }

   public void store(Spawner s, SpawnerType t, DropType d, long amount) {
      long cur = s.dropAmount(d.key);
      long next = cur + amount;
      if (t.storageMax > 0L) {
         next = Math.min(next, t.storageMax);
      }

      s.drops.put(d.key, next);
      s.dirty = true;
   }
}
