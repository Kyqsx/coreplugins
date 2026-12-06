package br.com.coreplugins.server.store.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SecurityAlerts {
   private static final Logger log = LoggerFactory.getLogger(SecurityAlerts.class);
   private static final long DEFAULT_COOLDOWN_MILLIS = 600000L;
   private final String webhook;
   private final ObjectMapper json = new ObjectMapper();
   private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).build();
   private final Map<String, Long> lastSent = new ConcurrentHashMap<>();
   private final ThreadPoolExecutor pool;

   public SecurityAlerts(@Value("${store.security-webhook-url:}") String webhook) {
      this.pool = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue(20), (r) -> {
         Thread t = new Thread(r, "security-alerts");
         t.setDaemon(true);
         return t;
      }, new ThreadPoolExecutor.DiscardPolicy());
      String w = webhook == null ? "" : webhook.trim();
      if (!w.isEmpty() && !w.matches("^https://(discord|discordapp)\\.com/api/webhooks/[A-Za-z0-9/_-]+$")) {
         log.warn("store.security-webhook-url não parece um webhook do Discord: alertas de segurança desligados.");
         w = "";
      }

      this.webhook = w;
      if (w.isEmpty()) {
         log.info("Alertas de segurança desligados (defina SECURITY_WEBHOOK_URL para receber no Discord).");
      }

   }

   public void notify(Level level, String key, String title, String... fields) {
      this.notify(level, key, 600000L, title, fields);
   }

   public void notify(Level level, String key, long cooldownMillis, String title, String... fields) {
      if (!this.webhook.isEmpty()) {
         long now = System.currentTimeMillis();
         if (key != null) {
            Long last = (Long)this.lastSent.get(key);
            if (last != null && now - last < cooldownMillis) {
               return;
            }

            this.lastSent.put(key, now);
            if (this.lastSent.size() > 5000) {
               this.lastSent.values().removeIf((t) -> now - t > 3600000L);
            }
         }

         List<Map<String, Object>> list = new ArrayList();

         for(int i = 0; i + 1 < fields.length; i += 2) {
            Map<String, Object> f = new LinkedHashMap();
            f.put("name", clean(fields[i], 60));
            String v = clean(fields[i + 1], 200);
            f.put("value", v.isBlank() ? "—" : "`" + v + "`");
            f.put("inline", true);
            list.add(f);
         }

         Map<String, Object> embed = new LinkedHashMap();
         embed.put("title", clean(title, 250));
         embed.put("color", level.color);
         embed.put("fields", list);
         embed.put("timestamp", Instant.now().toString());
         embed.put("footer", Map.of("text", "CorePlugins · segurança"));
         Map<String, Object> payload = Map.of("allowed_mentions", Map.of("parse", List.of()), "embeds", List.of(embed));
         this.pool.execute(() -> this.send(payload));
      }
   }

   private void send(Map payload) {
      try {
         HttpRequest req = HttpRequest.newBuilder(URI.create(this.webhook)).timeout(Duration.ofSeconds(8L)).header("Content-Type", "application/json").POST(BodyPublishers.ofString(this.json.writeValueAsString(payload))).build();
         HttpResponse<Void> res = this.http.send(req, BodyHandlers.discarding());
         if (res.statusCode() >= 300) {
            log.warn("Webhook de segurança respondeu {}", res.statusCode());
         }
      } catch (Exception e) {
         log.warn("Não foi possível enviar o alerta de segurança: {}", e.getClass().getSimpleName());
      }

   }

   public static String maskEmail(String email) {
      if (email != null && !email.isBlank()) {
         String e = email.trim();
         int at = e.lastIndexOf(64);
         if (at <= 0) {
            return e.length() <= 1 ? "*" : e.charAt(0) + "***";
         } else {
            char var10000 = e.charAt(0);
            return var10000 + "***" + e.substring(at);
         }
      } else {
         return "";
      }
   }

   static String clean(String s, int max) {
      if (s == null) {
         return "";
      } else {
         String c = s.replaceAll("\\p{Cntrl}", " ").replace('`', '\'').trim();
         return c.length() <= max ? c : c.substring(0, max - 1) + "…";
      }
   }

   public static enum Level {
      INFO(3066993),
      WARN(15105570),
      CRITICAL(15158332);

      final int color;

      private Level(int color) {
         this.color = color;
      }

      // $FF: synthetic method
      private static Level[] $values() {
         return new Level[]{INFO, WARN, CRITICAL};
      }
   }
}
