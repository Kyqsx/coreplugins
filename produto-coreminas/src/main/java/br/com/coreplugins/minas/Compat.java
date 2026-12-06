package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Isola o que muda entre 1.8.x e 1.21.x (materiais com "data" só existem antes da 1.13).
 * Nada aqui usa API que não exista na 1.8.8.
 */
final class Compat {

    static final int MINOR = detectar();

    private Compat() {
    }

    private static int detectar() {
        try {
            String v = Bukkit.getBukkitVersion().split("-")[0];
            return Integer.parseInt(v.split("\\.")[1]);
        } catch (Exception e) {
            return 8;
        }
    }

    /** true até a 1.12.x: blocos e itens têm "data" (ex.: WOOL:14). */
    static boolean legado() {
        return MINOR < 13;
    }

    /** Menor Y permitido no mundo (1.18+ vai até -64). */
    static int yMinimo() {
        return MINOR >= 18 ? -64 : 0;
    }

    /** Maior Y permitido no mundo (1.18+ vai até 319). */
    static int yMaximo() {
        return MINOR >= 18 ? 319 : 255;
    }

    static String cor(String s) {
        return s == null ? "" : ChatColor.translateAlternateColorCodes('&', s);
    }

    static final class MatData {
        final Material material;
        final int data;

        MatData(Material material, int data) {
            this.material = material;
            this.data = data;
        }
    }

    /** Lê "MATERIAL" ou "MATERIAL:data". Devolve null se o material não existe nesta versão. */
    static MatData parse(String texto) {
        if (texto == null) {
            return null;
        }
        String t = texto.trim();
        int data = 0;
        int i = t.indexOf(':');
        if (i >= 0) {
            try {
                data = Integer.parseInt(t.substring(i + 1).trim());
            } catch (NumberFormatException e) {
                return null;
            }
            t = t.substring(0, i);
        }
        Material m = Material.matchMaterial(t.trim().toUpperCase(Locale.ROOT));
        if (m == null) {
            return null;
        }
        return new MatData(m, Math.max(0, data));
    }

    @SuppressWarnings("deprecation")
    static void setBloco(Block b, Material m, int data) {
        b.setType(m);
        if (legado() && data != 0) {
            b.setData((byte) data);
        }
    }

    @SuppressWarnings("deprecation")
    static int dataDe(Block b) {
        return legado() ? b.getData() : 0;
    }

    @SuppressWarnings("deprecation")
    static ItemStack item(Material m, int data) {
        return legado() ? new ItemStack(m, 1, (short) data) : new ItemStack(m);
    }

    /** Primeiro material que existir nesta versão (nomes novos e antigos). STONE se nenhum existir. */
    static Material material(String... nomes) {
        for (String n : nomes) {
            Material m = Material.getMaterial(n);
            if (m != null) {
                return m;
            }
        }
        return Material.STONE;
    }

    /** STONE_BRICKS -> "Stone Bricks". */
    static String nomeBonito(Material m) {
        StringBuilder sb = new StringBuilder();
        for (String parte : m.name().toLowerCase(Locale.ROOT).split("_")) {
            if (parte.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(parte.charAt(0))).append(parte.substring(1));
        }
        return sb.toString();
    }

    /** 1500.5 -> "1.500,5" (padrão brasileiro). */
    static String numero(double valor) {
        DecimalFormat df = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(new Locale("pt", "BR")));
        return df.format(valor);
    }

    static String semCor(String s) {
        return s == null ? "" : ChatColor.stripColor(s);
    }

    static String tempo(long segundos) {
        if (segundos < 0) {
            segundos = 0;
        }
        if (segundos >= 3600) {
            return String.format(Locale.ROOT, "%dh %02dm", segundos / 3600, (segundos % 3600) / 60);
        }
        return String.format(Locale.ROOT, "%02d:%02d", segundos / 60, segundos % 60);
    }
}
