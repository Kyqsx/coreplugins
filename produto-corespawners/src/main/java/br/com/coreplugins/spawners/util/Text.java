package br.com.coreplugins.spawners.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.ChatColor;

public final class Text {
   private Text() {
   }

   public static String color(String s) {
      return s == null ? "" : ChatColor.translateAlternateColorCodes('&', s);
   }

   public static String apply(String s, Map<String, String> vars) {
      if (s == null) {
         return "";
      } else if (vars != null && !vars.isEmpty()) {
         for(Map.Entry<String, String> e : vars.entrySet()) {
            s = s.replace("{" + e.getKey() + "}", e.getValue() == null ? "" : e.getValue());
         }

         return s;
      } else {
         return s;
      }
   }

   public static String render(String s, Map<String, String> vars) {
      return color(apply(s, vars));
   }

   public static List<String> render(List<String> lines, Map<String, String> vars) {
      List<String> out = new ArrayList();
      if (lines != null) {
         for(String l : lines) {
            out.add(render(l, vars));
         }
      }

      return out;
   }

   public static Map<String, String> vars(String... kv) {
      Map<String, String> m = new LinkedHashMap();

      for(int i = 0; i + 1 < kv.length; i += 2) {
         m.put(kv[i], kv[i + 1]);
      }

      return m;
   }

   public static String duration(long seconds) {
      long s = Math.max(0L, seconds);
      long d = s / 86400L;
      long h = s % 86400L / 3600L;
      long m = s % 3600L / 60L;
      long sec = s % 60L;
      StringBuilder sb = new StringBuilder();
      if (d > 0L) {
         sb.append(d).append("d ");
      }

      if (h > 0L) {
         sb.append(h).append("h ");
      }

      if (m > 0L) {
         sb.append(m).append("m ");
      }

      if (sec > 0L || sb.length() == 0) {
         sb.append(sec).append("s");
      }

      return sb.toString().trim();
   }
}
