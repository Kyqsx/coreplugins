package br.com.coreplugins.economias.economy;

import br.com.coreplugins.economias.util.Amounts;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public final class Currency {
   private static final Map<String, List<String>> DEFAULT_SUBS = new LinkedHashMap<>();
   private final String id;
   private final String singular;
   private final String plural;
   private final Format format;
   private final double defaultBalance;
   private final String commandName;
   private final List<String> aliases;
   private final Map<String, List<String>> subCommands = new LinkedHashMap<>();
   private final int commandDelay;
   private final boolean payEnabled;
   private final boolean blockOfflinePay;
   private final double minPay;
   private final int topSize;
   private final boolean topGui;
   private final boolean topGuiHeads;
   private final String topGuiTitle;
   private final String topGuiName;
   private final List<String> topGuiLore;
   private final Map<String, String> messages = new HashMap<>();

   public Currency(String id, FileConfiguration c) {
      this.id = id;
      this.singular = c.getString("name.singular", id);
      this.plural = c.getString("name.plural", id);
      this.format = "NUMBER".equalsIgnoreCase(c.getString("format", "LETTER")) ? Currency.Format.NUMBER : Currency.Format.LETTER;
      this.defaultBalance = Math.max((double)0.0F, c.getDouble("default", (double)0.0F));
      this.commandName = c.getString("command.name", id).toLowerCase(Locale.ROOT);
      this.aliases = new ArrayList<>();

      for(String alias : c.getStringList("command.aliases")) {
         this.aliases.add(alias.toLowerCase(Locale.ROOT));
      }

      for (Map.Entry<String, List<String>> e : DEFAULT_SUBS.entrySet()) {
         List<String> configured = c.getStringList("sub-command." + e.getKey());
         List<String> names = new ArrayList<>();

         for(String s : configured.isEmpty() ? e.getValue() : configured) {
            names.add(s.toLowerCase(Locale.ROOT));
         }

         this.subCommands.put(e.getKey(), names);
      }

      this.commandDelay = Math.max(0, c.getInt("command-delay", 0));
      this.payEnabled = c.getBoolean("pay.enabled", true);
      this.blockOfflinePay = c.getBoolean("pay.block-offline", false);
      this.minPay = Math.max((double)0.0F, c.getDouble("pay.min", (double)1.0F));
      this.topSize = Math.max(1, Math.min(50, c.getInt("top.size", 10)));
      this.topGui = c.getBoolean("top.gui", true);
      this.topGuiHeads = c.getBoolean("top.gui-heads", true);
      this.topGuiTitle = c.getString("top.gui-title", "&8TOP &7» &8" + id.toUpperCase(Locale.ROOT));
      this.topGuiName = c.getString("top.gui-name", "&e&l{pos}º &f{player}");
      List<String> lore = c.getStringList("top.gui-lore");
      this.topGuiLore = lore.isEmpty() ? Arrays.asList(" &8• &7Saldo: &a{amount} {unit}") : lore;
      ConfigurationSection ms = c.getConfigurationSection("messages");
      if (ms != null) {
         for(String key : ms.getKeys(false)) {
            String value = ms.isList(key) ? join(ms.getStringList(key)) : ms.getString(key);
            this.messages.put(key, value);
         }
      }

   }

   private static String join(List<String> lines) {
      StringBuilder sb = new StringBuilder();

      for(int i = 0; i < lines.size(); ++i) {
         if (i > 0) {
            sb.append('\n');
         }

         sb.append(lines.get(i));
      }

      return sb.toString();
   }

   public String actionOf(String arg) {
      String low = arg.toLowerCase(Locale.ROOT);

      for (Map.Entry<String, List<String>> e : this.subCommands.entrySet()) {
         if (e.getValue().contains(low)) {
            return e.getKey();
         }
      }

      return null;
   }

   public String primarySub(String action) {
      List<String> l = this.subCommands.get(action);
      return l != null && !l.isEmpty() ? (String)l.get(0) : action;
   }

   public String format(double amount) {
      return this.format == Currency.Format.NUMBER ? Amounts.number(amount) : Amounts.letter(amount);
   }

   public String unit(double amount) {
      return amount == (double)1.0F ? this.singular : this.plural;
   }

   public String message(String key) {
      String m = (String)this.messages.get(key);
      return m == null ? "&c[mensagem ausente: " + key + "]" : m;
   }

   public String getId() {
      return this.id;
   }

   public String getSingular() {
      return this.singular;
   }

   public String getPlural() {
      return this.plural;
   }

   public Format getFormat() {
      return this.format;
   }

   public double getDefaultBalance() {
      return this.defaultBalance;
   }

   public String getCommandName() {
      return this.commandName;
   }

   public List<String> getAliases() {
      return this.aliases;
   }

   public int getCommandDelay() {
      return this.commandDelay;
   }

   public boolean isPayEnabled() {
      return this.payEnabled;
   }

   public boolean isBlockOfflinePay() {
      return this.blockOfflinePay;
   }

   public double getMinPay() {
      return this.minPay;
   }

   public int getTopSize() {
      return this.topSize;
   }

   public boolean isTopGui() {
      return this.topGui;
   }

   public boolean isTopGuiHeads() {
      return this.topGuiHeads;
   }

   public String getTopGuiTitle() {
      return this.topGuiTitle;
   }

   public String getTopGuiName() {
      return this.topGuiName;
   }

   public List<String> getTopGuiLore() {
      return this.topGuiLore;
   }

   static {
      DEFAULT_SUBS.put("add", Arrays.asList("add", "adicionar", "depositar"));
      DEFAULT_SUBS.put("remove", Arrays.asList("remove", "remover", "sacar"));
      DEFAULT_SUBS.put("set", Arrays.asList("set", "setar", "definir"));
      DEFAULT_SUBS.put("pay", Arrays.asList("pay", "pagar", "enviar"));
      DEFAULT_SUBS.put("top", Arrays.asList("top"));
      DEFAULT_SUBS.put("help", Arrays.asList("help", "ajuda"));
      DEFAULT_SUBS.put("forceupdate", Arrays.asList("forceupdate"));
   }

   public static enum Format {
      LETTER,
      NUMBER;

      // $FF: synthetic method
      private static Format[] $values() {
         return new Format[]{LETTER, NUMBER};
      }
   }
}
