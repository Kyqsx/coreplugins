package br.com.coreplugins.economias.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Amounts {
   private static volatile String[] suffixes = new String[]{"", "K", "M", "B", "T", "Q", "QQ", "S", "SS", "OC", "N", "D"};

   private Amounts() {
   }

   public static void setSuffixes(List<String> list) {
      if (list != null && !list.isEmpty()) {
         List<String> all = new ArrayList<>();
         all.add("");

         for(String s : list) {
            if (s != null && !s.trim().isEmpty()) {
               all.add(s.trim());
            }
         }

         suffixes = (String[])all.toArray(new String[0]);
      }
   }

   public static String letter(double value) {
      String[] sfx = suffixes;
      double abs = Math.abs(value);

      int i;
      for(i = 0; abs >= (double)1000.0F && i < sfx.length - 1; ++i) {
         abs /= (double)1000.0F;
      }

      return (value < (double)0.0F ? "-" : "") + plain(abs, 2) + sfx[i];
   }

   public static String number(double value) {
      DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(new Locale("pt", "BR")));
      return df.format(value);
   }

   public static String raw(double value) {
      return plain(value, 2);
   }

   private static String plain(double v, int scale) {
      if (!Double.isNaN(v) && !Double.isInfinite(v)) {
         BigDecimal bd = (new BigDecimal(v)).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros();
         if (bd.scale() < 0) {
            bd = bd.setScale(0);
         }

         return bd.toPlainString();
      } else {
         return "0";
      }
   }

   public static double parse(String input) {
      if (input == null) {
         return Double.NaN;
      } else {
         String s = input.trim().replace(',', '.');
         if (s.isEmpty()) {
            return Double.NaN;
         } else {
            int end;
            for(end = 0; end < s.length() && (Character.isDigit(s.charAt(end)) || s.charAt(end) == '.'); ++end) {
            }

            if (end == 0) {
               return Double.NaN;
            } else {
               double base;
               try {
                  base = Double.parseDouble(s.substring(0, end));
               } catch (NumberFormatException var11) {
                  return Double.NaN;
               }

               double multiplier = (double)1.0F;
               String tail = s.substring(end);
               if (!tail.isEmpty()) {
                  String[] sfx = suffixes;
                  int idx = -1;

                  for(int i = 1; i < sfx.length; ++i) {
                     if (sfx[i].equalsIgnoreCase(tail)) {
                        idx = i;
                        break;
                     }
                  }

                  if (idx < 0) {
                     return Double.NaN;
                  }

                  multiplier = Math.pow((double)1000.0F, (double)idx);
               }

               double result = base * multiplier;
               return !Double.isNaN(result) && !Double.isInfinite(result) ? result : Double.NaN;
            }
         }
      }
   }
}
