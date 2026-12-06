package br.com.coreplugins.protocol;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class Protocol {
   public static final String STATUS_OK = "ok";
   public static final String STATUS_NOT_FOUND = "not_found";
   public static final String STATUS_REVOKED = "revoked";
   public static final long MAX_CLOCK_SKEW_MILLIS = 600000L;

   private Protocol() {
   }

   public static String address(String ip, int port) {
      String host = ip.indexOf(58) >= 0 && !ip.startsWith("[") ? "[" + ip + "]" : ip;
      return host + ":" + port;
   }

   public static String canonical(String status, String address, long issuedAt, String nonce, List<Grant> grants) {
      List<Grant> sorted = new ArrayList<Grant>(grants);
      Collections.sort(sorted, new Comparator<Grant>() {
         public int compare(Grant a, Grant b) {
            return a.getId().compareTo(b.getId());
         }
      });
      StringBuilder sb = new StringBuilder();
      sb.append(status).append('|').append(address).append('|').append(issuedAt).append('|').append(nonce).append('|');

      for(int i = 0; i < sorted.size(); ++i) {
         Grant g = (Grant)sorted.get(i);
         if (i > 0) {
            sb.append(';');
         }

         sb.append(g.getId()).append(':').append(g.getVersion()).append(':').append(g.getSha256());
      }

      return sb.toString();
   }

   public static final class Grant {
      private final String id;
      private final String version;
      private final String sha256;

      public Grant(String id, String version, String sha256) {
         this.id = id;
         this.version = version;
         this.sha256 = sha256;
      }

      public String getId() {
         return this.id;
      }

      public String getVersion() {
         return this.version;
      }

      public String getSha256() {
         return this.sha256;
      }
   }
}


