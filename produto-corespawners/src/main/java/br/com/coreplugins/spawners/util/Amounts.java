package br.com.coreplugins.spawners.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class Amounts {
   private static final String[] SUFFIXES = new String[]{"", "K", "M", "B", "T", "Q", "QQ", "S", "SS", "OC", "N", "D"};

   private Amounts() {
   }

   public static String letter(double value) {
      double abs = Math.abs(value);

      int i;
      for(i = 0; abs >= (double)1000.0F && i < SUFFIXES.length - 1; ++i) {
         abs /= (double)1000.0F;
      }

      return (value < (double)0.0F ? "-" : "") + plain(abs) + SUFFIXES[i];
   }

   public static String number(double value) {
      DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(new Locale("pt", "BR")));
      return df.format(value);
   }

   private static String plain(double v) {
      if (!Double.isNaN(v) && !Double.isInfinite(v)) {
         BigDecimal bd = (new BigDecimal(v)).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
         if (bd.scale() < 0) {
            bd = bd.setScale(0);
         }

         return bd.toPlainString();
      } else {
         return "0";
      }
   }
}
