package br.com.coreplugins.spawners.service;

import br.com.coreplugins.spawners.SpawnersProduct;
import br.com.coreplugins.spawners.model.DropType;
import br.com.coreplugins.spawners.model.SpawnerType;
import br.com.coreplugins.spawners.util.Items;
import br.com.coreplugins.spawners.util.Text;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.bukkit.inventory.ItemStack;

public final class DropItems {
   private static final String TAG = "drop";
   private static final List DEFAULT_LORE = Arrays.asList("&7Drop do {type}&7.", "", "&8Guarde de volta no gerador", "&8para poder vendê-lo.");
   private final SpawnersProduct plugin;
   private final byte[] secret;

   public DropItems(SpawnersProduct plugin) {
      this.plugin = plugin;
      this.secret = this.loadSecret();
   }

   public ItemStack create(SpawnerType t, DropType d, int amount) {
      ItemStack it = Items.parse(d.materialSpec, 1);
      Map<String, String> vars = Text.vars("drop", Text.color(d.name), "type", Text.color(t.display), "entity", t.entityName == null ? "" : t.entityName);
      String name = d.itemName != null ? d.itemName : d.name;
      List<String> lore = d.itemLore != null && !d.itemLore.isEmpty() ? d.itemLore : DEFAULT_LORE;
      Items.decorate(it, name, lore, vars, false);
      Items.withTag(this.plugin.getLoader(), it, "drop", t.id + ";" + d.key + ";" + this.sign(t.id, d.key));
      it.setAmount(Math.max(1, amount));
      return it;
   }

   public String[] identify(ItemStack it) {
      String v = Items.readTag(this.plugin.getLoader(), it, "drop");
      if (v == null) {
         return null;
      } else {
         String[] p = v.split(";");
         if (p.length != 3) {
            return null;
         } else {
            byte[] given = p[2].getBytes(StandardCharsets.UTF_8);
            byte[] expected = this.sign(p[0], p[1]).getBytes(StandardCharsets.UTF_8);
            return MessageDigest.isEqual(given, expected) ? new String[]{p[0], p[1]} : null;
         }
      }
   }

   private String sign(String typeId, String dropKey) {
      try {
         Mac mac = Mac.getInstance("HmacSHA256");
         mac.init(new SecretKeySpec(this.secret, "HmacSHA256"));
         byte[] out = mac.doFinal((typeId + ";" + dropKey).getBytes(StandardCharsets.UTF_8));
         return hex(out, 12);
      } catch (Exception e) {
         throw new IllegalStateException("Não foi possível assinar o drop", e);
      }
   }

   private static String hex(byte[] bytes, int chars) {
      StringBuilder sb = new StringBuilder();

      for(byte b : bytes) {
         sb.append(String.format("%02x", b & 255));
      }

      return sb.substring(0, Math.min(chars, sb.length()));
   }

   private byte[] loadSecret() {
      File f = new File(this.plugin.getDataFolder(), "drop.key");

      try {
         if (f.isFile()) {
            String s = (new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)).trim();
            if (s.length() >= 32) {
               return s.getBytes(StandardCharsets.UTF_8);
            }
         }

         byte[] raw = new byte[32];
         (new SecureRandom()).nextBytes(raw);
         String s = hex(raw, 64);
         if (!f.getParentFile().isDirectory()) {
            f.getParentFile().mkdirs();
         }

         Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8), new OpenOption[0]);
         return s.getBytes(StandardCharsets.UTF_8);
      } catch (IOException e) {
         this.plugin.getLogger().warning("Não foi possível salvar drop.key (" + e.getMessage() + "). Os drops coletados antes de reiniciar o servidor deixarão de ser aceitos.");
         byte[] raw = new byte[32];
         (new SecureRandom()).nextBytes(raw);
         return raw;
      }
   }
}
