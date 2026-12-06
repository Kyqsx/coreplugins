package br.com.coreplugins.server.store;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(
   prefix = "store"
)
public record StoreProperties(@DefaultValue({"simulated"}) String paymentMode, @DefaultValue({""}) String mercadopagoAccessToken, @DefaultValue({""}) String publicUrl, @DefaultValue({"30"}) int orderExpiresMinutes, @DefaultValue({"5"}) int maxServersPerCustomer, @DefaultValue({"false"}) boolean mercadopagoTestMode, @DefaultValue({""}) String loaderJarPath, @DefaultValue({"false"}) boolean requireLiveGateway) {
   public StoreProperties(@DefaultValue({"simulated"}) String paymentMode, @DefaultValue({""}) String mercadopagoAccessToken, @DefaultValue({""}) String publicUrl, @DefaultValue({"30"}) int orderExpiresMinutes, @DefaultValue({"5"}) int maxServersPerCustomer, @DefaultValue({"false"}) boolean mercadopagoTestMode, @DefaultValue({""}) String loaderJarPath, @DefaultValue({"false"}) boolean requireLiveGateway) {
      this.paymentMode = paymentMode;
      this.mercadopagoAccessToken = mercadopagoAccessToken;
      this.publicUrl = publicUrl;
      this.orderExpiresMinutes = orderExpiresMinutes;
      this.maxServersPerCustomer = maxServersPerCustomer;
      this.mercadopagoTestMode = mercadopagoTestMode;
      this.loaderJarPath = loaderJarPath;
      this.requireLiveGateway = requireLiveGateway;
   }
}
