package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.store.StoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class BugNotifier {
   private static final Logger log = LoggerFactory.getLogger(BugNotifier.class);
   private final String webhook;
   private final String publicUrl;
   private final ObjectMapper json = new ObjectMapper();
   private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).build();
   private final ExecutorService pool = Executors.newSingleThreadExecutor((r) -> {
      Thread t = new Thread(r, "bug-notifier");
      t.setDaemon(true);
      return t;
   });

   public BugNotifier(@Value("${store.bug-webhook-url:}") String webhook, StoreProperties store) {
      String w = webhook == null ? "" : webhook.trim();
      if (!w.isEmpty() && !w.matches("^https://(discord|discordapp)\\.com/api/webhooks/[A-Za-z0-9/_-]+$")) {
         log.warn("store.bug-webhook-url não parece um webhook do Discord: notificações de bug desligadas.");
         w = "";
      }

      this.webhook = w;
      this.publicUrl = store.publicUrl() == null ? "" : store.publicUrl().replaceAll("/+$", "");
   }

   public void newReport(Customer customer, BugReportService.BugView bug) {
      if (!this.webhook.isEmpty()) {
         this.pool.execute(() -> {
            try {
               Map<String, Object> embed = new LinkedHashMap();
               embed.put("title", cut("Bug #" + bug.id() + ": " + bug.title(), 250));
               embed.put("description", cut(bug.description(), 1500));
               embed.put("color", 15105570);
               if (!this.publicUrl.isEmpty()) {
                  embed.put("url", this.publicUrl + "/#/admin");
               }

               List<Map<String, Object>> fields = new ArrayList();
               fields.add(field("Cliente", cut(customer.getName() + " <" + customer.getEmail() + ">", 200)));
               if (bug.productName() != null) {
                  fields.add(field("Plugin", cut(bug.productName(), 100)));
               }

               if (bug.platform() != null) {
                  fields.add(field("Plataforma", bug.platform()));
               }

               fields.add(field("Anexos", String.valueOf(bug.attachments().size())));
               embed.put("fields", fields);
               Map<String, Object> payload = Map.of("allowed_mentions", Map.of("parse", List.of()), "embeds", List.of(embed));
               HttpRequest req = HttpRequest.newBuilder(URI.create(this.webhook)).timeout(Duration.ofSeconds(8L)).header("Content-Type", "application/json").POST(BodyPublishers.ofString(this.json.writeValueAsString(payload))).build();
               HttpResponse<Void> res = this.http.send(req, BodyHandlers.discarding());
               if (res.statusCode() >= 300) {
                  log.warn("Webhook de bugs respondeu {}", res.statusCode());
               }
            } catch (Exception e) {
               log.warn("Não foi possível avisar o novo bug #{} no Discord: {}", bug.id(), e.getClass().getSimpleName());
            }

         });
      }
   }

   private static Map field(String name, String value) {
      Map<String, Object> f = new LinkedHashMap();
      f.put("name", name);
      f.put("value", value.isBlank() ? "—" : value);
      f.put("inline", true);
      return f;
   }

   private static String cut(String s, int max) {
      return s.length() <= max ? s : s.substring(0, max - 1) + "…";
   }
}
