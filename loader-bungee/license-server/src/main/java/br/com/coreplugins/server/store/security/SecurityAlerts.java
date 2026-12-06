package br.com.coreplugins.server.store.security;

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
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Avisa o dono no Discord (webhook) de eventos de segurança: login bloqueado, várias falhas, senha errada numa conta
 * ADMIN, 2FA errado, acesso ao admin de IP não autorizado, admin que entrou. Opcional: sem
 * {@code store.security-webhook-url} não faz nada.
 *
 * <p>Nunca atrapalha o login: roda em outra thread, com fila curta (se encher, descarta o aviso), e a URL do webhook
 * nunca vai para o log. Cada tipo de evento tem um "cooldown" por chave (ex.: o IP) para um ataque não virar centenas
 * de mensagens nem estourar o limite do Discord. Nunca recebe senha nem token: só IP, e-mail mascarado e contagens.
 */
@Component
public class SecurityAlerts {

    public enum Level {
        INFO(0x2ECC71), WARN(0xE67E22), CRITICAL(0xE74C3C);

        final int color;

        Level(int color) {
            this.color = color;
        }
    }

    private static final Logger log = LoggerFactory.getLogger(SecurityAlerts.class);
    private static final long DEFAULT_COOLDOWN_MILLIS = 10L * 60 * 1000;

    private final String webhook;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Map<String, Long> lastSent = new ConcurrentHashMap<>();
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(20), r -> {
                Thread t = new Thread(r, "security-alerts");
                t.setDaemon(true);
                return t;
            }, new ThreadPoolExecutor.DiscardPolicy());

    public SecurityAlerts(@Value("${store.security-webhook-url:}") String webhook) {
        String w = webhook == null ? "" : webhook.trim();
        // Só aceita webhook do Discord: um valor errado na configuração não vira requisição para qualquer endereço.
        if (!w.isEmpty() && !w.matches("^https://(discord|discordapp)\\.com/api/webhooks/[A-Za-z0-9/_-]+$")) {
            log.warn("store.security-webhook-url não parece um webhook do Discord: alertas de segurança desligados.");
            w = "";
        }
        this.webhook = w;
        if (w.isEmpty()) {
            log.info("Alertas de segurança desligados (defina SECURITY_WEBHOOK_URL para receber no Discord).");
        }
    }

    /** Aviso com o cooldown padrão (10 min) para a mesma {@code key}. */
    public void notify(Level level, String key, String title, String... fields) {
        notify(level, key, DEFAULT_COOLDOWN_MILLIS, title, fields);
    }

    /**
     * @param key        identifica o evento para o cooldown (ex.: {@code "login-block:" + ip}); {@code null} = sem cooldown
     * @param fields     pares nome, valor: {@code "IP", ip, "Conta", maskEmail(email)}
     */
    public void notify(Level level, String key, long cooldownMillis, String title, String... fields) {
        if (webhook.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (key != null) {
            Long last = lastSent.get(key);
            if (last != null && now - last < cooldownMillis) {
                return;
            }
            lastSent.put(key, now);
            if (lastSent.size() > 5_000) {
                lastSent.values().removeIf(t -> now - t > DEFAULT_COOLDOWN_MILLIS * 6);
            }
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i + 1 < fields.length; i += 2) {
            Map<String, Object> f = new LinkedHashMap<>();
            f.put("name", clean(fields[i], 60));
            String v = clean(fields[i + 1], 200);
            f.put("value", v.isBlank() ? "—" : "`" + v + "`");
            f.put("inline", true);
            list.add(f);
        }
        Map<String, Object> embed = new LinkedHashMap<>();
        embed.put("title", clean(title, 250));
        embed.put("color", level.color);
        embed.put("fields", list);
        embed.put("timestamp", Instant.now().toString());
        embed.put("footer", Map.of("text", "CorePlugins · segurança"));
        // allowed_mentions vazio: o texto pode ter dado do atacante e não pode marcar @everyone nem ninguém.
        Map<String, Object> payload = Map.of("allowed_mentions", Map.of("parse", List.of()), "embeds", List.of(embed));
        pool.execute(() -> send(payload));
    }

    private void send(Map<String, Object> payload) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(webhook)).timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
            HttpResponse<Void> res = http.send(req, HttpResponse.BodyHandlers.discarding());
            if (res.statusCode() >= 300) {
                log.warn("Webhook de segurança respondeu {}", res.statusCode());
            }
        } catch (Exception e) {
            log.warn("Não foi possível enviar o alerta de segurança: {}", e.getClass().getSimpleName());
        }
    }

    /** "joao.silva@gmail.com" vira "j***@gmail.com": dá para reconhecer a conta sem gravar o e-mail inteiro. */
    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "";
        }
        String e = email.trim();
        int at = e.lastIndexOf('@');
        if (at <= 0) {
            return e.length() <= 1 ? "*" : e.charAt(0) + "***";
        }
        return e.charAt(0) + "***" + e.substring(at);
    }

    /** Tira caracteres de controle e crases (o valor vai dentro de `...` no Discord) e corta no tamanho máximo. */
    static String clean(String s, int max) {
        if (s == null) {
            return "";
        }
        String c = s.replaceAll("\\p{Cntrl}", " ").replace('`', '\'').trim();
        return c.length() <= max ? c : c.substring(0, max - 1) + "…";
    }
}
