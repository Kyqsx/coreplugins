package br.com.coreplugins.economias.hook;

import br.com.coreplugins.economias.EconomiasProduct;
import br.com.coreplugins.economias.economy.Currency;
import br.com.coreplugins.economias.storage.Storage;
import br.com.coreplugins.economias.util.Amounts;
import java.util.List;
import java.util.Locale;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

public final class PapiHook extends PlaceholderExpansion {
   private final EconomiasProduct plugin;

   private PapiHook(EconomiasProduct plugin) {
      this.plugin = plugin;
   }

   public static Object register(EconomiasProduct plugin) {
      PapiHook hook = new PapiHook(plugin);
      hook.register();
      return hook;
   }

   public static void unregister(Object hook) {
      if (hook instanceof PapiHook) {
         ((PapiHook)hook).unregister();
      }

   }

   public String getIdentifier() {
      return "economias";
   }

   public String getAuthor() {
      return "CorePlugins";
   }

   public String getVersion() {
      return this.plugin.getVersion();
   }

   public boolean persist() {
      return true;
   }

   public boolean canRegister() {
      return true;
   }

   public String onRequest(OfflinePlayer player, String params) {
      String p = params.toLowerCase(Locale.ROOT);
      if (p.startsWith("top_")) {
         String[] parts = p.split("_");
         if (parts.length < 4) {
            return "";
         } else {
            String field = parts[parts.length - 1];

            int pos;
            try {
               pos = Integer.parseInt(parts[parts.length - 2]);
            } catch (NumberFormatException var11) {
               return "";
            }

            StringBuilder id = new StringBuilder();

            for(int i = 1; i < parts.length - 2; ++i) {
               if (i > 1) {
                  id.append('_');
               }

               id.append(parts[i]);
            }

            Currency c = this.plugin.getCurrencies().get(id.toString());
            if (c == null) {
               return "";
            } else {
               List<Storage.TopEntry> list = this.plugin.getTop().get(c.getId());
               if (pos >= 1 && pos <= list.size()) {
                  Storage.TopEntry e = (Storage.TopEntry)list.get(pos - 1);
                  return field.equals("name") ? e.name : c.format(e.balance);
               } else {
                  return field.equals("name") ? "-" : "0";
               }
            }
         }
      } else if (player == null) {
         return "";
      } else {
         boolean formatted = p.endsWith("_formatted");
         String id = formatted ? p.substring(0, p.length() - "_formatted".length()) : p;
         Currency c = this.plugin.getCurrencies().get(id);
         if (c == null) {
            return null;
         } else {
            double balance = this.plugin.getService().get(player.getUniqueId(), c);
            return formatted ? c.format(balance) : Amounts.raw(balance);
         }
      }
   }
}
