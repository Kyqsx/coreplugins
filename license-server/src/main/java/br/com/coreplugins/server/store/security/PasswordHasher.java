package br.com.coreplugins.server.store.security;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordHasher {
   private static final int ITERATIONS = 210000;
   private static final int SALT_BYTES = 16;
   private static final int KEY_BITS = 256;
   private static final SecureRandom RANDOM = new SecureRandom();
   private static volatile String dummy;

   private PasswordHasher() {
   }

   public static String hash(String password) {
      byte[] salt = new byte[16];
      RANDOM.nextBytes(salt);
      String var10000 = b64(salt);
      return "pbkdf2$210000$" + var10000 + "$" + b64(derive(password, salt, 210000));
   }

   public static boolean verify(String password, String stored) {
      if (stored == null) {
         return false;
      } else {
         String[] p = stored.split("\\$");
         if (p.length == 4 && p[0].equals("pbkdf2")) {
            try {
               int iterations = Integer.parseInt(p[1]);
               byte[] salt = Base64.getDecoder().decode(p[2]);
               byte[] expected = Base64.getDecoder().decode(p[3]);
               byte[] actual = derive(password, salt, iterations);
               return MessageDigest.isEqual(expected, actual);
            } catch (IllegalArgumentException var7) {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   public static String dummy() {
      String d = dummy;
      if (d == null) {
         d = hash("dummy-password-" + System.nanoTime());
         dummy = d;
      }

      return d;
   }

   private static byte[] derive(String password, byte[] salt, int iterations) {
      try {
         PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, 256);
         return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   private static String b64(byte[] b) {
      return Base64.getEncoder().encodeToString(b);
   }
}
