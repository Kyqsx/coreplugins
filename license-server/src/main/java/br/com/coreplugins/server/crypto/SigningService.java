package br.com.coreplugins.server.crypto;

import br.com.coreplugins.server.config.LicenseProperties;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class SigningService {
   static final String CURRENT = "rsa-keypair";
   static final String NEXT = "rsa-keypair-next";
   private static final Logger log = LoggerFactory.getLogger(SigningService.class);
   private final LicenseProperties props;
   private final SecretStore secrets;
   private volatile Keys keys;

   public SigningService(LicenseProperties props, SecretStore secrets) {
      this.props = props;
      this.secrets = secrets;
   }

   @PostConstruct
   void init() throws GeneralSecurityException {
      String seed = null;
      boolean hasPriv = !this.props.seedRsaPrivateKey().isBlank();
      boolean hasPub = !this.props.seedRsaPublicKey().isBlank();
      if (hasPriv != hasPub) {
         throw new IllegalStateException("Informe SEED_RSA_PRIVATE_KEY e SEED_RSA_PUBLIC_KEY juntas (ou nenhuma).");
      } else {
         if (hasPriv) {
            String var10000 = this.props.seedRsaPrivateKey().trim();
            seed = var10000 + ":" + this.props.seedRsaPublicKey().trim();
         }

         this.keys = load(this.secrets.getOrCreate("rsa-keypair", seed, SigningService::generatePair), this.secrets.getOrCreate("rsa-keypair-next", (String)null, SigningService::generatePair));
      }
   }

   private static Keys load(String currentStored, String nextStored) throws GeneralSecurityException {
      String[] cur = split(currentStored, "rsa-keypair");
      String[] nxt = split(nextStored, "rsa-keypair-next");
      KeyFactory kf = KeyFactory.getInstance("RSA");
      return new Keys(kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(cur[0]))), kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(cur[1]))), kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(nxt[1]))));
   }

   private static String[] split(String stored, String name) {
      String[] parts = stored.split(":");
      if (parts.length != 2) {
         throw new IllegalStateException("Par de chaves RSA corrompido no banco (server_secrets/" + name + ")");
      } else {
         return parts;
      }
   }

   private static String generatePair() {
      try {
         KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
         g.initialize(2048);
         KeyPair kp = g.generateKeyPair();
         String var10000 = Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded());
         return var10000 + ":" + Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   public String sign(String canonical) {
      try {
         Signature s = Signature.getInstance("SHA256withRSA");
         s.initSign(this.keys.currentPrivate());
         s.update(canonical.getBytes(StandardCharsets.UTF_8));
         return Base64.getEncoder().encodeToString(s.sign());
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   public String publicKeyBase64() {
      return Base64.getEncoder().encodeToString(this.keys.currentPublic().getEncoded());
   }

   public List publicKeysBase64() {
      Keys k = this.keys;
      return List.of(Base64.getEncoder().encodeToString(k.currentPublic().getEncoded()), Base64.getEncoder().encodeToString(k.nextPublic().getEncoded()));
   }

   public synchronized void rotate() throws GeneralSecurityException {
      String nextStored = this.secrets.getOrCreate("rsa-keypair-next", (String)null, SigningService::generatePair);
      String fresh = generatePair();
      this.secrets.putAll(Map.of("rsa-keypair", nextStored, "rsa-keypair-next", fresh));
      this.keys = load(nextStored, fresh);
      log.warn("Chave de assinatura RSA rotacionada. Gere um novo loader com as chaves de /api/v1/public-keys.");
   }

   private static record Keys(PrivateKey currentPrivate, PublicKey currentPublic, PublicKey nextPublic) {
   }
}
