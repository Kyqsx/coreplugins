package br.com.coreplugins.economias.sync;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.net.ssl.SSLSocketFactory;
import org.bukkit.configuration.ConfigurationSection;

public final class RedisSync {
   private final Logger logger;
   private final String host;
   private final int port;
   private final String username;
   private final String password;
   private final boolean ssl;
   private final String channel;
   private final int timeoutMs;
   private final Listener listener;
   private final String serverId = UUID.randomUUID().toString();
   private final BlockingQueue outbox = new LinkedBlockingQueue(10000);
   private volatile boolean running;
   private volatile Socket subSocket;
   private Thread subscriber;
   private Thread publisher;

   public RedisSync(Logger logger, ConfigurationSection cfg, Listener listener) {
      this.logger = logger;
      this.listener = listener;
      this.host = cfg.getString("host", "localhost");
      this.port = cfg.getInt("port", 6379);
      this.username = cfg.getString("username", "");
      this.password = cfg.getString("password", "");
      this.ssl = cfg.getBoolean("ssl", false);
      this.channel = cfg.getString("channel", "coreeconomias");
      this.timeoutMs = Math.max(500, cfg.getInt("timeout-ms", 2000));
   }

   public void start() {
      this.running = true;
      this.subscriber = new Thread(new Runnable() {
         public void run() {
            RedisSync.this.subscribeLoop();
         }
      }, "coreEconomias-redis-sub");
      this.subscriber.setDaemon(true);
      this.subscriber.start();
      this.publisher = new Thread(new Runnable() {
         public void run() {
            RedisSync.this.publishLoop();
         }
      }, "coreEconomias-redis-pub");
      this.publisher.setDaemon(true);
      this.publisher.start();
   }

   public void publish(UUID player) {
      if (this.running) {
         this.outbox.offer(this.serverId + "|" + player);
      }

   }

   public void close() {
      this.running = false;
      Socket s = this.subSocket;
      if (s != null) {
         try {
            s.close();
         } catch (IOException var3) {
         }
      }

      if (this.subscriber != null) {
         this.subscriber.interrupt();
      }

      if (this.publisher != null) {
         this.publisher.interrupt();
      }

   }

   private void subscribeLoop() {
      long backoff = 1000L;

      for(boolean warned = false; this.running; backoff = Math.min(backoff * 2L, 30000L)) {
         Socket s = null;

         try {
            s = this.connect();
            this.subSocket = s;
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            s.setSoTimeout(15000);
            send(out, "SUBSCRIBE", this.channel);
            warned = false;
            backoff = 1000L;
            this.logger.info("Redis conectado (" + this.host + ":" + this.port + "), canal '" + this.channel + "'.");
            this.listener.onReconnected();

            while(this.running) {
               int first;
               try {
                  first = in.read();
               } catch (SocketTimeoutException var15) {
                  send(out, "PING");
                  continue;
               }

               if (first < 0) {
                  throw new IOException("conexão encerrada pelo Redis");
               }

               this.handle(readReply(in, first));
            }
         } catch (RuntimeException | IOException e) {
            if (this.running && !warned) {
               this.logger.log(Level.WARNING, "Redis indisponível (" + ((Exception)e).getMessage() + "). A economia segue funcionando pelo banco; tentando reconectar.");
               warned = true;
            }
         } finally {
            this.subSocket = null;
            closeQuietly(s);
         }

         if (!this.running) {
            break;
         }

         try {
            Thread.sleep(backoff);
         } catch (InterruptedException var14) {
            break;
         }
      }

   }

   private void handle(Object reply) {
      if (reply instanceof List) {
         List<?> list = (List)reply;
         if (list.size() >= 3 && "message".equals(list.get(0))) {
            String payload = String.valueOf(list.get(2));
            int bar = payload.indexOf(124);
            if (bar > 0) {
               if (!payload.substring(0, bar).equals(this.serverId)) {
                  try {
                     this.listener.onRemoteChange(UUID.fromString(payload.substring(bar + 1)));
                  } catch (IllegalArgumentException var6) {
                  }

               }
            }
         }
      }
   }

   private void publishLoop() {
      Socket s = null;
      InputStream in = null;
      OutputStream out = null;
      boolean warned = false;

      while(this.running) {
         String msg;
         try {
            msg = (String)this.outbox.poll(1L, TimeUnit.SECONDS);
         } catch (InterruptedException var9) {
            break;
         }

         if (msg != null) {
            try {
               if (s == null || s.isClosed()) {
                  s = this.connect();
                  s.setSoTimeout(this.timeoutMs);
                  in = new BufferedInputStream(s.getInputStream());
                  out = s.getOutputStream();
               }

               send(out, "PUBLISH", this.channel, msg);
               readReply(in);
               warned = false;
            } catch (RuntimeException | IOException e) {
               closeQuietly(s);
               s = null;
               if (!warned && this.running) {
                  this.logger.log(Level.WARNING, "Falha ao publicar no Redis (" + ((Exception)e).getMessage() + "); outros servidores atualizarão pelo resync periódico.");
                  warned = true;
               }

               try {
                  Thread.sleep(1000L);
               } catch (InterruptedException var8) {
                  break;
               }
            }
         }
      }

      closeQuietly(s);
   }

   private Socket connect() throws IOException {
      Socket raw = new Socket();
      raw.setTcpNoDelay(true);
      raw.setKeepAlive(true);
      raw.connect(new InetSocketAddress(this.host, this.port), this.timeoutMs);
      Socket s = raw;
      if (this.ssl) {
         s = ((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(raw, this.host, this.port, true);
      }

      try {
         s.setSoTimeout(this.timeoutMs);
         if (this.password != null && !this.password.isEmpty()) {
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            if (this.username != null && !this.username.isEmpty()) {
               send(out, "AUTH", this.username, this.password);
            } else {
               send(out, "AUTH", this.password);
            }

            readReply(in);
         }

         return s;
      } catch (RuntimeException | IOException e) {
         closeQuietly(s);
         throw e;
      }
   }

   private static void send(OutputStream out, String... args) throws IOException {
      ByteArrayOutputStream buf = new ByteArrayOutputStream();
      buf.write(("*" + args.length + "\r\n").getBytes(StandardCharsets.UTF_8));

      for(String a : args) {
         byte[] b = a.getBytes(StandardCharsets.UTF_8);
         buf.write(("$" + b.length + "\r\n").getBytes(StandardCharsets.UTF_8));
         buf.write(b);
         buf.write("\r\n".getBytes(StandardCharsets.UTF_8));
      }

      out.write(buf.toByteArray());
      out.flush();
   }

   private static String readLine(InputStream in) throws IOException {
      ByteArrayOutputStream line = new ByteArrayOutputStream();

      while(true) {
         int b = in.read();
         if (b < 0) {
            throw new IOException("conexão encerrada pelo Redis");
         }

         if (b == 13) {
            int n = in.read();
            if (n == 10) {
               return new String(line.toByteArray(), StandardCharsets.UTF_8);
            }

            line.write(b);
            if (n < 0) {
               throw new IOException("conexão encerrada pelo Redis");
            }

            line.write(n);
         } else {
            line.write(b);
         }
      }
   }

   private static Object readReply(InputStream in) throws IOException {
      int type = in.read();
      if (type < 0) {
         throw new IOException("conexão encerrada pelo Redis");
      } else {
         return readReply(in, type);
      }
   }

   private static Object readReply(InputStream in, int type) throws IOException {
      String line = readLine(in);
      switch (type) {
         case 36:
            int len = Integer.parseInt(line);
            if (len < 0) {
               return null;
            } else if (len > 1048576) {
               throw new IOException("resposta grande demais");
            } else {
               byte[] data = new byte[len];

               int r;
               for(int off = 0; off < len; off += r) {
                  r = in.read(data, off, len - off);
                  if (r < 0) {
                     throw new IOException("conexão encerrada pelo Redis");
                  }
               }

               readLine(in);
               return new String(data, StandardCharsets.UTF_8);
            }
         case 42:
            int n = Integer.parseInt(line);
            if (n < 0) {
               return null;
            } else {
               if (n > 1024) {
                  throw new IOException("resposta grande demais");
               }

               List<Object> list = new ArrayList(n);

               for(int i = 0; i < n; ++i) {
                  list.add(readReply(in));
               }

               return list;
            }
         case 43:
            return line;
         case 45:
            throw new IOException("Redis: " + line);
         case 58:
            return Long.valueOf(line);
         default:
            throw new IOException("resposta Redis desconhecida: " + (char)type);
      }
   }

   private static void closeQuietly(Socket s) {
      if (s != null) {
         try {
            s.close();
         } catch (IOException var2) {
         }
      }

   }

   public interface Listener {
      void onRemoteChange(UUID var1);

      void onReconnected();
   }
}
