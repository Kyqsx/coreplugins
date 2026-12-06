package br.com.coreplugins.server.store.payment;

import java.time.Instant;

public class SimulatedGateway implements PaymentGateway {
   public PixCharge createPix(long orderId, int amountCents, String description, String payerEmail, Instant expiresAt) {
      String code = "00020126SIMULADO-COREPLUGINS-PEDIDO-" + orderId + "-VALOR-" + amountCents + "-NAO-PAGUE";
      return new PixCharge("sim-" + orderId, code, (String)null);
   }

   public PaymentState state(String paymentId) {
      return PaymentState.PENDING;
   }

   public String externalReference(String paymentId) {
      return paymentId.startsWith("sim-") ? paymentId.substring(4) : null;
   }

   public boolean simulated() {
      return true;
   }
}
