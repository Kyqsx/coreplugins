package br.com.coreplugins.server.admin;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class Totp {
   public static final long STEP_MILLIS = 30000L;
   private static final int DIGITS = 6;
   private static final int SECRET_BYTES = 20;
   private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
   private static final SecureRandom RANDOM = new SecureRandom();

   private Totp() {
   }

   public static String newSecret() {
      byte[] b = new byte[20];
      RANDOM.nextBytes(b);
      return base32(b);
   }

   public static String uri(String issuer, String account, String secret) {
      String var10000 = enc(issuer);
      String label = var10000 + ":" + enc(account);
      return "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + enc(issuer) + "&algorithm=SHA1&digits=6&period=30";
   }

   public static long verify(String secret, String code, long nowMillis, Long lastUsedStep) {
      if (secret != null && code != null) {
         String c = code.replaceAll("[\\s-]", "");
         if (!c.matches("\\d{6}")) {
            return -1L;
         } else {
            byte[] key;
            try {
               key = unbase32(secret);
            } catch (IllegalArgumentException var16) {
               return -1L;
            }

            long current = nowMillis / 30000L;
            long floor = lastUsedStep == null ? Long.MIN_VALUE : lastUsedStep;
            long matched = -1L;

            for(long step = current - 1L; step <= current + 1L; ++step) {
               boolean same = MessageDigest.isEqual(code(key, step).getBytes(StandardCharsets.US_ASCII), c.getBytes(StandardCharsets.US_ASCII));
               if (same && step > floor) {
                  matched = step;
               }
            }

            return matched;
         }
      } else {
         return -1L;
      }
   }

   static String code(byte[] key, long step) {
      try {
         Mac mac = Mac.getInstance("HmacSHA1");
         mac.init(new SecretKeySpec(key, "HmacSHA1"));
         byte[] msg = new byte[8];

         for(int i = 7; i >= 0; --i) {
            msg[i] = (byte)((int)(step & 255L));
            step >>= 8;
         }

         byte[] h = mac.doFinal(msg);
         int off = h[h.length - 1] & 15;
         int bin = (h[off] & 127) << 24 | (h[off + 1] & 255) << 16 | (h[off + 2] & 255) << 8 | h[off + 3] & 255;
         int mod = 1;

         for(int i = 0; i < 6; ++i) {
            mod *= 10;
         }

         return String.format("%06d", bin % mod);
      } catch (GeneralSecurityException e) {
         throw new IllegalStateException(e);
      }
   }

   static String base32(byte[] data) {
      StringBuilder sb = new StringBuilder();
      int buffer = 0;
      int bits = 0;

      for(byte b : data) {
         buffer = buffer << 8 | b & 255;

         for(bits += 8; bits >= 5; bits -= 5) {
            sb.append("ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".charAt(buffer >> bits - 5 & 31));
         }
      }

      if (bits > 0) {
         sb.append("ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".charAt(buffer << 5 - bits & 31));
      }

      return sb.toString();
   }

   static byte[] unbase32(String s) {
      String in = s.replace("=", "").replace(" ", "").toUpperCase();
      byte[] out = new byte[in.length() * 5 / 8];
      int buffer = 0;
      int bits = 0;
      int n = 0;

      for(int i = 0; i < in.length(); ++i) {
         int v = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".indexOf(in.charAt(i));
         if (v < 0) {
            throw new IllegalArgumentException("base32 inválido");
         }

         buffer = buffer << 5 | v;
         bits += 5;
         if (bits >= 8) {
            out[n++] = (byte)(buffer >> bits - 8 & 255);
            bits -= 8;
         }
      }

      return out;
   }

   private static String enc(String s) {
      return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
   }
}
