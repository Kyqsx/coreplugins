package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Array;
import java.lang.reflect.Method;

/**
 * Title e Actionbar do 1.8.x ao 1.21.x. O pom compila contra a API 1.8.8, onde isso não existe,
 * então tudo é por reflexão: API nova quando houver, pacote do servidor (NMS) nas versões antigas.
 */
final class Aviso {

    private Aviso() {
    }

    static void titulo(Player p, String titulo) {
        if (titulo == null || titulo.isEmpty()) {
            return;
        }
        try {
            Method m = Player.class.getMethod("sendTitle", String.class, String.class, int.class, int.class, int.class);
            m.invoke(p, titulo, "", 10, 60, 20);
            return;
        } catch (NoSuchMethodException ignorado) {
            // 1.8 a 1.10: tenta as outras formas abaixo
        } catch (Exception e) {
            return;
        }
        try {
            Method m = Player.class.getMethod("sendTitle", String.class, String.class);
            m.invoke(p, titulo, "");
            return;
        } catch (NoSuchMethodException ignorado) {
            // cai no pacote
        } catch (Exception e) {
            return;
        }
        try {
            String nms = nms();
            Class<?> pacote = Class.forName(nms + "PacketPlayOutTitle");
            Class<?> acao = Class.forName(nms + "PacketPlayOutTitle$EnumTitleAction");
            Class<?> comp = Class.forName(nms + "IChatBaseComponent");
            enviar(p, pacote.getConstructor(int.class, int.class, int.class).newInstance(10, 60, 20));
            enviar(p, pacote.getConstructor(acao, comp).newInstance(acao.getField("TITLE").get(null), json(titulo)));
        } catch (Throwable t) {
            // versão sem suporte: ignora
        }
    }

    static void actionbar(Player p, String texto) {
        if (texto == null || texto.isEmpty()) {
            return;
        }
        try {
            // 1.9+ (Spigot): player.spigot().sendMessage(ChatMessageType.ACTION_BAR, componentes)
            Class<?> tipo = Class.forName("net.md_5.bungee.api.ChatMessageType");
            Object acao = tipo.getField("ACTION_BAR").get(null);
            Class<?> tc = Class.forName("net.md_5.bungee.api.chat.TextComponent");
            Object comps = tc.getMethod("fromLegacyText", String.class).invoke(null, texto);
            Class<?> bc = Class.forName("net.md_5.bungee.api.chat.BaseComponent");
            Object spigot = Player.class.getMethod("spigot").invoke(p);
            Class<?> spigotClasse = Class.forName("org.bukkit.entity.Player$Spigot");
            spigotClasse.getMethod("sendMessage", tipo, Array.newInstance(bc, 0).getClass()).invoke(spigot, acao, comps);
            return;
        } catch (Throwable ignorado) {
            // 1.8.x: cai no pacote
        }
        try {
            String nms = nms();
            Class<?> pacote = Class.forName(nms + "PacketPlayOutChat");
            Class<?> comp = Class.forName(nms + "IChatBaseComponent");
            enviar(p, pacote.getConstructor(comp, byte.class).newInstance(json(texto), (byte) 2));
        } catch (Throwable t) {
            // versão sem suporte: ignora
        }
    }

    private static String nms() {
        String pacote = Bukkit.getServer().getClass().getPackage().getName();
        return "net.minecraft.server." + pacote.substring(pacote.lastIndexOf('.') + 1) + ".";
    }

    private static Object json(String texto) throws Exception {
        String esc = texto.replace("\\", "\\\\").replace("\"", "\\\"");
        Class<?> ser = Class.forName(nms() + "IChatBaseComponent$ChatSerializer");
        return ser.getMethod("a", String.class).invoke(null, "{\"text\":\"" + esc + "\"}");
    }

    private static void enviar(Player p, Object pacote) throws Exception {
        Object handle = p.getClass().getMethod("getHandle").invoke(p);
        Object con = handle.getClass().getField("playerConnection").get(handle);
        con.getClass().getMethod("sendPacket", Class.forName(nms() + "Packet")).invoke(con, pacote);
    }
}
