package br.com.coreplugins.server.store.service;

import br.com.coreplugins.server.model.Customer;
import br.com.coreplugins.server.store.StoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Avisa o admin no Discord (webhook) quando chega um report novo. Opcional: sem {@code store.bug-webhook-url} não faz
 * nada. Roda em outra thread e nunca atrapalha nem derruba o envio do report; a URL do webhook nunca vai para o log.
 */
@Component
public class BugNotifier {

    private static final Logger log = LoggerFactory.getLogger(BugNotifier.class);

    private final String webhook;
    private final String publicUrl;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bug-notifier");
        t.setDaemon(true);
        return t;
    });

    public BugNotifier(@Value("${store.bug-webhook-url:}") String webhook, StoreProperties store) {
        String w = webhook == null ? "" : webhook.trim();
        // Só aceita webhook do Discord: um valor errado na configuração não vira requisição para qualquer endereço.
        if (!w.isEmpty() && !w.matches("^https://(discord|discordapp)\\.com/api/webhooks/[A-Za-z0-9/_-]+$")) {
            log.warn("store.bug-webhook-url não parece um webhook do Discord: notificações de bug desligadas.");
            w = "";
        }
        this.webhook = w;
        this.publicUrl = store.publicUrl() == null ? "" : store.publicUrl().replaceAll("/+$", "");
    }

    public void newReport(Customer customer, BugReportService.BugView bug) {
        if (webhook.isEmpty()) {
            return;
        }
        pool.execute(() -> {
            try {
                Map<String, Object> embed = new LinkedHashMap<>();
                embed.put("title", cut("Bug #" + bug.id() + ": " + bug.title(), 250));
                embed.put("description", cut(bug.description(), 1500));
                embed.put("color", 0xE67E22);
                if (!publicUrl.isEmpty()) {
                    embed.put("url", publicUrl + "/#/admin");
                }
                List<Map<String, Object>> fields = new ArrayList<>();
                fields.add(field("Cliente", cut(customer.getName() + " <" + customer.getEmail() + ">", 200)));
                if (bug.productName() != null) {
                    fields.add(field("Plugin", cut(bug.productName(), 100)));
                }
                if (bug.platform() != null) {
                    fields.add(field("Plataforma", bug.platform()));
                }
                fields.add(field("Anexos", String.valueOf(bug.attachments().size())));
                embed.put("fields", fields);
                // allowed_mentions vazio: o texto vem do cliente e não pode marcar @everyone nem ninguém.
                Map<String, Object> payload = Map.of("allowed_mentions", Map.of("parse", List.of()),
                        "embeds", List.of(embed));
                HttpRequest req = HttpRequest.newBuilder(URI.create(webhook)).timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
                HttpResponse<Void> res = http.send(req, HttpResponse.BodyHandlers.discarding());
                if (res.statusCode() >= 300) {
                    log.warn("Webhook de bugs respondeu {}", res.statusCode());
                }
            } catch (Exception e) {
                log.warn("Não foi possível avisar o novo bug #{} no Discord: {}", bug.id(), e.getClass().getSimpleName());
            }
        });
    }

    private static Map<String, Object> field(String name, String value) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("name", name);
        f.put("value", value.isBlank() ? "—" : value);
        f.put("inline", true);
        return f;
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
