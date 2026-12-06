package br.com.coreplugins.minas;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Marca invisível na descrição do item (códigos de cor em hexadecimal, o mesmo truque do coreSpawners),
 * sem depender de NBT: vale da 1.8 às versões atuais. Usada para saber a que mina o machado pertence.
 */
final class Marca {

    private static final String SEP = "\u00a7r\u00a7r\u00a7r";
    private static final String MAGICO = "CMA;";

    private Marca() {
    }

    /** Grava o dado na última linha da descrição do item. */
    static ItemStack gravar(ItemStack item, String dado) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        List<String> lore = meta.hasLore() ? new ArrayList<String>(meta.getLore()) : new ArrayList<String>();
        if (lore.isEmpty()) {
            lore.add("\u00a77");
        }
        int ultimo = lore.size() - 1;
        lore.set(ultimo, lore.get(ultimo) + SEP + codificar(MAGICO + dado));
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    /** Dado gravado por {@link #gravar}, ou {@code null} se o item não tem a marca. */
    static String ler(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) {
            return null;
        }
        for (String linha : meta.getLore()) {
            int idx = linha.lastIndexOf(SEP);
            if (idx < 0) {
                continue;
            }
            String decodificado = decodificar(linha.substring(idx + SEP.length()));
            if (decodificado != null && decodificado.startsWith(MAGICO)) {
                return decodificado.substring(MAGICO.length());
            }
        }
        return null;
    }

    private static String codificar(String s) {
        StringBuilder sb = new StringBuilder();
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            String hex = String.format("%02x", b & 0xff);
            sb.append('\u00a7').append(hex.charAt(0)).append('\u00a7').append(hex.charAt(1));
        }
        return sb.toString();
    }

    private static String decodificar(String s) {
        StringBuilder hex = new StringBuilder();
        for (int i = 0; i + 1 < s.length(); i += 2) {
            if (s.charAt(i) != '\u00a7') {
                return null;
            }
            char c = s.charAt(i + 1);
            if (Character.digit(c, 16) < 0) {
                return null;
            }
            hex.append(c);
        }
        if (hex.length() == 0 || hex.length() % 2 != 0) {
            return null;
        }
        byte[] saida = new byte[hex.length() / 2];
        for (int i = 0; i < saida.length; i++) {
            saida[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return new String(saida, StandardCharsets.UTF_8);
    }
}
