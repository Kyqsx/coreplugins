package br.com.coreplugins.server.store.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Valida o token do Cloudflare Turnstile (CAPTCHA gratuito). Só é exigido DEPOIS de algumas falhas de login (decisão do
 * {@code AuthService} / {@code AdminAuthService}), então quem acerta a senha de primeira nunca vê o desafio.
 *
 * <p>Desligado (nunca exigido) enquanto {@code store.turnstile-site-key} ou {@code store.turnstile-secret} estiverem
 * vazios. Ligado, falha FECHADO: se o Cloudflare não responder, o token não vale. O segredo nunca vai para o log.
 */
@Component
public class CaptchaService {

    private static final Logger log = LoggerFactory.getLogger(CaptchaService.class);
    private static final String VERIFY_URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";

    private final String siteKey;
    private final String secret;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public CaptchaService(@Value("${store.turnstile-site-key:}") String siteKey,
                          @Value("${store.turnstile-secret:}") String secret) {
        this.siteKey = siteKey == null ? "" : siteKey.trim();
        this.secret = secret == null ? "" : secret.trim();
        if (enabled()) {
            log.info("CAPTCHA (Turnstile) ligado: exigido após falhas de login.");
        } else {
            log.warn("CAPTCHA (Turnstile) DESLIGADO: defina TURNSTILE_SITE_KEY e TURNSTILE_SECRET (achado M-03).");
        }
    }

    public boolean enabled() {
        return !siteKey.isEmpty() && !secret.isEmpty();
    }

    /** Chave pública, a que o site usa para desenhar o widget. */
    public String siteKey() {
        return siteKey;
    }

    /** true só se o Cloudflare confirmar o token. Token vazio ou gigante, erro de rede ou resposta estranha: false. */
    public boolean verify(String token, String clientIp) {
        if (token == null || token.isBlank() || token.length() > 2048) {
            return false;
        }
        try {
            StringBuilder form = new StringBuilder();
            form.append("secret=").append(enc(secret)).append("&response=").append(enc(token));
            if (clientIp != null && !clientIp.isBlank()) {
                form.append("&remoteip=").append(enc(clientIp));
            }
            HttpRequest req = HttpRequest.newBuilder(URI.create(VERIFY_URL)).timeout(Duration.ofSeconds(6))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form.toString())).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                log.warn("Turnstile respondeu {}", res.statusCode());
                return false;
            }
            JsonNode body = json.readTree(res.body());
            return body.path("success").asBoolean(false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.warn("Não foi possível validar o Turnstile: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
