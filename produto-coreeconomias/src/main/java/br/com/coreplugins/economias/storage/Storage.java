package br.com.coreplugins.economias.storage;

import java.io.File;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;

public final class Storage {
   private final Logger logger;
   private final boolean mysql;
   private final String url;
   private final Properties props = new Properties();
   private final String playersTable;
   private final String balancesTable;
   private final String opsTable;
   private final Object lock = new Object();
   private Connection connection;
   private Driver driver;

   public Storage(Logger logger, File dataFolder, ConfigurationSection db) {
      this.logger = logger;
      this.mysql = "MYSQL".equalsIgnoreCase(db.getString("type", "SQLITE"));
      String prefix = db.getString("table-prefix", "eco_").replaceAll("[^A-Za-z0-9_]", "");
      this.playersTable = prefix + "players";
      this.balancesTable = prefix + "balances";
      this.opsTable = prefix + "ops";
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
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.playersTable + " (uuid VARCHAR(36) NOT NULL PRIMARY KEY, name VARCHAR(32) NOT NULL)");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.balancesTable + " (uuid VARCHAR(36) NOT NULL, currency VARCHAR(64) NOT NULL, balance DOUBLE NOT NULL, PRIMARY KEY (uuid, currency))");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + this.opsTable + " (id VARCHAR(36) NOT NULL PRIMARY KEY, created BIGINT NOT NULL)");
         } catch (Throwable var7) {
            if (st != null) {
               try {
                  st.close();
               } catch (Throwable var6) {
                  var7.addSuppressed(var6);
               }
            }

            throw var7;
         }

         if (st != null) {
            st.close();
         }

      }
   }

   public Map<String, Double> loadBalances(UUID uuid) throws SQLException {
      synchronized(this.lock) {
         Map<String, Double> map = new HashMap<>();
         PreparedStatement ps = this.conn().prepareStatement("SELECT currency, balance FROM " + this.balancesTable + " WHERE uuid = ?");

         try {
            ps.setString(1, uuid.toString());
            ResultSet rs = ps.executeQuery();

            try {
               while(rs.next()) {
                  map.put(rs.getString(1), rs.getDouble(2));
               }
            } catch (Throwable var11) {
               if (rs != null) {
                  try {
                     rs.close();
                  } catch (Throwable var10) {
                     var11.addSuppressed(var10);
                  }
               }

               throw var11;
            }

            if (rs != null) {
               rs.close();
            }
         } catch (Throwable var12) {
            if (ps != null) {
               try {
                  ps.close();
               } catch (Throwable var9) {
                  var12.addSuppressed(var9);
               }
            }

            throw var12;
         }

         if (ps != null) {
            ps.close();
         }

         return map;
      }
   }

   public DebitResult debit(String id, UUID from, String currency, double amount, double def, UUID to) throws SQLException {
      synchronized(this.lock) {
         Connection c = this.conn();
         boolean oldAuto = c.getAutoCommit();

         DebitResult var12;
         try {
            c.setAutoCommit(false);
            if (!this.alreadyApplied(c, id)) {
               PreparedStatement ps = c.prepareStatement("INSERT INTO " + this.opsTable + " (id, created) VALUES (?, ?)");

               try {
                  ps.setString(1, id);
                  ps.setLong(2, System.currentTimeMillis());
                  ps.executeUpdate();
               } catch (Throwable var40) {
                  if (ps != null) {
                     try {
                        ps.close();
                     } catch (Throwable var37) {
                        var40.addSuppressed(var37);
                     }
                  }

                  throw var40;
               }

               if (ps != null) {
                  ps.close();
               }

               try {
                  ps = c.prepareStatement("INSERT INTO " + this.balancesTable + " (uuid, currency, balance) VALUES (?, ?, ?)");

                  try {
                     ps.setString(1, from.toString());
                     ps.setString(2, currency);
                     ps.setDouble(3, def);
                     ps.executeUpdate();
                  } catch (Throwable var41) {
                     if (ps != null) {
                        try {
                           ps.close();
                        } catch (Throwable var38) {
                           var41.addSuppressed(var38);
                        }
                     }

                     throw var41;
                  }

                  if (ps != null) {
                     ps.close();
                  }
               } catch (SQLException var42) {
               }

               PreparedStatement debitStatement = c.prepareStatement("UPDATE " + this.balancesTable + " SET balance = balance - ? WHERE uuid = ? AND currency = ? AND balance >= ?");
               int updatedRows;

               try {
                  debitStatement.setDouble(1, amount);
                  debitStatement.setString(2, from.toString());
                  debitStatement.setString(3, currency);
                  debitStatement.setDouble(4, amount);
                  updatedRows = debitStatement.executeUpdate();
               } catch (Throwable var39) {
                  if (debitStatement != null) {
                     try {
                        debitStatement.close();
                     } catch (Throwable var36) {
                        var39.addSuppressed(var36);
                     }
                  }

                  throw var39;
               }

               if (debitStatement != null) {
                  debitStatement.close();
               }

               if (updatedRows == 0) {
                  c.rollback();
                  DebitResult var50 = Storage.DebitResult.INSUFFICIENT;
                  return var50;
               }

               if (to != null) {
                  this.applyOne(c, new Op(to, currency, 0, amount, def));
               }

               c.commit();
               DebitResult var49 = Storage.DebitResult.OK;
               return var49;
            }

            c.rollback();
            var12 = Storage.DebitResult.OK;
         } catch (RuntimeException | SQLException e) {
            try {
               c.rollback();
            } catch (SQLException var35) {
            }

            throw e;
         } finally {
            try {
               c.setAutoCommit(oldAuto);
            } catch (SQLException var34) {
            }

         }

         return var12;
      }
   }

   public boolean wasApplied(String id) throws SQLException {
      synchronized(this.lock) {
         Connection c = this.conn();
         return this.alreadyApplied(c, id);
      }
   }

   private boolean alreadyApplied(Connection c, String id) throws SQLException {
      PreparedStatement ps = c.prepareStatement("SELECT 1 FROM " + this.opsTable + " WHERE id = ?");

      boolean var5;
      try {
         ps.setString(1, id);
         ResultSet rs = ps.executeQuery();

         try {
            var5 = rs.next();
         } catch (Throwable var9) {
            if (rs != null) {
               try {
                  rs.close();
               } catch (Throwable var8) {
                  var9.addSuppressed(var8);
               }
            }

            throw var9;
         }

         if (rs != null) {
            rs.close();
         }
      } catch (Throwable var10) {
         if (ps != null) {
            try {
               ps.close();
            } catch (Throwable var7) {
               var10.addSuppressed(var7);
            }
         }

         throw var10;
      }

      if (ps != null) {
         ps.close();
      }

      return var5;
   }

   public boolean saveName(UUID uuid, String name) {
      synchronized(this.lock) {
         boolean var5;
         try {
            PreparedStatement ps = this.conn().prepareStatement("REPLACE INTO " + this.playersTable + " (uuid, name) VALUES (?, ?)");

            try {
               ps.setString(1, uuid.toString());
               ps.setString(2, name);
               ps.executeUpdate();
               var5 = true;
            } catch (Throwable var9) {
               if (ps != null) {
                  try {
                     ps.close();
                  } catch (Throwable var8) {
                     var9.addSuppressed(var8);
                  }
               }

               throw var9;
            }

            if (ps != null) {
               ps.close();
            }
         } catch (SQLException e) {
            this.logger.log(Level.SEVERE, "Falha ao salvar o nome de " + uuid, e);
            return false;
         }

         return var5;
      }
   }

   public boolean apply(String id, List<Op> ops) throws SQLException {
      synchronized(this.lock) {
         Connection c = this.conn();
         boolean oldAuto = c.getAutoCommit();

         boolean var8;
         try {
            PreparedStatement ps;
            label286: {
               c.setAutoCommit(false);
               ps = c.prepareStatement("SELECT 1 FROM " + this.opsTable + " WHERE id = ?");

               try {
                  label273: {
                     ps.setString(1, id);
                     ResultSet rs = ps.executeQuery();

                     label247: {
                        try {
                           if (rs.next()) {
                              c.rollback();
                              var8 = false;
                              break label247;
                           }
                        } catch (Throwable var32) {
                           if (rs != null) {
                              try {
                                 rs.close();
                              } catch (Throwable var30) {
                                 var32.addSuppressed(var30);
                              }
                           }

                           throw var32;
                        }

                        if (rs != null) {
                           rs.close();
                        }
                        break label273;
                     }

                     if (rs != null) {
                        rs.close();
                     }
                     break label286;
                  }
               } catch (Throwable var33) {
                  if (ps != null) {
                     try {
                        ps.close();
                     } catch (Throwable var29) {
                        var33.addSuppressed(var29);
                     }
                  }

                  throw var33;
               }

               if (ps != null) {
                  ps.close();
               }

               ps = c.prepareStatement("INSERT INTO " + this.opsTable + " (id, created) VALUES (?, ?)");

               try {
                  ps.setString(1, id);
                  ps.setLong(2, System.currentTimeMillis());
                  ps.executeUpdate();
               } catch (Throwable var31) {
                  if (ps != null) {
                     try {
                        ps.close();
                     } catch (Throwable var28) {
                        var31.addSuppressed(var28);
                     }
                  }

                  throw var31;
               }

               if (ps != null) {
                  ps.close();
               }

               for(Op op : ops) {
                  this.applyOne(c, op);
               }

               c.commit();
               boolean var39 = true;
               return var39;
            }

            if (ps != null) {
               ps.close();
            }
         } catch (RuntimeException | SQLException e) {
            try {
               c.rollback();
            } catch (SQLException var27) {
            }

            throw e;
         } finally {
            try {
               c.setAutoCommit(oldAuto);
            } catch (SQLException var26) {
            }

         }

         return var8;
      }
   }

   private void applyOne(Connection c, Op op) throws SQLException {
      String update = op.type == 0 ? "UPDATE " + this.balancesTable + " SET balance = balance + ? WHERE uuid = ? AND currency = ?" : "UPDATE " + this.balancesTable + " SET balance = ? WHERE uuid = ? AND currency = ?";
      if (this.runUpdate(c, update, op) <= 0) {
         double initial = op.type == 0 ? op.def + op.value : op.value;

         try {
            PreparedStatement ps = c.prepareStatement("INSERT INTO " + this.balancesTable + " (uuid, currency, balance) VALUES (?, ?, ?)");

            try {
               ps.setString(1, op.uuid.toString());
               ps.setString(2, op.currency);
               ps.setDouble(3, initial);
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
         } catch (SQLException var11) {
            this.runUpdate(c, update, op);
         }

      }
   }

   private int runUpdate(Connection c, String sql, Op op) throws SQLException {
      PreparedStatement ps = c.prepareStatement(sql);

      int var5;
      try {
         ps.setDouble(1, op.value);
         ps.setString(2, op.uuid.toString());
         ps.setString(3, op.currency);
         var5 = ps.executeUpdate();
      } catch (Throwable var8) {
         if (ps != null) {
            try {
               ps.close();
            } catch (Throwable var7) {
               var8.addSuppressed(var7);
            }
         }

         throw var8;
      }

      if (ps != null) {
         ps.close();
      }

      return var5;
   }

   public void pruneOps(long olderThanMillis) {
      synchronized(this.lock) {
         try {
            PreparedStatement ps = this.conn().prepareStatement("DELETE FROM " + this.opsTable + " WHERE created < ?");

            try {
               ps.setLong(1, System.currentTimeMillis() - olderThanMillis);
               ps.executeUpdate();
            } catch (Throwable var9) {
               if (ps != null) {
                  try {
                     ps.close();
                  } catch (Throwable var8) {
                     var9.addSuppressed(var8);
                  }
               }

               throw var9;
            }

            if (ps != null) {
               ps.close();
            }
         } catch (SQLException e) {
            this.logger.log(Level.WARNING, "Falha ao limpar o registro de operações", e);
         }

      }
   }

   public PlayerRef findByName(String name) {
      synchronized(this.lock) {
         try {
            PreparedStatement ps;
            label93: {
               ps = this.conn().prepareStatement("SELECT uuid, name FROM " + this.playersTable + " WHERE LOWER(name) = LOWER(?)");

               PlayerRef var5;
               try {
                  ps.setString(1, name);
                  ResultSet rs = ps.executeQuery();

                  label86: {
                     try {
                        if (rs.next()) {
                           var5 = new PlayerRef(UUID.fromString(rs.getString(1)), rs.getString(2));
                           break label86;
                        }
                     } catch (Throwable var10) {
                        if (rs != null) {
                           try {
                              rs.close();
                           } catch (Throwable var9) {
                              var10.addSuppressed(var9);
                           }
                        }

                        throw var10;
                     }

                     if (rs != null) {
                        rs.close();
                     }
                     break label93;
                  }

                  if (rs != null) {
                     rs.close();
                  }
               } catch (Throwable var11) {
                  if (ps != null) {
                     try {
                        ps.close();
                     } catch (Throwable var8) {
                        var11.addSuppressed(var8);
                     }
                  }

                  throw var11;
               }

               if (ps != null) {
                  ps.close();
               }

               return var5;
            }

            if (ps != null) {
               ps.close();
            }
         } catch (SQLException e) {
            this.logger.log(Level.SEVERE, "Falha ao procurar jogador " + name, e);
         }

         return null;
      }
   }

   public List<TopEntry> top(String currency, int limit) {
      synchronized(this.lock) {
         List<TopEntry> list = new ArrayList<>();

         try {
            PreparedStatement ps = this.conn().prepareStatement("SELECT p.name, b.balance, b.uuid FROM " + this.balancesTable + " b LEFT JOIN " + this.playersTable + " p ON p.uuid = b.uuid WHERE b.currency = ? ORDER BY b.balance DESC LIMIT ?");

            try {
               ps.setString(1, currency);
               ps.setInt(2, limit);
               ResultSet rs = ps.executeQuery();

               String n;
               UUID id;
               try {
                  for(; rs.next(); list.add(new TopEntry(n == null ? "?" : n, rs.getDouble(2), id))) {
                     n = rs.getString(1);
                     id = null;

                     try {
                        String raw = rs.getString(3);
                        id = raw == null ? null : UUID.fromString(raw);
                     } catch (IllegalArgumentException var13) {
                     }
                  }
               } catch (Throwable var14) {
                  if (rs != null) {
                     try {
                        rs.close();
                     } catch (Throwable var12) {
                        var14.addSuppressed(var12);
                     }
                  }

                  throw var14;
               }

               if (rs != null) {
                  rs.close();
               }

            } catch (Throwable var15) {
               if (ps != null) {
                  try {
                     ps.close();
                  } catch (Throwable var11) {
                     var15.addSuppressed(var11);
                  }
               }

               throw var15;
            }

            if (ps != null) {
               ps.close();
            }
         } catch (SQLException e) {
            this.logger.log(Level.SEVERE, "Falha ao montar o TOP de " + currency, e);
            return null;
         }

         return list;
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
         ClassLoader[] loaders = new ClassLoader[]{Bukkit.getServer().getClass().getClassLoader(), Bukkit.class.getClassLoader(), Storage.class.getClassLoader()};

         for(String name : names) {
            for(ClassLoader cl : loaders) {
               try {
                  this.driver = (Driver)Class.forName(name, true, cl).newInstance();
                  return this.driver;
               } catch (Throwable var12) {
               }
            }
         }

         throw new SQLException("Driver JDBC não encontrado no servidor (" + names[0] + ").");
      }
   }

   public static final class TopEntry {
      public final String name;
      public final double balance;
      public final UUID uuid;

      public TopEntry(String name, double balance) {
         this(name, balance, (UUID)null);
      }

      public TopEntry(String name, double balance, UUID uuid) {
         this.name = name;
         this.balance = balance;
         this.uuid = uuid;
      }
   }

   public static final class PlayerRef {
      public final UUID uuid;
      public final String name;

      public PlayerRef(UUID uuid, String name) {
         this.uuid = uuid;
         this.name = name;
      }
   }

   public static final class Op {
      public static final int ADD = 0;
      public static final int SET = 1;
      public final UUID uuid;
      public final String currency;
      public final int type;
      public final double value;
      public final double def;

      public Op(UUID uuid, String currency, int type, double value, double def) {
         this.uuid = uuid;
         this.currency = currency;
         this.type = type;
         this.value = value;
         this.def = def;
      }
   }

   public static enum DebitResult {
      OK,
      INSUFFICIENT;

      // $FF: synthetic method
      private static DebitResult[] $values() {
         return new DebitResult[]{OK, INSUFFICIENT};
      }
   }
}
