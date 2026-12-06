package br.com.coreplugins.spawners.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;

public final class Spawner {
   public final long id;
   public final String typeId;
   public final UUID owner;
   public String ownerName;
   public final String world;
   public final int x;
   public final int y;
   public final int z;
   public int facing;
   public int stack;
   public long mobs;
   public boolean enabled = true;
   public boolean isPublic;
   public boolean hologram = true;
   public boolean autosell;
   public boolean egg = true;
   public int dropsLevel;
   public int speedLevel;
   public final Map<UUID, String> friends = new LinkedHashMap();
   public final Map<String, Long> drops = new LinkedHashMap();
   public final Map<String, Boost> boosts = new LinkedHashMap();
   public transient int countdown;
   public transient int missing;
   public transient LivingEntity entity;
   public transient boolean dirty;

   public Spawner(long id, String typeId, UUID owner, String ownerName, String world, int x, int y, int z, int stack) {
      this.id = id;
      this.typeId = typeId;
      this.owner = owner;
      this.ownerName = ownerName;
      this.world = world;
      this.x = x;
      this.y = y;
      this.z = z;
      this.stack = stack;
   }

   public World world() {
      return Bukkit.getWorld(this.world);
   }

   public Location location() {
      World w = this.world();
      return w == null ? null : new Location(w, (double)this.x, (double)this.y, (double)this.z);
   }

   public long totalDrops() {
      long t = 0L;

      for(Long v : this.drops.values()) {
         t += v;
      }

      return t;
   }

   public long dropAmount(String key) {
      Long v = (Long)this.drops.get(key);
      return v == null ? 0L : v;
   }

   public boolean isFriend(UUID id) {
      return this.friends.containsKey(id);
   }

   public int chunkX() {
      return this.x >> 4;
   }

   public int chunkZ() {
      return this.z >> 4;
   }

   public Spawner snapshot() {
      Spawner c = new Spawner(this.id, this.typeId, this.owner, this.ownerName, this.world, this.x, this.y, this.z, this.stack);
      c.mobs = this.mobs;
      c.facing = this.facing;
      c.enabled = this.enabled;
      c.isPublic = this.isPublic;
      c.hologram = this.hologram;
      c.autosell = this.autosell;
      c.egg = this.egg;
      c.dropsLevel = this.dropsLevel;
      c.speedLevel = this.speedLevel;
      c.friends.putAll(this.friends);
      c.drops.putAll(this.drops);
      c.boosts.putAll(this.boosts);
      return c;
   }

   public static String locKey(String world, int x, int y, int z) {
      return world + ":" + x + ":" + y + ":" + z;
   }

   public static String chunkKey(String world, int cx, int cz) {
      return world + ":" + cx + ":" + cz;
   }

   public static final class Boost {
      public final String boosterId;
      public final long expiresAt;

      public Boost(String boosterId, long expiresAt) {
         this.boosterId = boosterId;
         this.expiresAt = expiresAt;
      }
   }
}
