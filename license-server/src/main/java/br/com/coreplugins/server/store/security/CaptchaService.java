package br.com.coreplugins.server.store.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CaptchaService {
   private static final Logger log = LoggerFactory.getLogger(CaptchaService.class);
   private static final String VERIFY_URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";
   private final String siteKey;
   private final String secret;
   private final ObjectMapper json = new ObjectMapper();
   private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).build();

   public CaptchaService(@Value("${store.turnstile-site-key:}") String siteKey, @Value("${store.turnstile-secret:}") String secret) {
      this.siteKey = siteKey == null ? "" : siteKey.trim();
      this.secret = secret == null ? "" : secret.trim();
      if (this.enabled()) {
         log.info("CAPTCHA (Turnstile) ligado: exigido após falhas de login.");
      } else {
         log.warn("CAPTCHA (Turnstile) DESLIGADO: defina TURNSTILE_SITE_KEY e TURNSTILE_SECRET (achado M-03).");
      }

   }

   public boolean enabled() {
      return !this.siteKey.isEmpty() && !this.secret.isEmpty();
   }

   public String siteKey() {
      return this.siteKey;
   }

   public boolean verify(String token, String clientIp) {
      if (token != null && !token.isBlank() && token.length() <= 2048) {
         try {
            StringBuilder form = new StringBuilder();
            form.append("secret=").append(enc(this.secret)).append("&response=").append(enc(token));
            if (clientIp != null && !clientIp.isBlank()) {
               form.append("&remoteip=").append(enc(clientIp));
            }

            HttpRequest req = HttpRequest.newBuilder(URI.create("https://challenges.cloudflare.com/turnstile/v0/siteverify")).timeout(Duration.ofSeconds(6L)).header("Content-Type", "application/x-www-form-urlencoded").POST(BodyPublishers.ofString(form.toString())).build();
            HttpResponse<String> res = this.http.send(req, BodyHandlers.ofString());
            if (res.statusCode() != 200) {
               log.warn("Turnstile respondeu {}", res.statusCode());
               return false;
            } else {
               JsonNode body = this.json.readTree((String)res.body());
               return body.path("success").asBoolean(false);
            }
         } catch (InterruptedException var7) {
            Thread.currentThread().interrupt();
            return false;
         } catch (Exception e) {
            log.warn("Não foi possível validar o Turnstile: {}", e.getClass().getSimpleName());
            return false;
         }
      } else {
         return false;
      }
   }

   private static String enc(String s) {
      return URLEncoder.encode(s, StandardCharsets.UTF_8);
   }
}
