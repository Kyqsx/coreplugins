package br.com.coreplugins.server.store.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class TokenCodec {
   private final byte[] secret;

   public TokenCodec(byte[] secret) {
      if (secret != null && secret.length >= 32) {
         this.secret = secret.clone();
      } else {
         throw new IllegalArgumentException("segredo precisa ter ao menos 32 bytes");
      }
   }

   public String issue(long userId, long expiresAtMillis, int version) {
      String payload = b64(userId + "." + expiresAtMillis + "." + version);
      return payload + "." + b64(this.mac(payload));
   }

   public Optional<Claims> verify(String token, long nowMillis) {
      if (token == null) {
         return Optional.empty();
      } else {
         int dot = token.indexOf(46);
         if (dot > 0 && dot != token.length() - 1) {
            String payload = token.substring(0, dot);

            byte[] given;
            try {
               given = Base64.getUrlDecoder().decode(token.substring(dot + 1));
            } catch (IllegalArgumentException var14) {
               return Optional.empty();
            }

            if (!MessageDigest.isEqual(given, this.mac(payload))) {
               return Optional.empty();
            } else {
               try {
                  String[] parts = (new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8)).split("\\.");
                  if (parts.length != 3) {
                     return Optional.empty();
                  } else {
                     long id = Long.parseLong(parts[0]);
                     long exp = Long.parseLong(parts[1]);
                     int version = Integer.parseInt(parts[2]);
                     return nowMillis < exp ? Optional.of(new Claims(id, version)) : Optional.empty();
                  }
               } catch (IllegalArgumentException var13) {
                  return Optional.empty();
               }
            }
         } else {
            return Optional.empty();
         }
      }
   }

   private byte[] mac(String payload) {
      try {
         Mac m = Mac.getInstance("HmacSHA256");
         m.init(new SecretKeySpec(this.secret, "HmacSHA256"));
         return m.doFinal(payload.getBytes(StandardCharsets.UTF_8));
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   private static String b64(String s) {
      return b64(s.getBytes(StandardCharsets.UTF_8));
   }

   private static String b64(byte[] b) {
      return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
   }

   public static record Claims(long id, int version) {
   }
}
