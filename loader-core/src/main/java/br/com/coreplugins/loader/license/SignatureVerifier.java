package br.com.coreplugins.loader.license;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

public final class SignatureVerifier {
   public static final String RESOURCE = "/license-public.key";
   private final List keys;

   public SignatureVerifier(PublicKey key) {
      this(Collections.singletonList(key));
   }

   public SignatureVerifier(List keys) {
      if (keys != null && !keys.isEmpty()) {
         this.keys = Collections.unmodifiableList(new ArrayList(keys));
      } else {
         throw new IllegalStateException("nenhuma chave pÃºblica configurada");
      }
   }

   public static SignatureVerifier fromResource() throws IOException, GeneralSecurityException {
      InputStream in = SignatureVerifier.class.getResourceAsStream("/license-public.key");
      if (in == null) {
         throw new IllegalStateException("license-public.key ausente no jar do loader");
      } else {
         ByteArrayOutputStream out = new ByteArrayOutputStream();

         try {
            byte[] buf = new byte[1024];

            int n;
            while((n = in.read(buf)) > 0) {
               out.write(buf, 0, n);
            }
         } finally {
            in.close();
         }

         return fromBase64(new String(out.toByteArray(), StandardCharsets.UTF_8));
      }
   }

   public static SignatureVerifier fromBase64(String text) throws GeneralSecurityException {
      List<PublicKey> parsed = new ArrayList();
      KeyFactory kf = KeyFactory.getInstance("RSA");

      for(String line : text.split("\\r?\\n")) {
         String clean = line.replaceAll("\\s+", "");
         if (!clean.isEmpty() && !clean.startsWith("#")) {
            if (clean.startsWith("REPLACE")) {
               throw notConfigured();
            }

            byte[] der = Base64.getDecoder().decode(clean);
            parsed.add(kf.generatePublic(new X509EncodedKeySpec(der)));
         }
      }

      if (parsed.isEmpty()) {
         throw notConfigured();
      } else {
         return new SignatureVerifier(parsed);
      }
   }

   private static IllegalStateException notConfigured() {
      return new IllegalStateException("license-public.key nÃ£o configurada. Copie as chaves de GET /api/v1/public-keys para loader/src/main/resources/license-public.key e recompile o loader.");
   }

   public boolean verify(String canonical, String signatureBase64) {
      byte[] data = canonical.getBytes(StandardCharsets.UTF_8);

      byte[] sig;
      try {
         sig = Base64.getDecoder().decode(signatureBase64);
      } catch (IllegalArgumentException var9) {
         return false;
      }

      for(PublicKey key : (Iterable<PublicKey>)(this.keys)) {
         try {
            Signature s = Signature.getInstance("SHA256withRSA");
            s.initVerify(key);
            s.update(data);
            if (s.verify(sig)) {
               return true;
            }
         } catch (GeneralSecurityException var8) {
         }
      }

      return false;
   }
}
