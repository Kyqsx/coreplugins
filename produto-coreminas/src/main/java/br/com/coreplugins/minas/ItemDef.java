package br.com.coreplugins.minas;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Um item do recompensas.yml (blocos Preview e Item), no mesmo formato do yMinas. */
final class ItemDef {

    final boolean customSkull;
    final String url;
    final Material material;
    final int data;
    final String nome;
    final int quantidade;
    final List<String> lore = new ArrayList<String>();
    final List<String> encantos = new ArrayList<String>();

    private ItemDef(boolean customSkull, String url, Material material, int data, String nome, int quantidade) {
        this.customSkull = customSkull;
        this.url = url;
        this.material = material;
        this.data = data;
        this.nome = nome;
        this.quantidade = quantidade;
    }

    static ItemDef padrao() {
        return new ItemDef(false, "", Material.STONE, 0, "", 1);
    }

    /** Lê um bloco (CustomSkull, URL, ID, Data, Name, Amount, Lore, Enchants). Devolve null (razão em erro[0]) se inválido. */
    static ItemDef ler(ConfigurationSection c, String[] erro) {
        if (c == null) {
            erro[0] = "bloco ausente";
            return null;
        }
        boolean skull = c.getBoolean("CustomSkull", false);
        String url = c.getString("URL", "");
        url = url == null ? "" : url.trim();
        Material m;
        int data = Math.max(0, c.getInt("Data", 0));
        if (skull && !url.isEmpty()) {
            m = Compat.material("PLAYER_HEAD", "SKULL_ITEM");
            data = Compat.legado() ? 3 : 0;
        } else {
            Object id = c.get("ID", "STONE");
            Compat.MatData md = resolver(String.valueOf(id));
            if (md == null) {
                erro[0] = "ID inválido nesta versão: " + id + (Compat.legado() ? "" : " (use o nome do material; ID numérico só até a 1.12)");
                return null;
            }
            m = md.material;
            data = Math.max(data, md.data);
        }
        int qtd = Math.max(1, Math.min(64, c.getInt("Amount", 1)));
        ItemDef d = new ItemDef(skull && !url.isEmpty(), url, m, data, c.getString("Name", ""), qtd);
        d.lore.addAll(c.getStringList("Lore"));
        for (String e : c.getStringList("Enchants")) {
            if (e != null && !e.trim().isEmpty()) {
                d.encantos.add(e.trim());
            }
        }
        return d;
    }

    /** "STONE", "STONE:1" ou, só até a 1.12, o ID numérico ("1", "35:14"). */
    private static Compat.MatData resolver(String t) {
        t = t.trim();
        if (t.matches("\\d+(:\\d+)?")) {
            if (!Compat.legado()) {
                return null;
            }
            try {
                String[] p = t.split(":");
                Method g = Material.class.getMethod("getMaterial", int.class);
                Material mat = (Material) g.invoke(null, Integer.parseInt(p[0]));
                if (mat == null) {
                    return null;
                }
                return new Compat.MatData(mat, p.length > 1 ? Integer.parseInt(p[1]) : 0);
            } catch (Exception e) {
                return null;
            }
        }
        return Compat.parse(t);
    }

    ItemStack montar() {
        ItemStack item = Compat.item(material, data);
        item.setAmount(quantidade);
        for (String e : encantos) {
            String[] p = e.split(":");
            Enchantment en = achar(p[0].trim());
            if (en == null) {
                continue;
            }
            int nivel = 1;
            if (p.length > 1) {
                try {
                    nivel = Math.max(1, Integer.parseInt(p[1].trim()));
                } catch (NumberFormatException ignorado) {
                    nivel = 1;
                }
            }
            item.addUnsafeEnchantment(en, nivel);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (nome != null && !nome.isEmpty()) {
                meta.setDisplayName(Compat.cor(nome));
            }
            if (!lore.isEmpty()) {
                List<String> l = new ArrayList<String>();
                for (String s : lore) {
                    l.add(Compat.cor(s));
                }
                meta.setLore(l);
            }
            if (customSkull) {
                textura(meta, url);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    /** Nome antigo (DAMAGE_ALL) funciona em todas as versões; o nome novo (sharpness) só da 1.13 em diante. */
    private static Enchantment achar(String nome) {
        Enchantment e = Enchantment.getByName(nome.toUpperCase(Locale.ROOT));
        if (e != null) {
            return e;
        }
        try {
            Class<?> nk = Class.forName("org.bukkit.NamespacedKey");
            Object chave = nk.getMethod("minecraft", String.class).invoke(null, nome.toLowerCase(Locale.ROOT));
            return (Enchantment) Enchantment.class.getMethod("getByKey", nk).invoke(null, chave);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String base64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    /** Aceita a URL completa da textura, só o hash dela, ou o valor base64 pronto. Tudo por reflexão (1.8 a 1.21). */
    private static void textura(ItemMeta meta, String valor) {
        try {
            String v = valor.trim();
            String b64;
            if (v.startsWith("http")) {
                b64 = base64("{\"textures\":{\"SKIN\":{\"url\":\"" + v + "\"}}}");
            } else if (v.matches("[0-9a-fA-F]{20,64}")) {
                b64 = base64("{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + v + "\"}}}");
            } else {
                b64 = v;
            }
            Class<?> gp = Class.forName("com.mojang.authlib.GameProfile");
            Object perfil = gp.getConstructor(UUID.class, String.class)
                    .newInstance(UUID.nameUUIDFromBytes(b64.getBytes(StandardCharsets.UTF_8)), "coreminas");
            Class<?> pr = Class.forName("com.mojang.authlib.properties.Property");
            Object prop = pr.getConstructor(String.class, String.class).newInstance("textures", b64);
            Object props = gp.getMethod("getProperties").invoke(perfil);
            Class.forName("com.google.common.collect.Multimap")
                    .getMethod("put", Object.class, Object.class).invoke(props, "textures", prop);
            try {
                Method set = meta.getClass().getDeclaredMethod("setProfile", gp);
                set.setAccessible(true);
                set.invoke(meta, perfil);
            } catch (NoSuchMethodException semMetodo) {
                Field f = meta.getClass().getDeclaredField("profile");
                f.setAccessible(true);
                f.set(meta, perfil);
            }
        } catch (Throwable t) {
            // cabeça fica sem textura (Steve); não derruba a recompensa
        }
    }
}
