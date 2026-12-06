package br.com.coreplugins.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(
   prefix = "license"
)
public record LicenseProperties(@DefaultValue({""}) String adminEmail, @DefaultValue({""}) String adminPassword, @DefaultValue({"true"}) boolean adminRequire2fa, @DefaultValue({"false"}) boolean adminReset, @DefaultValue({"false"}) boolean trustForwardedFor, @DefaultValue({""}) String seedRsaPrivateKey, @DefaultValue({""}) String seedRsaPublicKey, @DefaultValue({""}) String seedTokenSecret, @DefaultValue({""}) String masterKey, @DefaultValue({"false"}) boolean requireMasterKey, @DefaultValue({""}) String adminAllowedIps, @DefaultValue({"false"}) boolean trustCloudflare) {
   public LicenseProperties(@DefaultValue({""}) String adminEmail, @DefaultValue({""}) String adminPassword, @DefaultValue({"true"}) boolean adminRequire2fa, @DefaultValue({"false"}) boolean adminReset, @DefaultValue({"false"}) boolean trustForwardedFor, @DefaultValue({""}) String seedRsaPrivateKey, @DefaultValue({""}) String seedRsaPublicKey, @DefaultValue({""}) String seedTokenSecret, @DefaultValue({""}) String masterKey, @DefaultValue({"false"}) boolean requireMasterKey, @DefaultValue({""}) String adminAllowedIps, @DefaultValue({"false"}) boolean trustCloudflare) {
      this.adminEmail = adminEmail;
      this.adminPassword = adminPassword;
      this.adminRequire2fa = adminRequire2fa;
      this.adminReset = adminReset;
      this.trustForwardedFor = trustForwardedFor;
      this.seedRsaPrivateKey = seedRsaPrivateKey;
      this.seedRsaPublicKey = seedRsaPublicKey;
      this.seedTokenSecret = seedTokenSecret;
      this.masterKey = masterKey;
      this.requireMasterKey = requireMasterKey;
      this.adminAllowedIps = adminAllowedIps;
      this.trustCloudflare = trustCloudflare;
   }
}
