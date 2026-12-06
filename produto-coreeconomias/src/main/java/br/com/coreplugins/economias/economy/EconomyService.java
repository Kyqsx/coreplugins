package br.com.coreplugins.economias.economy;

import br.com.coreplugins.economias.storage.Storage;
import br.com.coreplugins.economias.sync.RedisSync;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class EconomyService {
   private static final long OPS_RETENTION_MS = 2592000000L;
   private final Logger logger;
   private final Storage storage;
   private final CurrencyManager currencies;
   private final File pendingFile;
   private final Object lock = new Object();
   private final Map<UUID, Map<String, Double>> cache = new ConcurrentHashMap<>();
   private final Map<UUID, String> names = new ConcurrentHashMap<>();
   private final Set<UUID> online = ConcurrentHashMap.newKeySet();
   private final Set<UUID> namesToSave = ConcurrentHashMap.newKeySet();
   private final Map<UUID, Integer> pending = new HashMap<>();
   private final LinkedBlockingDeque<Task> queue = new LinkedBlockingDeque<>();
   private final AtomicInteger replayRemaining = new AtomicInteger();
   private final Thread writer;
   private final List<Debit> unknownDebits = new ArrayList<>();
   private volatile RedisSync sync;
   private volatile boolean running = true;
   private volatile boolean strict;
   private volatile long debitTimeoutMs = 3000L;
   private volatile boolean dbHealthy = true;
   private volatile Task inFlight;
   private volatile long lastPrune;
   private long lastHousekeeping;

   public EconomyService(Logger logger, Storage storage, CurrencyManager currencies, File dataFolder) {
      this.logger = logger;
      this.storage = storage;
      this.currencies = currencies;
      this.pendingFile = new File(dataFolder, "pending-ops.log");
      this.replayPendingFile();
      this.writer = new Thread(new Runnable() {
         public void run() {
            EconomyService.this.writerLoop();
         }
      }, "coreEconomias-writer");
      this.writer.setDaemon(true);
      this.writer.start();
   }

   public void setSync(RedisSync sync) {
      this.sync = sync;
   }

   public void setStrict(boolean strict, long timeoutMs) {
      this.strict = strict;
      this.debitTimeoutMs = Math.max(500L, timeoutMs);
   }

   public boolean isStrict() {
      return this.strict;
   }

   public void load(UUID id, String name) throws SQLException {
      this.names.put(id, name);
      this.online.add(id);
      Map<String, Double> db = this.storage.loadBalances(id);
      synchronized(this.lock) {
         if (!this.cache.containsKey(id) || this.pendingCount(id) == 0) {
            this.cache.put(id, this.fill(db));
         }
      }

      if (!this.storage.saveName(id, name)) {
         this.namesToSave.add(id);
      }

   }

   public void unload(UUID id) {
      this.online.remove(id);
      synchronized(this.lock) {
         if (this.pendingCount(id) == 0) {
            this.cache.remove(id);
            this.names.remove(id);
         }

      }
   }

   public double get(UUID id, Currency c) {
      Map<String, Double> m = this.balances(id);
      if (m == null) {
         return (double)0.0F;
      } else {
         Double v = (Double)m.get(c.getId());
         if (v == null) {
            v = c.getDefaultBalance();
            m.put(c.getId(), v);
         }

         return v;
      }
   }

   public boolean has(UUID id, Currency c, double amount) {
      return this.get(id, c) >= amount;
   }

   public boolean set(UUID id, Currency c, double amount) {
      if (!Double.isNaN(amount) && !Double.isInfinite(amount) && !(amount < (double)0.0F) && this.running) {
         synchronized(this.lock) {
            Map<String, Double> m = this.balances(id);
            if (m == null) {
               return false;
            } else {
               m.put(c.getId(), amount);
               this.enqueue(Collections.singletonList(new Storage.Op(id, c.getId(), 1, amount, c.getDefaultBalance())));
               return true;
            }
         }
      } else {
         return false;
      }
   }

   public boolean add(UUID id, Currency c, double amount) {
      if (amount > (double)0.0F && !Double.isInfinite(amount) && this.running) {
         synchronized(this.lock) {
            Map<String, Double> m = this.balances(id);
            if (m == null) {
               return false;
            } else {
               double next = this.get(id, c) + amount;
               if (Double.isInfinite(next)) {
                  return false;
               } else {
                  m.put(c.getId(), next);
                  this.enqueue(Collections.singletonList(new Storage.Op(id, c.getId(), 0, amount, c.getDefaultBalance())));
                  return true;
               }
            }
         }
      } else {
         return false;
      }
   }

   public boolean remove(UUID id, Currency c, double amount) {
      return this.tryRemove(id, c, amount) == EconomyService.Result.OK;
   }

   public boolean transfer(UUID from, UUID to, Currency c, double amount) {
      return this.tryTransfer(from, to, c, amount) == EconomyService.Result.OK;
   }

   public Result tryRemove(UUID id, Currency c, double amount) {
      if (amount > (double)0.0F && !Double.isInfinite(amount) && this.running) {
         if (this.strict) {
            return this.debit(id, (UUID)null, c, amount);
         } else {
            synchronized(this.lock) {
               Map<String, Double> m = this.balances(id);
               if (m == null) {
                  return EconomyService.Result.ERROR;
               } else {
                  double cur = this.get(id, c);
                  if (cur < amount) {
                     return EconomyService.Result.INSUFFICIENT;
                  } else {
                     m.put(c.getId(), cur - amount);
                     this.enqueue(Collections.singletonList(new Storage.Op(id, c.getId(), 0, -amount, c.getDefaultBalance())));
                     return EconomyService.Result.OK;
                  }
               }
            }
         }
      } else {
         return EconomyService.Result.ERROR;
      }
   }

   public Result tryTransfer(UUID from, UUID to, Currency c, double amount) {
      if (amount > (double)0.0F && !Double.isInfinite(amount) && !from.equals(to) && this.running) {
         if (this.strict) {
            return this.debit(from, to, c, amount);
         } else {
            synchronized(this.lock) {
               Map<String, Double> a = this.balances(from);
               Map<String, Double> b = this.balances(to);
               if (a != null && b != null) {
                  double curA = this.get(from, c);
                  double nextB = this.get(to, c) + amount;
                  if (Double.isInfinite(nextB)) {
                     return EconomyService.Result.ERROR;
                  } else if (curA < amount) {
                     return EconomyService.Result.INSUFFICIENT;
                  } else {
                     a.put(c.getId(), curA - amount);
                     b.put(c.getId(), nextB);
                     List<Storage.Op> ops = new ArrayList(2);
                     ops.add(new Storage.Op(from, c.getId(), 0, -amount, c.getDefaultBalance()));
                     ops.add(new Storage.Op(to, c.getId(), 0, amount, c.getDefaultBalance()));
                     this.enqueue(ops);
                     return EconomyService.Result.OK;
                  }
               } else {
                  return EconomyService.Result.ERROR;
               }
            }
         }
      } else {
         return EconomyService.Result.ERROR;
      }
   }

   private Result debit(UUID from, UUID to, Currency c, double amount) {
      if (!this.dbHealthy) {
         return EconomyService.Result.ERROR;
      } else {
         Debit d;
         synchronized(this.lock) {
            Map<String, Double> a = this.balances(from);
            if (a == null) {
               return EconomyService.Result.ERROR;
            }

            if (this.get(from, c) < amount) {
               return EconomyService.Result.INSUFFICIENT;
            }

            if (to != null && (this.balances(to) == null || Double.isInfinite(this.get(to, c) + amount))) {
               return EconomyService.Result.ERROR;
            }

            d = new Debit(UUID.randomUUID().toString(), from, to, c.getId(), amount, c.getDefaultBalance());
            this.bumpPending(from);
            if (to != null) {
               this.bumpPending(to);
            }

            this.queue.add(new Task(d.id, (List)null, (UUID)null, false, d));
         }

         long end = System.nanoTime() + this.debitTimeoutMs * 1000000L;
         synchronized(d) {
            try {
               while(!d.done) {
                  long left = (end - System.nanoTime()) / 1000000L;
                  if (left <= 0L) {
                     break;
                  }

                  d.wait(left);
               }

               if (!d.done && !d.started) {
                  d.cancelled = true;
                  Result var10000 = EconomyService.Result.ERROR;
                  return var10000;
               }

               long end2 = System.nanoTime() + 8000000000L;

               while(!d.done) {
                  long left = (end2 - System.nanoTime()) / 1000000L;
                  if (left <= 0L) {
                     break;
                  }

                  d.wait(left);
               }
            } catch (InterruptedException var15) {
               Thread.currentThread().interrupt();
            }

            if (d.done) {
               return d.result;
            } else {
               d.abandoned = true;
               this.logger.severe("Débito " + d.id + " sem resposta do banco; recusado. Se constar no banco, será estornado.");
               return EconomyService.Result.ERROR;
            }
         }
      }
   }

   public Storage.PlayerRef findPlayer(String name) {
      Storage.PlayerRef ref = this.storage.findByName(name);
      if (ref != null) {
         this.names.putIfAbsent(ref.uuid, ref.name);
      }

      return ref;
   }

   public boolean preload(UUID id) {
      return this.balances(id) != null;
   }

   public String nameOf(UUID id) {
      return (String)this.names.get(id);
   }

   public void onRemoteChange(UUID id) {
      if (this.running && this.cache.containsKey(id)) {
         this.queue.add(new Task(null, null, id, false));
      }

   }

   public void resyncOnline() {
      if (this.running) {
         for(UUID id : this.online) {
            if (this.cache.containsKey(id)) {
               this.queue.add(new Task(null, null, id, false));
            }
         }

      }
   }

   public void maintenance() {
      for (UUID id : new ArrayList<>(this.namesToSave)) {
         String n = this.names.get(id);
         if (n == null || this.storage.saveName(id, n)) {
            this.namesToSave.remove(id);
         }
      }

      synchronized(this.lock) {
         for (UUID id : new ArrayList<>(this.cache.keySet())) {
            if (!this.online.contains(id) && this.pendingCount(id) == 0) {
               this.cache.remove(id);
               this.names.remove(id);
            }
         }
      }

      long now = System.currentTimeMillis();
      if (now - this.lastPrune > 3600000L) {
         this.lastPrune = now;
         this.storage.pruneOps(2592000000L);
      }

   }

   public void shutdown() {
      this.running = false;
      this.writer.interrupt();

      try {
         this.writer.join(15000L);
      } catch (InterruptedException var9) {
         Thread.currentThread().interrupt();
      }

      List<Task> left = new ArrayList();
      Task flying = this.inFlight;
      if (flying != null && flying.ops != null) {
         left.add(flying);
      }

      this.queue.drainTo(left);
      List<Task> toSave = new ArrayList();

      for(Task t : left) {
         if (t.ops != null) {
            toSave.add(t);
         } else if (t.debit != null) {
            synchronized(t.debit) {
               if (!t.debit.done) {
                  t.debit.cancelled = true;
                  t.debit.done = true;
                  t.debit.result = EconomyService.Result.ERROR;
                  t.debit.notifyAll();
               }
            }
         }
      }

      if (!toSave.isEmpty()) {
         this.persistPending(toSave);
      }

   }

   private void enqueue(List<Storage.Op> ops) {
      Set<UUID> who = new LinkedHashSet<>();

      for(Storage.Op op : ops) {
         who.add(op.uuid);
      }

      for(UUID id : who) {
         this.bumpPending(id);
      }

      this.queue.add(new Task(UUID.randomUUID().toString(), ops, (UUID)null, false));
   }

   private void bumpPending(UUID id) {
      Integer n = (Integer)this.pending.get(id);
      this.pending.put(id, n == null ? 1 : n + 1);
   }

   private void dropPending(UUID id) {
      synchronized(this.lock) {
         int n = this.pendingCount(id) - 1;
         if (n <= 0) {
            this.pending.remove(id);
         } else {
            this.pending.put(id, n);
         }

      }
   }

   private void applyLocal(UUID id, String currency, double delta, double def) {
      synchronized(this.lock) {
         Map<String, Double> m = this.cache.get(id);
         if (m != null) {
            Double cur = (Double)m.get(currency);
            m.put(currency, (cur == null ? def : cur) + delta);
         }

      }
   }

   private int pendingCount(UUID id) {
      Integer n = (Integer)this.pending.get(id);
      return n == null ? 0 : n;
   }

   private void writerLoop() {
      long backoff = 500L;

      while(true) {
         Task t;
         try {
            t = (Task)this.queue.poll(500L, TimeUnit.MILLISECONDS);
         } catch (InterruptedException var8) {
            t = (Task)this.queue.poll();
         }

         long now = System.currentTimeMillis();
         if (this.running && now - this.lastHousekeeping > 2000L) {
            this.lastHousekeeping = now;
            this.housekeeping();
         }

         if (t == null) {
            if (!this.running) {
               return;
            }
         } else {
            this.inFlight = t;
            if (t.refresh != null) {
               this.reconcile(t.refresh, false);
               this.inFlight = null;
            } else if (t.debit != null) {
               this.runDebit(t.debit);
               this.inFlight = null;
            } else {
               try {
                  this.storage.apply(t.id, t.ops);
                  this.dbHealthy = true;
               } catch (RuntimeException | SQLException e) {
                  this.dbHealthy = false;
                  this.logger.log(Level.SEVERE, "Falha ao gravar no banco; as alterações ficam na fila e serão repetidas.", e);
                  this.queue.addFirst(t);
                  this.inFlight = null;
                  if (!this.running) {
                     return;
                  }

                  try {
                     Thread.sleep(backoff);
                  } catch (InterruptedException var9) {
                  }

                  backoff = Math.min(backoff * 2L, 10000L);
                  continue;
               }

               backoff = 500L;
               this.afterApplied(t);
               this.inFlight = null;
            }
         }
      }
   }

   private void runDebit(Debit d) {
      boolean skip;
      synchronized(d) {
         if (d.cancelled) {
            d.done = true;
            d.result = EconomyService.Result.ERROR;
            d.notifyAll();
            skip = true;
         } else {
            d.started = true;
            skip = false;
         }
      }

      if (skip) {
         this.dropPending(d.from);
         if (d.to != null) {
            this.dropPending(d.to);
         }

      } else {
         boolean unknown = false;

         Result outcome;
         try {
            Storage.DebitResult r = this.storage.debit(d.id, d.from, d.currency, d.amount, d.def, d.to);
            outcome = r == Storage.DebitResult.OK ? EconomyService.Result.OK : EconomyService.Result.INSUFFICIENT;
            this.dbHealthy = true;
         } catch (RuntimeException | SQLException e) {
            this.dbHealthy = false;
            this.logger.log(Level.SEVERE, "Falha no débito " + d.id + " (" + d.amount + " de " + d.from + ").", e);

            try {
               outcome = this.storage.wasApplied(d.id) ? EconomyService.Result.OK : EconomyService.Result.ERROR;
               this.dbHealthy = true;
            } catch (RuntimeException | SQLException var8) {
               outcome = EconomyService.Result.ERROR;
               unknown = true;
            }
         }

         boolean refund;
         synchronized(d) {
            d.done = true;
            d.result = outcome;
            refund = d.abandoned && outcome == EconomyService.Result.OK;
            d.notifyAll();
         }

         if (outcome == EconomyService.Result.OK) {
            this.applyLocal(d.from, d.currency, -d.amount, d.def);
            if (d.to != null) {
               this.applyLocal(d.to, d.currency, d.amount, d.def);
            }
         }

         this.dropPending(d.from);
         if (d.to != null) {
            this.dropPending(d.to);
         }

         if (unknown) {
            this.unknownDebits.add(d);
            this.logger.severe("Não foi possível confirmar se o débito " + d.id + " foi aplicado; será conferido quando o banco voltar.");
         }

         if (refund) {
            this.refund(d);
         }

         this.afterDebit(d);
      }
   }

   private void afterDebit(Debit d) {
      Set<UUID> who = new LinkedHashSet<>();
      who.add(d.from);
      if (d.to != null) {
         who.add(d.to);
      }

      for(UUID id : who) {
         this.reconcile(id, true);
         RedisSync s = this.sync;
         if (s != null) {
            s.publish(id);
         }
      }

   }

   private void refund(Debit d) {
      this.logger.severe("Estornando débito " + d.id + " (" + d.amount + " de " + d.from + "): foi aplicado depois de recusado.");
      List<Storage.Op> ops = new ArrayList(2);
      ops.add(new Storage.Op(d.from, d.currency, 0, d.amount, d.def));
      if (d.to != null) {
         ops.add(new Storage.Op(d.to, d.currency, 0, -d.amount, d.def));
      }

      synchronized(this.lock) {
         this.applyLocal(d.from, d.currency, d.amount, d.def);
         if (d.to != null) {
            this.applyLocal(d.to, d.currency, -d.amount, d.def);
         }

         this.enqueue(ops);
      }
   }

   private void housekeeping() {
      if (!this.dbHealthy) {
         try {
            this.storage.loadBalances(new UUID(0L, 0L));
            this.dbHealthy = true;
            this.logger.info("Banco de dados voltou a responder.");
         } catch (RuntimeException | SQLException var5) {
            return;
         }
      }

      Iterator<Debit> it = this.unknownDebits.iterator();

      while(it.hasNext()) {
         Debit d = (Debit)it.next();

         try {
            if (this.storage.wasApplied(d.id)) {
               this.refund(d);
            }

            it.remove();
         } catch (RuntimeException | SQLException var4) {
            return;
         }
      }

   }

   private void afterApplied(Task t) {
      Set<UUID> who = new LinkedHashSet<>();

      for(Storage.Op op : t.ops) {
         who.add(op.uuid);
      }

      for(UUID id : who) {
         this.dropPending(id);
      }

      for(UUID id : who) {
         this.reconcile(id, true);
         RedisSync s = this.sync;
         if (s != null) {
            s.publish(id);
         }
      }

      if (t.replayed && this.replayRemaining.decrementAndGet() == 0) {
         if (!this.pendingFile.delete()) {
            this.logger.warning("Não foi possível apagar " + this.pendingFile.getName() + " (será ignorado por já constar no banco).");
         } else {
            this.logger.info("Operações pendentes reenviadas ao banco.");
         }
      }

   }

   private void reconcile(UUID id, boolean afterWrite) {
      Map<String, Double> db;
      try {
         db = this.storage.loadBalances(id);
         this.dbHealthy = true;
      } catch (SQLException e) {
         this.logger.log(Level.WARNING, "Não foi possível reler o saldo de " + id + " (tenta no próximo ciclo).", e);
         return;
      }

      for (Map.Entry<String, Double> e : afterWrite ? db.entrySet() : Collections.<Map.Entry<String, Double>>emptySet()) {
         if (e.getValue() < (double)0.0F) {
            this.logger.warning("Saldo negativo de " + id + " em '" + e.getKey() + "' (" + e.getValue() + "): gasto simultâneo em dois servidores. Confira o jogador.");
         }
      }

      synchronized(this.lock) {
         if (this.pendingCount(id) <= 0) {
            if (!this.online.contains(id)) {
               if (afterWrite) {
                  this.cache.remove(id);
                  this.names.remove(id);
               }

            } else {
               if (this.cache.containsKey(id)) {
                  this.cache.put(id, this.fill(db));
               }

            }
         }
      }
   }

   private void persistPending(List<Task> tasks) {
      try {
         Writer w = new OutputStreamWriter(new FileOutputStream(this.pendingFile, true), StandardCharsets.UTF_8);

         try {
            for(Task t : tasks) {
               StringBuilder sb = (new StringBuilder(t.id)).append('|');
               boolean first = true;

               for(Storage.Op op : t.ops) {
                  if (!first) {
                     sb.append(';');
                  }

                  first = false;
                  sb.append(op.uuid).append(',').append(URLEncoder.encode(op.currency, "UTF-8")).append(',').append(op.type).append(',').append(Double.toString(op.value)).append(',').append(Double.toString(op.def));
               }

               w.write(sb.append('\n').toString());
            }

            this.logger.severe(tasks.size() + " grupo(s) de alterações não puderam ser gravados no banco e foram guardados em " + this.pendingFile.getName() + "; serão reenviados no próximo início.");
         } catch (Throwable var10) {
            try {
               w.close();
            } catch (Throwable var9) {
               var10.addSuppressed(var9);
            }

            throw var10;
         }

         w.close();
      } catch (IOException e) {
         this.logger.log(Level.SEVERE, "FALHA ao guardar as alterações pendentes em " + this.pendingFile.getAbsolutePath(), e);
      }

   }

   private void replayPendingFile() {
      if (this.pendingFile.isFile()) {
         List<Task> tasks = new ArrayList<>();

         try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(this.pendingFile), StandardCharsets.UTF_8));

            String line;
            try {
               while((line = r.readLine()) != null) {
                  if (!line.isEmpty()) {
                     try {
                        int bar = line.indexOf(124);
                        String id = line.substring(0, bar);
                        List<Storage.Op> ops = new ArrayList<>();

                        for(String part : line.substring(bar + 1).split(";")) {
                           String[] f = part.split(",");
                           ops.add(new Storage.Op(UUID.fromString(f[0]), URLDecoder.decode(f[1], "UTF-8"), Integer.parseInt(f[2]), Double.parseDouble(f[3]), Double.parseDouble(f[4])));
                        }

                        tasks.add(new Task(id, ops, (UUID)null, true));
                     } catch (RuntimeException var15) {
                        this.logger.severe("Linha inválida em " + this.pendingFile.getName() + " ignorada: " + line);
                     }
                  }
               }
            } catch (Throwable var16) {
               try {
                  r.close();
               } catch (Throwable var13) {
                  var16.addSuppressed(var13);
               }

               throw var16;
            }

            r.close();
         } catch (IOException e) {
            this.logger.log(Level.SEVERE, "Não foi possível ler " + this.pendingFile.getAbsolutePath(), e);
            return;
         }

         if (!tasks.isEmpty()) {
            this.replayRemaining.set(tasks.size());
            synchronized(this.lock) {
               for(Task t : tasks) {
                  Set<UUID> per = new HashSet<>();

                  for(Storage.Op op : t.ops) {
                     per.add(op.uuid);
                  }

                  for(UUID id : per) {
                     Integer n = (Integer)this.pending.get(id);
                     this.pending.put(id, n == null ? 1 : n + 1);
                  }
               }
            }

            this.queue.addAll(tasks);
            this.logger.warning(tasks.size() + " grupo(s) de alterações pendentes de uma sessão anterior serão reenviados ao banco.");
         }
      }
   }

   private Map<String, Double> fill(Map<String, Double> db) {
      Map<String, Double> map = new ConcurrentHashMap<>(db);

      for(Currency c : this.currencies.all()) {
         if (!map.containsKey(c.getId())) {
            map.put(c.getId(), c.getDefaultBalance());
         }
      }

      return map;
   }

   private Map<String, Double> balances(UUID id) {
      Map<String, Double> map = this.cache.get(id);
      if (map != null) {
         return map;
      } else {
         synchronized(this.lock) {
            map = this.cache.get(id);
            if (map != null) {
               return map;
            } else {
               try {
                  map = this.fill(this.storage.loadBalances(id));
               } catch (SQLException e) {
                  this.logger.log(Level.SEVERE, "Não foi possível carregar os saldos de " + id, e);
                  return null;
               }

               this.cache.put(id, map);
               return map;
            }
         }
      }
   }

   public static enum Result {
      OK,
      INSUFFICIENT,
      ERROR;

      // $FF: synthetic method
      private static Result[] $values() {
         return new Result[]{OK, INSUFFICIENT, ERROR};
      }
   }

   private static final class Debit {
      final String id;
      final UUID from;
      final UUID to;
      final String currency;
      final double amount;
      final double def;
      boolean started;
      boolean cancelled;
      boolean done;
      boolean abandoned;
      Result result;

      Debit(String id, UUID from, UUID to, String currency, double amount, double def) {
         this.result = EconomyService.Result.ERROR;
         this.id = id;
         this.from = from;
         this.to = to;
         this.currency = currency;
         this.amount = amount;
         this.def = def;
      }
   }

   private static final class Task {
      final String id;
      final List<Storage.Op> ops;
      final UUID refresh;
      final boolean replayed;
      final Debit debit;

      Task(String id, List<Storage.Op> ops, UUID refresh, boolean replayed) {
         this(id, ops, refresh, replayed, (Debit)null);
      }

      Task(String id, List<Storage.Op> ops, UUID refresh, boolean replayed, Debit debit) {
         this.id = id;
         this.ops = ops;
         this.refresh = refresh;
         this.replayed = replayed;
         this.debit = debit;
      }
   }
}
