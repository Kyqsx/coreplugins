package br.com.coreplugins.server.store.payment;

import java.io.IOException;
import java.time.Instant;

public interface PaymentGateway {
   PixCharge createPix(long orderId, int amountCents, String description, String payerEmail, Instant expiresAt) throws IOException;

   PaymentState state(String paymentId) throws IOException;

   String externalReference(String paymentId) throws IOException;

   boolean simulated();
}
