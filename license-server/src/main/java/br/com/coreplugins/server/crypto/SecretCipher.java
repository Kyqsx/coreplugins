package br.com.coreplugins.server.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class SecretCipher {
   public static final String PREFIX = "enc:v1:";
   private static final int IV_BYTES = 12;
   private static final int TAG_BITS = 128;
   private final SecretKeySpec key;
   private final SecureRandom random = new SecureRandom();

   public SecretCipher(byte[] masterKey) {
      if (masterKey != null && masterKey.length == 32) {
         this.key = new SecretKeySpec(masterKey, "AES");
      } else {
         throw new IllegalArgumentException("MASTER_KEY precisa ter exatamente 32 bytes em Base64 (gere com: openssl rand -base64 32)");
      }
   }

   public static SecretCipher fromBase64(String base64) {
      try {
         return new SecretCipher(Base64.getDecoder().decode(base64.trim()));
      } catch (IllegalArgumentException e) {
         throw new IllegalStateException("MASTER_KEY inválida: " + e.getMessage());
      }
   }

   public static boolean isEncrypted(String stored) {
      return stored != null && stored.startsWith("enc:v1:");
   }

   public String encrypt(String name, String plaintext) {
      try {
         byte[] iv = new byte[12];
         this.random.nextBytes(iv);
         Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
         c.init(1, this.key, new GCMParameterSpec(128, iv));
         c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
         byte[] ct = c.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
         byte[] out = ByteBuffer.allocate(iv.length + ct.length).put(iv).put(ct).array();
         return "enc:v1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(out);
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException("Falha ao cifrar o segredo " + name, e);
      }
   }

   public String decrypt(String name, String stored) {
      if (!isEncrypted(stored)) {
         throw new IllegalArgumentException("valor não está cifrado");
      } else {
         try {
            byte[] all = Base64.getUrlDecoder().decode(stored.substring("enc:v1:".length()));
            if (all.length < 28) {
               throw new IllegalStateException("Segredo " + name + " cifrado está truncado no banco");
            } else {
               Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
               c.init(2, this.key, new GCMParameterSpec(128, all, 0, 12));
               c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
               return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
            }
         } catch (IllegalArgumentException | GeneralSecurityException var5) {
            throw new IllegalStateException("Não foi possível decifrar o segredo " + name + ": MASTER_KEY diferente da usada para gravar, ou o valor foi alterado no banco.");
         }
      }
   }
}
