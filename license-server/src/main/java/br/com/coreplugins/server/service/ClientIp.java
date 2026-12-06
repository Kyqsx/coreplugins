package br.com.coreplugins.server.service;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;

public final class ClientIp {
   private static final Pattern LITERAL = Pattern.compile("^[0-9a-fA-F:.]+$");
   private static volatile boolean trustCloudflare;

   private ClientIp() {
   }

   public static void setTrustCloudflare(boolean value) {
      trustCloudflare = value;
   }

   public static String resolve(HttpServletRequest req, boolean trustForwardedFor) {
      String raw = req.getRemoteAddr();
      String cf = trustCloudflare ? req.getHeader("CF-Connecting-IP") : null;
      if (cf != null && !cf.isBlank()) {
         raw = cf.trim();
      } else if (trustForwardedFor) {
         String xff = req.getHeader("X-Forwarded-For");
         if (xff != null && !xff.isBlank()) {
            String[] parts = xff.split(",");
            raw = parts[parts.length - 1].trim();
         }
      }

      return normalize(raw);
   }

   public static String safe(HttpServletRequest req, boolean trustForwardedFor) {
      try {
         return resolve(req, trustForwardedFor);
      } catch (IllegalArgumentException var3) {
         return String.valueOf(req.getRemoteAddr());
      }
   }

   public static String normalize(String ip) {
      if (ip != null && LITERAL.matcher(ip).matches()) {
         try {
            return InetAddress.getByName(ip).getHostAddress();
         } catch (UnknownHostException var2) {
            throw new IllegalArgumentException("IP inválido");
         }
      } else {
         throw new IllegalArgumentException("IP inválido");
      }
   }
}
