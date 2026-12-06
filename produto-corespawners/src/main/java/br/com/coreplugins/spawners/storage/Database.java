package br.com.coreplugins.spawners.storage;

import br.com.coreplugins.spawners.model.PlayerStats;
import br.com.coreplugins.spawners.model.Spawner;
import java.io.File;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

public final class Database {
   private final boolean mysql;
   private final String url;
   private final Properties props = new Properties();
   private final String spawners;
   private final String drops;
   private final String friends;
   private final String boosters;
   private final String stats;
   private final String sales;
   private final Object lock = new Object();
   private Connection connection;
   private Driver driver;

   public Database(File dataFolder, ConfigurationSection db) {
      this.mysql = "MYSQL".equalsIgnoreCase(db.getString("type", "SQLITE"));
      String prefix = db.getString("table-prefix", "spw_").replaceAll("[^A-Za-z0-9_]", "");
      this.spawners = prefix + "spawners";
      this.drops = prefix + "drops";
      this.friends = prefix + "friends";
      this.boosters = prefix + "boosters";
      this.stats = prefix + "stats";
      this.sales = prefix + "sales";
      if (this.mysql) {
         ConfigurationSection my = db.getConfigurationSection("mysql");
         if (my == null) {
            throw new IllegalStateException("Seção database.mysql ausente no config.yml");
         }

         String params = my.getString("parameters", "");
         this.url = "jdbc:mysql://" + my.getString("host", "localhost") + ":" + my.getInt("port", 3306) + "/" + my.getString("database", "rankup") + (params.isEmpty() ? "" : "?" + params);
         this.props.setProperty("user", my.getString("username", "root"));
         this.props.setProperty("password", my.getString("password", ""));
      } else {
         this.url = "jdbc:sqlite:" + (new File(dataFolder, db.getString("sqlite-file", "database.db"))).getAbsolutePath();
      }

   }

   public void init() throws SQLException {
      synchronized(this.lock) {
         Statement st = this.conn().createStatement();

         try {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.spawners + " (id BIGINT NOT NULL PRIMARY KEY, type VARCHAR(64) NOT NULL, owner VARCHAR(36) NOT NULL, owner_name VARCHAR(32) NOT NULL, world VARCHAR(64) NOT NULL, x INT NOT NULL, y INT NOT NULL, z INT NOT NULL, stack INT NOT NULL, mobs BIGINT NOT NULL, enabled INT NOT NULL, is_public INT NOT NULL, hologram INT NOT NULL, autosell INT NOT NULL, drops_level INT NOT NULL, speed_level INT NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.drops + " (spawner_id BIGINT NOT NULL, drop_key VARCHAR(64) NOT NULL, amount BIGINT NOT NULL, PRIMARY KEY (spawner_id, drop_key))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.friends + " (spawner_id BIGINT NOT NULL, friend VARCHAR(36) NOT NULL, friend_name VARCHAR(32) NOT NULL, PRIMARY KEY (spawner_id, friend))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.boosters + " (spawner_id BIGINT NOT NULL, kind VARCHAR(16) NOT NULL, booster_id VARCHAR(64) NOT NULL, expires BIGINT NOT NULL, PRIMARY KEY (spawner_id, kind))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.stats + " (player VARCHAR(36) NOT NULL PRIMARY KEY, name VARCHAR(32) NOT NULL, kills BIGINT NOT NULL, sold_items BIGINT NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.sales + " (player VARCHAR(36) NOT NULL, currency VARCHAR(64) NOT NULL, total DOUBLE NOT NULL, PRIMARY KEY (player, currency))");
         } catch (Throwable var9) {
            if (st != null) {
               try {
                  st.close();
               } catch (Throwable var6) {
                  var9.addSuppressed(var6);
               }
            }

            throw var9;
         }

         if (st != null) {
            st.close();
         }

         try {
            st = this.conn().createStatement();

            try {
               st.executeUpdate("ALTER TABLE " + this.spawners + " ADD COLUMN egg INT NOT NULL DEFAULT 1");
            } catch (Throwable var12) {
               if (st != null) {
                  try {
                     st.close();
                  } catch (Throwable var8) {
                     var12.addSuppressed(var8);
                  }
               }

               throw var12;
            }

            if (st != null) {
               st.close();
            }
         } catch (SQLException var13) {
         }

         try {
            st = this.conn().createStatement();

            try {
               st.executeUpdate("ALTER TABLE " + this.spawners + " ADD COLUMN facing INT NOT NULL DEFAULT 0");
            } catch (Throwable var10) {
               if (st != null) {
                  try {
                     st.close();
                  } catch (Throwable var7) {
                     var10.addSuppressed(var7);
                  }
               }

               throw var10;
            }

            if (st != null) {
               st.close();
            }
         } catch (SQLException var11) {
         }

      }
   }

   public List<Spawner> loadAll() throws SQLException {
      synchronized(this.lock) {
         List<Spawner> out = new ArrayList();
         Connection c = this.conn();
         Statement st = c.createStatement();

         try {
            ResultSet rs = st.executeQuery("SELECT * FROM " + this.spawners);

            try {
               while(rs.next()) {
                  Spawner s = new Spawner(rs.getLong("id"), rs.getString("type"), UUID.fromString(rs.getString("owner")), rs.getString("owner_name"), rs.getString("world"), rs.getInt("x"), rs.getInt("y"), rs.getInt("z"), rs.getInt("stack"));
                  s.mobs = rs.getLong("mobs");
                  s.enabled = rs.getInt("enabled") != 0;
                  s.isPublic = rs.getInt("is_public") != 0;
                  s.hologram = rs.getInt("hologram") != 0;
                  s.autosell = rs.getInt("autosell") != 0;
                  s.egg = rs.getInt("egg") != 0;
                  s.facing = rs.getInt("facing");
                  s.dropsLevel = rs.getInt("drops_level");
                  s.speedLevel = rs.getInt("speed_level");
                  out.add(s);
               }
            } catch (Throwable var24) {
               if (rs != null) {
                  try {
                     rs.close();
                  } catch (Throwable var17) {
                     var24.addSuppressed(var17);
                  }
               }

               throw var24;
            }

            if (rs != null) {
               rs.close();
            }
         } catch (Throwable var25) {
            if (st != null) {
               try {
                  st.close();
               } catch (Throwable var16) {
                  var25.addSuppressed(var16);
               }
            }

            throw var25;
         }

         if (st != null) {
            st.close();
         }

         Map<Long, Spawner> byId = new HashMap();

         for(Spawner s : out) {
            byId.put(s.id, s);
         }

         st = c.createStatement();

         try {
            ResultSet rs = st.executeQuery("SELECT * FROM " + this.drops);

            try {
               while(rs.next()) {
                  Spawner s = (Spawner)byId.get(rs.getLong("spawner_id"));
                  if (s != null) {
                     s.drops.put(rs.getString("drop_key"), rs.getLong("amount"));
                  }
               }
            } catch (Throwable var22) {
               if (rs != null) {
                  try {
                     rs.close();
                  } catch (Throwable var15) {
                     var22.addSuppressed(var15);
                  }
               }

               throw var22;
            }

            if (rs != null) {
               rs.close();
            }
         } catch (Throwable var23) {
            if (st != null) {
               try {
                  st.close();
               } catch (Throwable var14) {
                  var23.addSuppressed(var14);
               }
            }

            throw var23;
         }

         if (st != null) {
            st.close();
         }

         st = c.createStatement();

         try {
            ResultSet rs = st.executeQuery("SELECT * FROM " + this.friends);

            try {
               while(rs.next()) {
                  Spawner s = (Spawner)byId.get(rs.getLong("spawner_id"));
                  if (s != null) {
                     s.friends.put(UUID.fromString(rs.getString("friend")), rs.getString("friend_name"));
                  }
               }
            } catch (Throwable var20) {
               if (rs != null) {
                  try {
                     rs.close();
                  } catch (Throwable var13) {
                     var20.addSuppressed(var13);
                  }
               }

               throw var20;
            }

            if (rs != null) {
               rs.close();
            }
         } catch (Throwable var21) {
            if (st != null) {
               try {
                  st.close();
               } catch (Throwable var12) {
                  var21.addSuppressed(var12);
               }
            }

            throw var21;
         }

         if (st != null) {
            st.close();
         }

         st = c.createStatement();

         try {
            ResultSet rs = st.executeQuery("SELECT * FROM " + this.boosters);

            try {
               while(rs.next()) {
                  Spawner s = (Spawner)byId.get(rs.getLong("spawner_id"));
                  if (s != null) {
                     s.boosts.put(rs.getString("kind"), new Spawner.Boost(rs.getString("booster_id"), rs.getLong("expires")));
                  }
               }
            } catch (Throwable var18) {
               if (rs != null) {
                  try {
                     rs.close();
                  } catch (Throwable var11) {
                     var18.addSuppressed(var11);
                  }
               }

               throw var18;
            }

            if (rs != null) {
               rs.close();
            }
         } catch (Throwable var19) {
            if (st != null) {
               try {
                  st.close();
               } catch (Throwable var10) {
                  var19.addSuppressed(var10);
               }
            }

            throw var19;
         }

         if (st != null) {
            st.close();
         }

         return out;
      }
   }

   public List<PlayerStats> loadStats() throws SQLException {
      synchronized(this.lock) {
         Connection c = this.conn();
         Map<String, PlayerStats> byId = new HashMap();
         Statement st = c.createStatement();

         try {
            ResultSet rs = st.executeQuery("SELECT * FROM " + this.stats);

            try {
               while(rs.next()) {
                  PlayerStats p = new PlayerStats(UUID.fromString(rs.getString("player")), rs.getString("name"));
                  p.load(rs.getLong("kills"), rs.getLong("sold_items"));
                  byId.put(rs.getString("player"), p);
               }
            } catch (Throwable var15) {
               if (rs != null) {
                  try {
                     rs.close();
                  } catch (Throwable var12) {
                     var15.addSuppressed(var12);
                  }
               }

               throw var15;
            }

            if (rs != null) {
               rs.close();
            }
         } catch (Throwable var16) {
            if (st != null) {
               try {
                  st.close();
               } catch (Throwable var11) {
                  var16.addSuppressed(var11);
               }
            }

            throw var16;
         }

         if (st != null) {
            st.close();
         }

         st = c.createStatement();

         try {
            ResultSet rs = st.executeQuery("SELECT * FROM " + this.sales);

            try {
               while(rs.next()) {
                  PlayerStats p = (PlayerStats)byId.get(rs.getString("player"));
                  if (p != null) {
                     p.loadSale(rs.getString("currency"), rs.getDouble("total"));
                  }
               }
            } catch (Throwable var13) {
               if (rs != null) {
                  try {
                     rs.close();
                  } catch (Throwable var10) {
                     var13.addSuppressed(var10);
                  }
               }

               throw var13;
            }

            if (rs != null) {
               rs.close();
            }
         } catch (Throwable var14) {
            if (st != null) {
               try {
                  st.close();
               } catch (Throwable var9) {
                  var14.addSuppressed(var9);
               }
            }

            throw var14;
         }

         if (st != null) {
            st.close();
         }

         return new ArrayList<>(byId.values());
      }
   }

   public void write(Collection<Spawner> snapshots, Collection<Long> deleted) throws SQLException {
      this.write(snapshots, deleted, new ArrayList<PlayerStats>());
   }

   public void write(Collection<Spawner> snapshots, Collection<Long> deleted, Collection<PlayerStats> playerStats) throws SQLException {
      synchronized(this.lock) {
         Connection c = this.conn();
         boolean auto = c.getAutoCommit();
         c.setAutoCommit(false);

         try {
            for(Long id : deleted) {
               this.delete(c, this.spawners, "id", id);
               this.delete(c, this.drops, "spawner_id", id);
               this.delete(c, this.friends, "spawner_id", id);
               this.delete(c, this.boosters, "spawner_id", id);
            }

            for(Spawner s : snapshots) {
               this.save(c, s);
            }

            for(PlayerStats ps : playerStats) {
               this.saveStats(c, ps);
            }

            c.commit();
         } catch (SQLException e) {
            try {
               c.rollback();
            } catch (SQLException var19) {
            }

            throw e;
         } finally {
            try {
               c.setAutoCommit(auto);
            } catch (SQLException var18) {
            }

         }

      }
   }

   private void delete(Connection c, String table, String column, long id) throws SQLException {
      PreparedStatement ps = c.prepareStatement("DELETE FROM " + table + " WHERE " + column + " = ?");

      try {
         ps.setLong(1, id);
         ps.executeUpdate();
      } catch (Throwable var10) {
         if (ps != null) {
            try {
               ps.close();
            } catch (Throwable var9) {
               var10.addSuppressed(var9);
            }
         }

         throw var10;
      }

      if (ps != null) {
         ps.close();
      }

   }

   private void saveStats(Connection c, PlayerStats ps) throws SQLException {
      PreparedStatement st = c.prepareStatement("REPLACE INTO " + this.stats + " (player, name, kills, sold_items) VALUES (?,?,?,?)");

      try {
         st.setString(1, ps.id.toString());
         st.setString(2, ps.name());
         st.setLong(3, ps.kills());
         st.setLong(4, ps.soldItems());
         st.executeUpdate();
      } catch (Throwable var8) {
         if (st != null) {
            try {
               st.close();
            } catch (Throwable var7) {
               var8.addSuppressed(var7);
            }
         }

         throw var8;
      }

      if (st != null) {
         st.close();
      }

      st = c.prepareStatement("REPLACE INTO " + this.sales + " (player, currency, total) VALUES (?,?,?)");

      try {
         for(Map.Entry<String, Double> e : ps.salesCopy().entrySet()) {
            st.setString(1, ps.id.toString());
            st.setString(2, e.getKey());
            st.setDouble(3, e.getValue());
            st.addBatch();
         }

         st.executeBatch();
      } catch (Throwable var9) {
         if (st != null) {
            try {
               st.close();
            } catch (Throwable var6) {
               var9.addSuppressed(var6);
            }
         }

         throw var9;
      }

      if (st != null) {
         st.close();
      }

   }

   public String describe() {
      return this.mysql ? "MYSQL" : "SQLITE";
   }

   private void save(Connection c, Spawner s) throws SQLException {
      PreparedStatement ps = c.prepareStatement("REPLACE INTO " + this.spawners + " (id, type, owner, owner_name, world, x, y, z, stack, mobs, enabled, is_public, hologram, autosell, drops_level, speed_level, egg, facing) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)");

      try {
         ps.setLong(1, s.id);
         ps.setString(2, s.typeId);
         ps.setString(3, s.owner.toString());
         ps.setString(4, s.ownerName == null ? "?" : s.ownerName);
         ps.setString(5, s.world);
         ps.setInt(6, s.x);
         ps.setInt(7, s.y);
         ps.setInt(8, s.z);
         ps.setInt(9, s.stack);
         ps.setLong(10, s.mobs);
         ps.setInt(11, s.enabled ? 1 : 0);
         ps.setInt(12, s.isPublic ? 1 : 0);
         ps.setInt(13, s.hologram ? 1 : 0);
         ps.setInt(14, s.autosell ? 1 : 0);
         ps.setInt(15, s.dropsLevel);
         ps.setInt(16, s.speedLevel);
         ps.setInt(17, s.egg ? 1 : 0);
         ps.setInt(18, s.facing);
         ps.executeUpdate();
      } catch (Throwable var10) {
         if (ps != null) {
            try {
               ps.close();
            } catch (Throwable var9) {
               var10.addSuppressed(var9);
            }
         }

         throw var10;
      }

      if (ps != null) {
         ps.close();
      }

      this.delete(c, this.drops, "spawner_id", s.id);
      ps = c.prepareStatement("INSERT INTO " + this.drops + " (spawner_id, drop_key, amount) VALUES (?,?,?)");

      try {
         for(Map.Entry<String, Long> e : s.drops.entrySet()) {
            if (e.getValue() > 0L) {
               ps.setLong(1, s.id);
               ps.setString(2, e.getKey());
               ps.setLong(3, e.getValue());
               ps.addBatch();
            }
         }

         ps.executeBatch();
      } catch (Throwable var13) {
         if (ps != null) {
            try {
               ps.close();
            } catch (Throwable var8) {
               var13.addSuppressed(var8);
            }
         }

         throw var13;
      }

      if (ps != null) {
         ps.close();
      }

      this.delete(c, this.boosters, "spawner_id", s.id);
      ps = c.prepareStatement("INSERT INTO " + this.boosters + " (spawner_id, kind, booster_id, expires) VALUES (?,?,?,?)");

      try {
         for(Map.Entry<String, Spawner.Boost> e : s.boosts.entrySet()) {
            ps.setLong(1, s.id);
            ps.setString(2, e.getKey());
            ps.setString(3, e.getValue().boosterId);
            ps.setLong(4, e.getValue().expiresAt);
            ps.addBatch();
         }

         ps.executeBatch();
      } catch (Throwable var12) {
         if (ps != null) {
            try {
               ps.close();
            } catch (Throwable var7) {
               var12.addSuppressed(var7);
            }
         }

         throw var12;
      }

      if (ps != null) {
         ps.close();
      }

      this.delete(c, this.friends, "spawner_id", s.id);
      ps = c.prepareStatement("INSERT INTO " + this.friends + " (spawner_id, friend, friend_name) VALUES (?,?,?)");

      try {
         for(Map.Entry<UUID, String> e : s.friends.entrySet()) {
            ps.setLong(1, s.id);
            ps.setString(2, e.getKey().toString());
            ps.setString(3, e.getValue() == null ? "?" : e.getValue());
            ps.addBatch();
         }

         ps.executeBatch();
      } catch (Throwable var11) {
         if (ps != null) {
            try {
               ps.close();
            } catch (Throwable var6) {
               var11.addSuppressed(var6);
            }
         }

         throw var11;
      }

      if (ps != null) {
         ps.close();
      }

   }

   public void close() {
      synchronized(this.lock) {
         if (this.connection != null) {
            try {
               this.connection.close();
            } catch (SQLException var4) {
            }

            this.connection = null;
         }

      }
   }

   private Connection conn() throws SQLException {
      if (this.connection != null) {
         try {
            if (!this.connection.isClosed() && (!this.mysql || this.connection.isValid(2))) {
               return this.connection;
            }
         } catch (SQLException var3) {
         }

         try {
            this.connection.close();
         } catch (SQLException var2) {
         }
      }

      Connection c = this.driver().connect(this.url, this.props);
      if (c == null) {
         throw new SQLException("O driver recusou a URL " + this.url);
      } else {
         this.connection = c;
         return c;
      }
   }

   private Driver driver() throws SQLException {
      if (this.driver != null) {
         return this.driver;
      } else {
         String[] names = this.mysql ? new String[]{"com.mysql.cj.jdbc.Driver", "com.mysql.jdbc.Driver"} : new String[]{"org.sqlite.JDBC"};
         ClassLoader[] loaders = new ClassLoader[]{Bukkit.getServer().getClass().getClassLoader(), Bukkit.class.getClassLoader(), Database.class.getClassLoader()};

         for(String n : names) {
            for(ClassLoader cl : loaders) {
               try {
                  this.driver = (Driver)Class.forName(n, true, cl).getDeclaredConstructor().newInstance();
                  return this.driver;
               } catch (Throwable var12) {
               }
            }
         }

         throw new SQLException("Driver JDBC não encontrado (" + (this.mysql ? "MySQL" : "SQLite") + ") neste servidor.");
      }
   }
}
