package br.com.coreplugins.server.store.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MercadoPagoGateway implements PaymentGateway {
   private static final String BASE = "https://api.mercadopago.com";
   private static final Duration EXPIRY_MARGIN = Duration.ofMinutes(5L);
   private static final Duration EXPIRY_MIN = Duration.ofMinutes(30L);
   private final String accessToken;
   private final boolean testMode;
   private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10L)).build();
   private final ObjectMapper json = new ObjectMapper();

   public MercadoPagoGateway(String accessToken, String notificationUrl, boolean testMode) {
      this.accessToken = accessToken;
      this.testMode = testMode;
   }

   public PixCharge createPix(long orderId, int amountCents, String description, String payerEmail, Instant expiresAt) throws IOException {
      String amount = BigDecimal.valueOf((long)amountCents, 2).toPlainString();
      Map<String, Object> method = new LinkedHashMap();
      method.put("id", "pix");
      method.put("type", "bank_transfer");
      Map<String, Object> payment = new LinkedHashMap();
      payment.put("amount", amount);
      payment.put("payment_method", method);
      if (expiresAt != null) {
         payment.put("expiration_time", expirationDuration(expiresAt).toString());
      }

      Map<String, Object> body = new LinkedHashMap();
      body.put("type", "online");
      body.put("processing_mode", "automatic");
      body.put("external_reference", String.valueOf(orderId));
      body.put("total_amount", amount);
      body.put("description", description);
      Map<String, Object> payer = new LinkedHashMap();
      payer.put("email", payerEmail);
      if (this.testMode) {
         payer.put("first_name", "APRO");
      }

      body.put("payer", payer);
      body.put("transactions", Map.of("payments", List.of(payment)));
      HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.mercadopago.com/v1/orders")).timeout(Duration.ofSeconds(20L)).header("Authorization", "Bearer " + this.accessToken).header("Content-Type", "application/json").header("X-Idempotency-Key", UUID.randomUUID().toString()).POST(BodyPublishers.ofString(this.json.writeValueAsString(body))).build();
      JsonNode r = this.send(req);
      JsonNode pm = r.path("transactions").path("payments").path(0).path("payment_method");
      String code = pm.path("qr_code").asText((String)null);
      if (r.hasNonNull("id") && code != null && !code.isBlank()) {
         String qr = pm.path("qr_code_base64").asText((String)null);
         return new PixCharge(r.get("id").asText(), code, qr != null && !qr.isBlank() ? qr : null);
      } else {
         throw new IOException("Resposta do Mercado Pago sem dados do PIX");
      }
   }

   public PaymentState state(String paymentId) throws IOException {
      switch (this.get(paymentId).path("status").asText("")) {
         case "processed":
            return PaymentState.APPROVED;
         case "failed":
         case "canceled":
         case "expired":
         case "refunded":
         case "charged_back":
            return PaymentState.REJECTED;
         default:
            return PaymentState.PENDING;
      }
   }

   public String externalReference(String paymentId) throws IOException {
      return this.get(paymentId).path("external_reference").asText((String)null);
   }

   public boolean simulated() {
      return false;
   }

   private static Duration expirationDuration(Instant expiresAt) {
      Duration d = Duration.between(Instant.now(), expiresAt).plus(EXPIRY_MARGIN);
      if (d.compareTo(EXPIRY_MIN) < 0) {
         d = EXPIRY_MIN;
      }

      return Duration.ofMinutes(d.toMinutes() + 1L);
   }

   private JsonNode get(String orderId) throws IOException {
      if (orderId != null && orderId.matches("[A-Za-z0-9]{1,64}")) {
         HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.mercadopago.com/v1/orders/" + orderId)).timeout(Duration.ofSeconds(20L)).header("Authorization", "Bearer " + this.accessToken).GET().build();
         return this.send(req);
      } else {
         throw new IOException("id de order inválido");
      }
   }

   private JsonNode send(HttpRequest req) throws IOException {
      try {
         HttpResponse<String> res = this.http.send(req, BodyHandlers.ofString());
         if (res.statusCode() / 100 != 2) {
            int var10002 = res.statusCode();
            throw new IOException("Mercado Pago respondeu HTTP " + var10002 + ": " + trim((String)res.body()));
         } else {
            return this.json.readTree((String)res.body());
         }
      } catch (InterruptedException e) {
         Thread.currentThread().interrupt();
         throw new IOException("interrompido", e);
      }
   }

   private static String trim(String s) {
      return s == null ? "" : (s.length() > 300 ? s.substring(0, 300) : s);
   }
}
