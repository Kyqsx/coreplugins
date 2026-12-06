package br.com.coreplugins.minas;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Uma mina: região, blocos com chance/preço e estado de reset. Só existe no modo MINA. */
final class Mina {

    static final class Bloco {
        final Material material;
        final int data;
        /** Chance em % de este bloco aparecer no reset (se a soma das chances não for 100, é proporcional). */
        final double chance;
        /** Preço na moeda da mina. */
        final double preco;
        /** Preços em outras economias (id da economia -> preço por bloco), pagos além do preço da moeda da mina. */
        final Map<String, Double> extras;

        Bloco(Material material, int data, double chance, double preco) {
            this(material, data, chance, preco, null);
        }

        Bloco(Material material, int data, double chance, double preco, Map<String, Double> extras) {
            this.material = material;
            this.data = data;
            this.chance = chance;
            this.preco = preco;
            Map<String, Double> copia = new LinkedHashMap<String, Double>();
            if (extras != null) {
                for (Map.Entry<String, Double> e : extras.entrySet()) {
                    if (e.getKey() != null && !e.getKey().trim().isEmpty() && e.getValue() != null && e.getValue() > 0D) {
                        copia.put(e.getKey().trim().toLowerCase(Locale.ROOT), e.getValue());
                    }
                }
            }
            this.extras = Collections.unmodifiableMap(copia);
        }

        Bloco comChance(double nova) {
            return new Bloco(material, data, nova, preco, extras);
        }

        Bloco comPreco(double novo) {
            return new Bloco(material, data, chance, novo, extras);
        }

        /** Define o preço numa economia extra; 0 (ou menos) remove. */
        Bloco comExtra(String id, double valor) {
            Map<String, Double> novo = new LinkedHashMap<String, Double>(extras);
            String k = id.trim().toLowerCase(Locale.ROOT);
            if (valor > 0D) {
                novo.put(k, valor);
            } else {
                novo.remove(k);
            }
            return new Bloco(material, data, chance, preco, novo);
        }

        /**
         * Formato no arquivo: MATERIAL:data;chance;preco[;economia=preco...]
         * (arquivos antigos tinham o "peso" no lugar da chance e não tinham as economias extras).
         */
        String serializar() {
            StringBuilder sb = new StringBuilder(material.name() + ":" + data + ";" + chance + ";" + preco);
            for (Map.Entry<String, Double> e : extras.entrySet()) {
                sb.append(';').append(e.getKey()).append('=').append(e.getValue());
            }
            return sb.toString();
        }

        static Bloco ler(String linha) {
            if (linha == null) {
                return null;
            }
            String[] partes = linha.split(";");
            if (partes.length < 2) {
                return null;
            }
            Compat.MatData md = Compat.parse(partes[0]);
            if (md == null) {
                return null;
            }
            try {
                double chance = Double.parseDouble(partes[1].trim().replace(',', '.'));
                double preco = partes.length > 2 && !partes[2].contains("=")
                        ? Double.parseDouble(partes[2].trim().replace(',', '.')) : 0D;
                // sem limite superior na leitura: minas antigas guardavam "pesos" (ex.: 500) e a proporção vale igual
                if (!(chance > 0D) || Double.isInfinite(chance) || !(preco >= 0D)) {
                    return null;
                }
                Map<String, Double> extras = new LinkedHashMap<String, Double>();
                for (int i = 2; i < partes.length; i++) {
                    int igual = partes[i].indexOf('=');
                    if (igual <= 0) {
                        continue;
                    }
                    try {
                        double v = Double.parseDouble(partes[i].substring(igual + 1).trim().replace(',', '.'));
                        if (v > 0D && !Double.isInfinite(v) && !Double.isNaN(v)) {
                            extras.put(partes[i].substring(0, igual), v);
                        }
                    } catch (NumberFormatException ignorado) {
                        // economia extra estragada: ignora só ela
                    }
                }
                return new Bloco(md.material, md.data, chance, preco, extras);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** Referência a uma recompensa do recompensas.yml: só o nome e a chance (em %) por bloco quebrado. */
    static final class Rec {
        final String nome;
        final double chance;

        Rec(String nome, double chance) {
            this.nome = nome;
            this.chance = chance;
        }

        /** Formato no arquivo: nome;chance */
        String serializar() {
            return nome + ";" + chance;
        }

        static Rec ler(String linha) {
            if (linha == null) {
                return null;
            }
            String[] partes = linha.split(";");
            if (partes.length < 2 || partes[0].trim().isEmpty()) {
                return null;
            }
            try {
                double chance = Double.parseDouble(partes[1].trim().replace(',', '.'));
                if (!(chance > 0D) || chance > 100D) {
                    return null;
                }
                return new Rec(partes[0].trim(), chance);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    final String nome;
    String display;
    String mundo;
    String permissao = "";
    String icone = "STONE";
    int iconeData;
    int nivel;
    int prioridade = 1;
    int tempoReset = 1800;
    int porcentagemReset = 70;
    boolean manutencao;
    boolean vendaAutomatica = true;
    /** Moeda em que os blocos são pagos: "auto" (detecta o coreEconomias) ou o id de uma economia detectada. */
    String moeda = "auto";

    int[] pos1;
    int[] pos2;

    boolean temSpawn;
    double sx, sy, sz;
    float yaw, pitch;

    final List<Bloco> blocos = new ArrayList<Bloco>();
    final List<Rec> recompensas = new ArrayList<Rec>();

    volatile int quebrados;
    volatile boolean resetando;
    volatile long proximoReset;

    Mina(String nome) {
        this.nome = nome;
        this.display = "&f" + nome;
    }

    boolean pronta() {
        return mundo != null && pos1 != null && pos2 != null && !blocos.isEmpty();
    }

    int minX() {
        return Math.min(pos1[0], pos2[0]);
    }

    int maxX() {
        return Math.max(pos1[0], pos2[0]);
    }

    int minY() {
        return Math.max(Compat.yMinimo(), Math.min(pos1[1], pos2[1]));
    }

    int maxY() {
        return Math.min(Compat.yMaximo(), Math.max(pos1[1], pos2[1]));
    }

    int minZ() {
        return Math.min(pos1[2], pos2[2]);
    }

    int maxZ() {
        return Math.max(pos1[2], pos2[2]);
    }

    long volume() {
        if (pos1 == null || pos2 == null) {
            return 0L;
        }
        return (long) (maxX() - minX() + 1) * (maxY() - minY() + 1) * (maxZ() - minZ() + 1);
    }

    boolean contem(Location l) {
        if (pos1 == null || pos2 == null || mundo == null || l == null || l.getWorld() == null) {
            return false;
        }
        if (!l.getWorld().getName().equals(mundo)) {
            return false;
        }
        int x = l.getBlockX();
        int y = l.getBlockY();
        int z = l.getBlockZ();
        return x >= minX() && x <= maxX() && y >= minY() && y <= maxY() && z >= minZ() && z <= maxZ();
    }

    /** Porcentagem já minerada (0 a 100). */
    double pct() {
        long v = volume();
        return v <= 0 ? 0D : Math.min(100D, quebrados * 100D / v);
    }

    /** Soma das chances dos blocos (o ideal é 100; se for outro valor o sorteio usa a proporção). */
    double chanceTotal() {
        double total = 0D;
        for (Bloco b : blocos) {
            total += b.chance;
        }
        return total;
    }

    Bloco sortear(double chanceTotal) {
        double r = ThreadLocalRandom.current().nextDouble() * chanceTotal;
        for (Bloco b : blocos) {
            r -= b.chance;
            if (r < 0D) {
                return b;
            }
        }
        return blocos.get(blocos.size() - 1);
    }

    /** Acha a definição do bloco quebrado (no legado compara o data também). */
    Bloco blocoDe(Material material, int data) {
        for (Bloco b : blocos) {
            if (b.material == material && (!Compat.legado() || b.data == data)) {
                return b;
            }
        }
        return null;
    }

    /** Posição do bloco na lista (mesmo material e, no legado, mesmo data) ou -1. */
    int indiceDe(Material material, int data) {
        for (int i = 0; i < blocos.size(); i++) {
            Bloco b = blocos.get(i);
            if (b.material == material && (!Compat.legado() || b.data == data)) {
                return i;
            }
        }
        return -1;
    }

    int indiceRec(String nomeRec) {
        for (int i = 0; i < recompensas.size(); i++) {
            if (recompensas.get(i).nome.equalsIgnoreCase(nomeRec)) {
                return i;
            }
        }
        return -1;
    }

    static String posTexto(int[] p) {
        return p == null ? "-" : p[0] + ", " + p[1] + ", " + p[2];
    }

    int jogadoresDentro() {
        int n = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (contem(p.getLocation())) {
                n++;
            }
        }
        return n;
    }

    Location spawnLocation() {
        World w = mundo == null ? null : Bukkit.getWorld(mundo);
        if (w == null) {
            return null;
        }
        if (temSpawn) {
            return new Location(w, sx, sy, sz, yaw, pitch);
        }
        if (pos1 != null && pos2 != null) {
            return new Location(w, (minX() + maxX()) / 2.0 + 0.5, maxY() + 1, (minZ() + maxZ()) / 2.0 + 0.5);
        }
        return w.getSpawnLocation();
    }
}
