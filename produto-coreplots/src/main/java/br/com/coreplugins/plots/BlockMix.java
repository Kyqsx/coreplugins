package br.com.coreplugins.plots;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.bukkit.Material;

/**
 * Um bloco ou uma mistura de blocos com pesos (equivalente ao BlockBucket do PlotSquared).
 * Texto: "STONE" ou "STONE:50,ANDESITE:30,DIORITE:20" (sem peso = peso 1).
 * A escolha por posição é determinística (hash de x,y,z): o gerador e a limpeza dão sempre o mesmo resultado.
 */
public final class BlockMix {
    public static final int MAX_ENTRIES = 6;

    private final Material[] mats;
    private final int[] weights;
    private final int total;

    private BlockMix(Material[] mats, int[] weights) {
        this.mats = mats;
        this.weights = weights;
        int t = 0;
        for (int w : weights) t += w;
        this.total = t;
    }

    public static BlockMix of(Material m) {
        return new BlockMix(new Material[] {m}, new int[] {1});
    }

    /** Lê "A:50,B:50". Retorna fallback se nada for válido (só aceita materiais que são blocos). */
    public static BlockMix parse(String text, BlockMix fallback) {
        if (text == null || text.trim().isEmpty()) return fallback;
        List<Material> ms = new ArrayList<Material>();
        List<Integer> ws = new ArrayList<Integer>();
        for (String part : text.split(",")) {
            String p = part.trim();
            if (p.isEmpty()) continue;
            int weight = 1;
            int c = p.lastIndexOf(':');
            if (c > 0) {
                try {
                    weight = Integer.parseInt(p.substring(c + 1).trim());
                    p = p.substring(0, c).trim();
                } catch (NumberFormatException ignored) {
                    // não era peso (ex.: "minecraft:stone"): deixa como está
                }
            }
            Material m = Material.matchMaterial(p.toUpperCase(Locale.ROOT));
            if (m == null || !m.isBlock() || weight <= 0 || ms.size() >= MAX_ENTRIES) continue;
            int idx = ms.indexOf(m);
            if (idx >= 0) {
                ws.set(idx, ws.get(idx) + weight);
            } else {
                ms.add(m);
                ws.add(weight);
            }
        }
        if (ms.isEmpty()) return fallback;
        int[] w = new int[ws.size()];
        for (int i = 0; i < w.length; i++) w[i] = ws.get(i);
        return new BlockMix(ms.toArray(new Material[0]), w);
    }

    public boolean isSingle() { return mats.length == 1; }

    public Material first() { return mats[0]; }

    public List<Material> materials() {
        List<Material> l = new ArrayList<Material>();
        Collections.addAll(l, mats);
        return l;
    }

    public boolean contains(Material m) {
        for (Material x : mats) if (x == m) return true;
        return false;
    }

    /** Liga/desliga um material na mistura (pesos iguais). Nunca deixa a mistura vazia nem passa do limite. */
    public BlockMix toggle(Material m) {
        List<Material> l = materials();
        if (l.contains(m)) {
            if (l.size() == 1) return this;
            l.remove(m);
        } else if (l.size() < MAX_ENTRIES) {
            l.add(m);
        } else {
            return this;
        }
        int[] w = new int[l.size()];
        for (int i = 0; i < w.length; i++) w[i] = 1;
        return new BlockMix(l.toArray(new Material[0]), w);
    }

    /** Escolha determinística para a posição. */
    public Material pick(int x, int y, int z) {
        if (mats.length == 1) return mats[0];
        long h = x * 73428767L ^ y * 912931L ^ z * 42317861L;
        h ^= (h >>> 13);
        h *= 0x5bd1e995L;
        h ^= (h >>> 15);
        int r = (int) Math.floorMod(h, (long) total);
        for (int i = 0; i < mats.length; i++) {
            r -= weights[i];
            if (r < 0) return mats[i];
        }
        return mats[0];
    }

    /** Texto para o banco / config. Pesos iguais não são escritos. */
    public String serialize() {
        boolean equal = true;
        for (int w : weights) if (w != weights[0]) equal = false;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < mats.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(mats[i].name());
            if (!equal) sb.append(':').append(weights[i]);
        }
        return sb.toString();
    }

    /** Texto curto para lore de menu. */
    public String pretty() {
        if (mats.length == 1) return mats[0].name().toLowerCase(Locale.ROOT).replace('_', ' ');
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < mats.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(mats[i].name().toLowerCase(Locale.ROOT).replace('_', ' '));
            if (weights[i] != 1) sb.append(' ').append(weights[i] * 100 / total).append('%');
        }
        return sb.toString();
    }

    @Override public String toString() { return serialize(); }
}
