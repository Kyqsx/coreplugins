package br.com.coreplugins.server.store.payment;

public enum PaymentState {
   PENDING,
   APPROVED,
   REJECTED;

   // $FF: synthetic method
   private static PaymentState[] $values() {
      return new PaymentState[]{PENDING, APPROVED, REJECTED};
   }
}
