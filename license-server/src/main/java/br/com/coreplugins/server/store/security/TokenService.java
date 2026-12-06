package br.com.coreplugins.server.store.security;

import br.com.coreplugins.server.config.LicenseProperties;
import br.com.coreplugins.server.crypto.SecretStore;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class TokenService {
   private static final long TTL_MILLIS = 604800000L;
   public static final long ADMIN_TTL_MILLIS = 3600000L;
   private static final long CHALLENGE_TTL_MILLIS = 300000L;
   private final LicenseProperties props;
   private final SecretStore secrets;
   private TokenCodec codec;
   private TokenCodec adminCodec;
   private TokenCodec challengeCodec;

   public TokenService(LicenseProperties props, SecretStore secrets) {
      this.props = props;
      this.secrets = secrets;
   }

   @PostConstruct
   void init() {
      String stored = this.secrets.getOrCreate("token-secret", this.props.seedTokenSecret(), () -> {
         byte[] random = new byte[48];
         (new SecureRandom()).nextBytes(random);
         return Base64.getEncoder().encodeToString(random);
      });
      byte[] secret = Base64.getDecoder().decode(stored.trim());
      this.codec = new TokenCodec(secret);
      this.adminCodec = new TokenCodec(derive(secret, "admin-session"));
      this.challengeCodec = new TokenCodec(derive(secret, "admin-2fa-challenge"));
   }

   private static byte[] derive(byte[] secret, String label) {
      try {
         Mac m = Mac.getInstance("HmacSHA256");
         m.init(new SecretKeySpec(secret, "HmacSHA256"));
         return m.doFinal(label.getBytes(StandardCharsets.UTF_8));
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   public String issue(long userId, int version) {
      return this.codec.issue(userId, System.currentTimeMillis() + 604800000L, version);
   }

   public Optional verify(String token) {
      return this.codec.verify(token, System.currentTimeMillis());
   }

   public String issueAdmin(long adminId, int version) {
      return this.adminCodec.issue(adminId, System.currentTimeMillis() + 3600000L, version);
   }

   public Optional verifyAdmin(String token) {
      return this.adminCodec.verify(token, System.currentTimeMillis());
   }

   public String issueChallenge(long adminId) {
      return this.challengeCodec.issue(adminId, System.currentTimeMillis() + 300000L, 0);
   }

   public OptionalLong verifyChallenge(String token) {
      Optional<TokenCodec.Claims> c = this.challengeCodec.verify(token, System.currentTimeMillis());
      return c.isPresent() ? OptionalLong.of(((TokenCodec.Claims)c.get()).id()) : OptionalLong.empty();
   }
}
