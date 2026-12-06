package br.com.coreplugins.spawners.model;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;

public final class Price {
   public final String currency;
   public final double amount;

   public Price(String currency, double amount) {
      this.currency = currency != null && !currency.trim().isEmpty() ? currency.trim() : "auto";
      this.amount = amount;
   }

   public static Price of(ConfigurationSection sec) {
      if (sec == null) {
         return null;
      } else {
         double amount = sec.getDouble("amount", sec.getDouble("price", (double)0.0F));
         return new Price(sec.getString("currency", "auto"), amount);
      }
   }

   public static List<Price> readAll(ConfigurationSection parent) {
      List<Price> out = new ArrayList();
      if (parent == null) {
         return out;
      } else {
         Price single = of(parent.getConfigurationSection("price"));
         if (single != null) {
            out.add(single);
         }

         ConfigurationSection many = parent.getConfigurationSection("prices");
         if (many != null) {
            for(String key : many.getKeys(false)) {
               Price p = of(many.getConfigurationSection(key));
               if (p != null) {
                  out.add(p);
               }
            }
         }

         return out;
      }
   }
}
