package br.com.coreplugins.plots;

import java.lang.reflect.Field;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class Heads {
   private static final String HOST = "textures.minecraft.net";
   private static final String BASE = "http://textures.minecraft.net/texture/";
   private static final Pattern HASH = Pattern.compile("^[0-9a-fA-F]{16,128}$");
   private static final Pattern URL_IN_JSON = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");
   private static final Map<String, ItemStack> CACHE = new ConcurrentHashMap<String, ItemStack>();

   private Heads() {
   }

   public static ItemStack fromTexture(String raw) {
      String url = toUrl(raw);
      if (url == null) {
         return null;
      } else {
         ItemStack cached = CACHE.get(url);
         if (cached != null) {
            return cached.clone();
         } else {
            ItemStack head = baseHead();
            if (head == null) {
               return null;
            } else {
               ItemMeta meta = head.getItemMeta();
               if (meta instanceof SkullMeta && applyTexture((SkullMeta)meta, url)) {
                  head.setItemMeta(meta);
                  CACHE.put(url, head.clone());
                  return head;
               } else {
                  return null;
               }
            }
         }
      }
   }

   static String toUrl(String raw) {
      if (raw == null) {
         return null;
      } else {
         String s = raw.trim();
         if (s.isEmpty()) {
            return null;
         } else if (HASH.matcher(s).matches()) {
            return "http://textures.minecraft.net/texture/" + s.toLowerCase();
         } else if (!s.regionMatches(true, 0, "http://", 0, 7) && !s.regionMatches(true, 0, "https://", 0, 8)) {
            try {
               String json = new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
               Matcher m = URL_IN_JSON.matcher(json);
               if (m.find() && !m.group(1).equals(s)) {
                  return toUrl(m.group(1));
               }
            } catch (IllegalArgumentException var5) {
            }

            return null;
         } else {
            try {
               URI u = new URI(s);
               String path = u.getPath();
               if (u.getHost() != null && u.getHost().equalsIgnoreCase("textures.minecraft.net") && path != null && path.startsWith("/texture/")) {
                  String hash = path.substring("/texture/".length());
                  return HASH.matcher(hash).matches() ? "http://textures.minecraft.net/texture/" + hash.toLowerCase() : null;
               } else {
                  return null;
               }
            } catch (URISyntaxException var6) {
               return null;
            }
         }
      }
   }

   private static ItemStack baseHead() {
      Material m = Material.getMaterial("PLAYER_HEAD");
      if (m != null) {
         return new ItemStack(m);
      } else {
         m = Material.getMaterial("SKULL_ITEM");
         return m == null ? null : new ItemStack(m, 1, (short)3);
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
}
