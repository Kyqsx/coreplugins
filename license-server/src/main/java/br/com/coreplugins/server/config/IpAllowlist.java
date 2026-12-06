package br.com.coreplugins.server.config;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class IpAllowlist {
   private static final Pattern LITERAL = Pattern.compile("^[0-9a-fA-F:.]+$");
   private final List<Net> nets = new ArrayList<>();

   public IpAllowlist(String csv) {
      if (csv != null && !csv.isBlank()) {
         for(String raw : csv.split(",")) {
            String entry = raw.trim();
            if (!entry.isEmpty()) {
               this.nets.add(parse(entry));
            }
         }

      }
   }

   public boolean isEmpty() {
      return this.nets.isEmpty();
   }

   public boolean matches(String ip) {
      byte[] a = toBytes(ip);
      if (a == null) {
         return false;
      } else {
         for(Net n : this.nets) {
            if (n.address().length == a.length && sameBits(n.address(), a, n.prefix())) {
               return true;
            }
         }

         return false;
      }
   }

   private static Net parse(String entry) {
      String ipPart = entry;
      Integer prefix = null;
      int slash = entry.indexOf(47);
      if (slash >= 0) {
         ipPart = entry.substring(0, slash);

         try {
            prefix = Integer.parseInt(entry.substring(slash + 1));
         } catch (NumberFormatException var6) {
            throw new IllegalArgumentException("license.admin-allowed-ips: entrada inválida '" + entry + "'");
         }
      }

      byte[] a = toBytes(ipPart);
      if (a == null) {
         throw new IllegalArgumentException("license.admin-allowed-ips: entrada inválida '" + entry + "'");
      } else {
         int max = a.length * 8;
         if (prefix == null) {
            prefix = max;
         }

         if (prefix >= 0 && prefix <= max) {
            return new Net(a, prefix);
         } else {
            throw new IllegalArgumentException("license.admin-allowed-ips: prefixo inválido em '" + entry + "'");
         }
      }
   }

   private static byte[] toBytes(String ip) {
      if (ip != null && LITERAL.matcher(ip).matches()) {
         try {
            return InetAddress.getByName(ip).getAddress();
         } catch (UnknownHostException var2) {
            return null;
         }
      } else {
         return null;
      }
   }

   private static boolean sameBits(byte[] net, byte[] ip, int prefix) {
      int full = prefix / 8;

      for(int i = 0; i < full; ++i) {
         if (net[i] != ip[i]) {
            return false;
         }
      }

      int rest = prefix % 8;
      if (rest == 0) {
         return true;
      } else {
         int mask = 255 << 8 - rest & 255;
         return (net[full] & mask) == (ip[full] & mask);
      }
   }

   private static record Net(byte[] address, int prefix) {
   }
}
