package br.com.coreplugins.server.store.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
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
public class ResendMailer {
   private static final Logger log = LoggerFactory.getLogger(ResendMailer.class);
   private static final String SEND_URL = "https://api.resend.com/emails";
   private final String apiKey;
   private final String from;
   private final ObjectMapper json = new ObjectMapper();
   private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5L)).build();

   public ResendMailer(@Value("${store.resend-api-key:}") String apiKey, @Value("${store.resend-from:CorePlugins <naoresponda@coreplugins.com.br>}") String from) {
      this.apiKey = apiKey == null ? "" : apiKey.trim();
      this.from = from;
      if (this.enabled()) {
         log.info("Envio de e-mail (Resend) ligado. Remetente: {}", from);
      } else {
         log.warn("Envio de e-mail (Resend) DESLIGADO: defina RESEND_API_KEY. E-mails de reset de senha só serão logados.");
      }

   }

   public boolean enabled() {
      return !this.apiKey.isEmpty();
   }

   public boolean send(String to, String subject, String html) {
      if (!this.enabled()) {
         log.info("[e-mail não enviado, Resend desligado] para={} assunto={}", SecurityAlerts.maskEmail(to), subject);
         return false;
      } else {
         try {
            ObjectNode body = this.json.createObjectNode();
            body.put("from", this.from);
            body.putArray("to").add(to);
            body.put("subject", subject);
            body.put("html", html);
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.resend.com/emails")).timeout(Duration.ofSeconds(8L)).header("Authorization", "Bearer " + this.apiKey).header("Content-Type", "application/json").POST(BodyPublishers.ofString(this.json.writeValueAsString(body), StandardCharsets.UTF_8)).build();
            HttpResponse<String> res = this.http.send(req, BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
               log.warn("Resend recusou o envio ({}): {}", res.statusCode(), res.body());
               return false;
            } else {
               return true;
            }
         } catch (InterruptedException var7) {
            Thread.currentThread().interrupt();
            return false;
         } catch (Exception e) {
            log.warn("Falha ao enviar e-mail pelo Resend: {}", e.getClass().getSimpleName());
            return false;
         }
      }
   }
}
