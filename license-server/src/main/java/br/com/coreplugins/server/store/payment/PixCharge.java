package br.com.coreplugins.server.store.payment;

public record PixCharge(String paymentId, String pixCode, String qrBase64) {
}
