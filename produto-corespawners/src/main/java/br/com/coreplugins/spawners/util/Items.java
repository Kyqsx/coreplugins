package br.com.coreplugins.spawners.util;

import java.lang.reflect.Field;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

public final class Items {
   private static final String MARK = "§r§r§r";
   private static final String MAGIC = "CS2;";
   private static final Map ALIASES = new HashMap();
   private static final String TEXTURE_HOST = "textures.minecraft.net";
   private static final String TEXTURE_BASE = "http://textures.minecraft.net/texture/";
   private static final Pattern TEXTURE_HASH = Pattern.compile("^[0-9a-fA-F]{20,128}$");
   private static final Pattern URL_IN_JSON = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");
   private static final Map HEAD_CACHE = new ConcurrentHashMap();
   private static final boolean PDC;

   private Items() {
   }

   private static void alias(String modern, String legacy) {
      ALIASES.put(modern, legacy);
      ALIASES.put(legacy, modern);
   }

   public static Material material(String raw) {
      if (raw == null) {
         return null;
      } else {
         String n = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
         Material m = Material.getMaterial(n);
         if (m != null) {
            return m;
         } else {
            String other = (String)ALIASES.get(n);
            return other == null ? null : Material.getMaterial(other);
         }
      }
   }

   public static ItemStack parse(String spec, int amount) {
      int qty = Math.max(1, amount);
      if (spec != null && !spec.trim().isEmpty()) {
         String s = spec.trim();
         String low = s.toLowerCase(Locale.ROOT);
         if (low.startsWith("texture:")) {
            return textureHead(s.substring(8), qty);
         } else if (low.startsWith("head:")) {
            String v = s.substring(5).trim();
            return toTextureUrl(v) != null ? textureHead(v, qty) : playerHead(v, qty);
         } else if (!low.startsWith("http://") && !low.startsWith("https://") && toTextureUrl(s) == null) {
            short data = 0;
            String name = s;
            int i = s.indexOf(58);
            if (i > 0) {
               name = s.substring(0, i);

               try {
                  data = Short.parseShort(s.substring(i + 1).trim());
               } catch (NumberFormatException var9) {
                  data = 0;
               }
            }

            if (!name.equalsIgnoreCase("PLAYER_HEAD") && !name.equalsIgnoreCase("SKULL_ITEM")) {
               Material m = material(name);
               if (m == null) {
                  return new ItemStack(Material.PAPER, qty);
               } else {
                  return data != 0 ? new ItemStack(m, qty, data) : new ItemStack(m, qty);
               }
            } else {
               return skullBase(qty);
            }
         } else {
            return textureHead(s, qty);
         }
      } else {
         return new ItemStack(Material.PAPER, qty);
      }
   }

   private static ItemStack skullBase(int amount) {
      Material modern = Material.getMaterial("PLAYER_HEAD");
      if (modern != null) {
         return new ItemStack(modern, amount);
      } else {
         Material legacy = Material.getMaterial("SKULL_ITEM");
         return new ItemStack(legacy == null ? Material.PAPER : legacy, amount, (short)3);
      }
   }

   public static ItemStack playerHead(String playerName, int amount) {
      ItemStack it = skullBase(amount);
      ItemMeta meta = it.getItemMeta();
      if (meta instanceof SkullMeta && playerName != null && !playerName.isEmpty()) {
         try {
            ((SkullMeta)meta).setOwner(playerName);
            it.setItemMeta(meta);
         } catch (Throwable var5) {
         }
      }

      return it;
   }

   public static ItemStack textureHead(String raw, int amount) {
      String url = toTextureUrl(raw);
      ItemStack base = skullBase(amount);
      if (url == null) {
         return base;
      } else {
         ItemStack cached = (ItemStack)HEAD_CACHE.get(url);
         if (cached != null) {
            ItemStack copy = cached.clone();
            copy.setAmount(Math.max(1, amount));
            return copy;
         } else {
            ItemMeta meta = base.getItemMeta();
            if (meta instanceof SkullMeta && applyTexture((SkullMeta)meta, url)) {
               base.setItemMeta(meta);
               HEAD_CACHE.put(url, base.clone());
            }

            return base;
         }
      }
   }

   static String toTextureUrl(String raw) {
      if (raw == null) {
         return null;
      } else {
         String s = raw.trim();
         if (s.isEmpty()) {
            return null;
         } else if (TEXTURE_HASH.matcher(s).matches()) {
            return "http://textures.minecraft.net/texture/" + s.toLowerCase(Locale.ROOT);
         } else if (!s.regionMatches(true, 0, "http://", 0, 7) && !s.regionMatches(true, 0, "https://", 0, 8)) {
            if (s.length() < 20) {
               return null;
            } else {
               try {
                  String json = new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
                  Matcher m = URL_IN_JSON.matcher(json);
                  if (m.find() && !m.group(1).equals(s)) {
                     return toTextureUrl(m.group(1));
                  }
               } catch (IllegalArgumentException var5) {
               }

               return null;
            }
         } else {
            try {
               URI u = new URI(s);
               String path = u.getPath();
               if (u.getHost() != null && u.getHost().equalsIgnoreCase("textures.minecraft.net") && path != null && path.startsWith("/texture/")) {
                  String hash = path.substring("/texture/".length());
                  return TEXTURE_HASH.matcher(hash).matches() ? "http://textures.minecraft.net/texture/" + hash.toLowerCase(Locale.ROOT) : null;
               } else {
                  return null;
               }
            } catch (URISyntaxException var6) {
               return null;
            }
         }
      }
   }

   private static boolean applyTexture(SkullMeta meta, String url) {
      UUID id = UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8));

      try {
         if (viaBukkitProfile(meta, id, url)) {
            return true;
         }
      } catch (Throwable var5) {
      }

      try {
         return viaAuthlib(meta, id, url);
      } catch (Throwable var4) {
         return false;
      }
   }

   private static boolean viaBukkitProfile(SkullMeta meta, UUID id, String url) throws Exception {
      Class<?> profileCls;
      try {
         profileCls = Class.forName("org.bukkit.profile.PlayerProfile");
      } catch (ClassNotFoundException var7) {
         return false;
      }

      Class<?> texturesCls = Class.forName("org.bukkit.profile.PlayerTextures");
      Object profile = Bukkit.class.getMethod("createPlayerProfile", UUID.class, String.class).invoke((Object)null, id, "CoreHead");
      Object textures = profileCls.getMethod("getTextures").invoke(profile);
      texturesCls.getMethod("setSkin", URL.class).invoke(textures, new URL(url));
      profileCls.getMethod("setTextures", texturesCls).invoke(profile, textures);
      SkullMeta.class.getMethod("setOwnerProfile", profileCls).invoke(meta, profile);
      return true;
   }

   private static boolean viaAuthlib(SkullMeta meta, UUID id, String url) throws Exception {
      String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
      String value = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
      Class<?> gameProfile = Class.forName("com.mojang.authlib.GameProfile");
      Class<?> property = Class.forName("com.mojang.authlib.properties.Property");
      Object profile = gameProfile.getConstructor(UUID.class, String.class).newInstance(id, "CoreHead");
      Object prop = property.getConstructor(String.class, String.class).newInstance("textures", value);
      Object props = gameProfile.getMethod("getProperties").invoke(profile);
      Class.forName("com.google.common.collect.Multimap").getMethod("put", Object.class, Object.class).invoke(props, "textures", prop);
      Field f = meta.getClass().getDeclaredField("profile");
      f.setAccessible(true);
      f.set(meta, profile);
      return true;
   }

   public static void spawnerType(ItemStack it, EntityType type) {
      try {
         ItemMeta meta = it.getItemMeta();
         if (meta instanceof BlockStateMeta) {
            BlockStateMeta bsm = (BlockStateMeta)meta;
            BlockState st = bsm.getBlockState();
            if (st instanceof CreatureSpawner) {
               ((CreatureSpawner)st).setSpawnedType(type);
               bsm.setBlockState(st);
               it.setItemMeta(bsm);
            }
         }
      } catch (Throwable var5) {
      }

   }

   public static ItemStack build(ConfigurationSection sec, Map vars) {
      if (sec == null) {
         return new ItemStack(Material.PAPER);
      } else {
         ItemStack it = parse(Text.apply(sec.getString("material", "PAPER"), vars), sec.getInt("amount", 1));
         decorate(it, sec.getString("name"), sec.getStringList("lore"), vars, sec.getBoolean("glow", false));
         return it;
      }
   }

   public static void decorate(ItemStack it, String name, List lore, Map vars, boolean glow) {
      ItemMeta meta = it.getItemMeta();
      if (meta != null) {
         if (name != null) {
            meta.setDisplayName(Text.render(name, vars));
         }

         if (lore != null) {
            meta.setLore(Text.render(lore, vars));
         }

         if (glow) {
            Enchantment glowEnchant = Enchantment.getByName("DURABILITY");
            if (glowEnchant != null) {
               meta.addEnchant(glowEnchant, 1, true);
               meta.addItemFlags(new ItemFlag[]{ItemFlag.HIDE_ENCHANTS});
            }
         }

         it.setItemMeta(meta);
      }
   }

   private static boolean detectPdc() {
      try {
         Class.forName("org.bukkit.persistence.PersistentDataContainer");
         return true;
      } catch (Throwable var1) {
         return false;
      }
   }

   public static boolean pdcAvailable() {
      return PDC;
   }

   public static ItemStack withTag(Plugin owner, ItemStack it, String key, String payload) {
      ItemMeta meta = it.getItemMeta();
      if (meta == null) {
         return it;
      } else {
         if (PDC) {
            try {
               PdcTag.write(owner, meta, key, payload);
               it.setItemMeta(meta);
               return it;
            } catch (Throwable var7) {
            }
         }

         List<String> lore = meta.hasLore() ? new ArrayList(meta.getLore()) : new ArrayList();
         if (lore.isEmpty()) {
            lore.add("§7");
         }

         int last = lore.size() - 1;
         lore.set(last, (String)lore.get(last) + "§r§r§r" + encode("CS2;" + key + "|" + payload));
         meta.setLore(lore);
         it.setItemMeta(meta);
         return it;
      }
   }

   public static String readTag(Plugin owner, ItemStack it, String key) {
      if (it != null && it.hasItemMeta()) {
         ItemMeta meta = it.getItemMeta();
         if (meta == null) {
            return null;
         } else {
            if (PDC) {
               try {
                  String v = PdcTag.read(owner, meta, key);
                  if (v != null) {
                     return v;
                  }
               } catch (Throwable var9) {
               }
            }

            if (!meta.hasLore()) {
               return null;
            } else {
               String prefix = "CS2;" + key + "|";

               for(String line : meta.getLore()) {
                  int idx = line.lastIndexOf("§r§r§r");
                  if (idx >= 0) {
                     String decoded = decode(line.substring(idx + "§r§r§r".length()));
                     if (decoded != null && decoded.startsWith(prefix)) {
                        return decoded.substring(prefix.length());
                     }
                  }
               }

               return null;
            }
         }
      } else {
         return null;
      }
   }

   public static ItemStack withMark(Plugin owner, ItemStack it, String typeId, int stack, boolean egg) {
      return withTag(owner, it, "spawner", typeId + ";" + stack + ";" + (egg ? 1 : 0));
   }

   public static String[] readMark(Plugin owner, ItemStack it) {
      String v = readTag(owner, it, "spawner");
      if (v == null) {
         return null;
      } else {
         String[] parts = v.split(";");
         if (parts.length == 2) {
            return new String[]{parts[0], parts[1], "1"};
         } else {
            return parts.length == 3 ? parts : null;
         }
      }
   }

   private static String encode(String s) {
      StringBuilder sb = new StringBuilder();

      for(byte b : s.getBytes(StandardCharsets.UTF_8)) {
         String hex = String.format("%02x", b & 255);
         sb.append('§').append(hex.charAt(0)).append('§').append(hex.charAt(1));
      }

      return sb.toString();
   }

   private static String decode(String s) {
      StringBuilder hex = new StringBuilder();

      for(int i = 0; i + 1 < s.length(); i += 2) {
         if (s.charAt(i) != 167) {
            return null;
         }

         char c = s.charAt(i + 1);
         if (Character.digit(c, 16) < 0) {
            return null;
         }

         hex.append(c);
      }

      if (hex.length() != 0 && hex.length() % 2 == 0) {
         byte[] out = new byte[hex.length() / 2];

         for(int i = 0; i < out.length; ++i) {
            out[i] = (byte)Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
         }

         return new String(out, StandardCharsets.UTF_8);
      } else {
         return null;
      }
   }

   static {
      alias("SPAWNER", "MOB_SPAWNER");
      alias("GUNPOWDER", "SULPHUR");
      alias("EXPERIENCE_BOTTLE", "EXP_BOTTLE");
      alias("ENDER_EYE", "EYE_OF_ENDER");
      alias("PLAYER_HEAD", "SKULL_ITEM");
      alias("REDSTONE_TORCH", "REDSTONE_TORCH_ON");
      alias("BEEF", "RAW_BEEF");
      alias("COOKED_BEEF", "COOKED_BEEF");
      alias("PORKCHOP", "PORK");
      alias("COOKED_PORKCHOP", "GRILLED_PORK");
      alias("CHICKEN", "RAW_CHICKEN");
      alias("MUTTON", "RAW_MUTTON");
      alias("GOLDEN_SWORD", "GOLD_SWORD");
      alias("CLOCK", "WATCH");
      alias("WRITABLE_BOOK", "BOOK_AND_QUILL");
      alias("GLASS_PANE", "THIN_GLASS");
      alias("SLIME_BALL", "SLIME_BALL");
      PDC = detectPdc();
   }
}
