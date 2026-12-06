package br.com.coreplugins.plots;

import java.sql.SQLException;

import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Todos os atributos de geração do mundo de terrenos (os mesmos do worlds.yml do PlotSquared):
 *   plot.size, road.width, road.offset.x/z, plot.height, road.height, wall.height,
 *   plot.filling, plot.floor, plot.bedrock, road.block, wall.filling, wall.block, wall.block_claimed,
 *   wall.place_top_block, plot.biome, world.min_gen_height, world.max_gen_height.
 * Os valores iniciais vêm do mundo.yml; o admin ajusta tudo em /plot > Administração > Criar mundo
 * e o resultado fica gravado no banco (não muda mais depois que o mundo existe).
 *
 * As funções interiorBlock/roadBlockAt/ringBlock são a fonte única da verdade: o gerador e a limpeza usam as mesmas.
 */
public final class WorldSpec {
    /** Limites do mundo normal no Spigot 1.20.4. */
    public static final int WORLD_MIN = -64;
    public static final int WORLD_MAX = 319;
    /** Espessura da camada de superfície logo abaixo do piso (ex.: terra sob a grama). */
    public static final int LAYER_DEPTH = 3;

    public static final int SIZE_MIN = 16, SIZE_MAX = 128;
    public static final int ROAD_MIN = 3, ROAD_MAX = 15;
    public static final int OFFSET_MIN = -64, OFFSET_MAX = 64;

    // geometria
    public int size = 42;
    public int road = 7;
    public int offX = 0;
    public int offZ = 0;
    // alturas (Y absoluto)
    public int plotY = 64;
    public int roadY = 64;
    public int wallY = 64;
    public int genMin = WORLD_MIN;
    public int genMax = WORLD_MAX;
    // blocos
    public BlockMix filling = BlockMix.of(Material.STONE);
    public BlockMix floor = BlockMix.of(Material.GRASS_BLOCK);
    /** Camada de superfície sob o piso; null = sem camada. */
    public BlockMix layer = BlockMix.of(Material.DIRT);
    public BlockMix roadBlock = BlockMix.of(Material.SMOOTH_STONE);
    public BlockMix wallFilling = BlockMix.of(Material.STONE);
    public BlockMix wallFree = BlockMix.of(Material.STONE_BRICK_SLAB);
    public BlockMix wallClaimed = BlockMix.of(Material.SANDSTONE_SLAB);
    // opções
    public boolean bedrock = true;
    public boolean placeTopBlock = true;
    public Biome biome = Biome.PLAINS;

    public WorldSpec copy() {
        WorldSpec s = new WorldSpec();
        s.size = size; s.road = road; s.offX = offX; s.offZ = offZ;
        s.plotY = plotY; s.roadY = roadY; s.wallY = wallY; s.genMin = genMin; s.genMax = genMax;
        s.filling = filling; s.floor = floor; s.layer = layer; s.roadBlock = roadBlock;
        s.wallFilling = wallFilling; s.wallFree = wallFree; s.wallClaimed = wallClaimed;
        s.bedrock = bedrock; s.placeTopBlock = placeTopBlock; s.biome = biome;
        return s;
    }

    /** Copia todos os valores de outro (usado ao editar o mundo vivo: o gerador guarda esta mesma instância). */
    public void assign(WorldSpec o) {
        size = o.size; road = o.road; offX = o.offX; offZ = o.offZ;
        plotY = o.plotY; roadY = o.roadY; wallY = o.wallY; genMin = o.genMin; genMax = o.genMax;
        filling = o.filling; floor = o.floor; layer = o.layer; roadBlock = o.roadBlock;
        wallFilling = o.wallFilling; wallFree = o.wallFree; wallClaimed = o.wallClaimed;
        bedrock = o.bedrock; placeTopBlock = o.placeTopBlock; biome = o.biome;
    }

    /** Mesma grade (tamanho, rua e deslocamento)? Se não, os terrenos mudam de lugar. */
    public boolean sameGeometry(WorldSpec o) {
        return size == o.size && road == o.road && offX == o.offX && offZ == o.offZ;
    }

    /** Coloca todos os valores dentro dos limites válidos (a ordem importa: primeiro min/max de geração). */
    public WorldSpec normalize() {
        size = clamp(size, SIZE_MIN, SIZE_MAX);
        road = clamp(road, ROAD_MIN, ROAD_MAX);
        offX = clamp(offX, OFFSET_MIN, OFFSET_MAX);
        offZ = clamp(offZ, OFFSET_MIN, OFFSET_MAX);
        genMin = clamp(genMin, WORLD_MIN, WORLD_MAX - 32);
        genMax = clamp(genMax, genMin + 32, WORLD_MAX);
        plotY = clamp(plotY, genMin + 2, genMax - 2);
        roadY = clamp(roadY, genMin + 2, genMax - 2);
        wallY = clamp(wallY, genMin + 2, genMax - 2);
        if (biome == null) biome = Biome.PLAINS;
        return this;
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    /** Maior Y em que a geração coloca algo; acima disso é sempre ar. */
    public int topY() { return Math.max(plotY, Math.max(roadY, wallY + 1)); }

    // ------------------------------------------------------------------ blocos por posição

    /** Dentro do terreno. */
    public Material interiorBlock(int x, int y, int z) {
        if (y < genMin || y > topY()) return Material.AIR;
        if (y == genMin && bedrock) return Material.BEDROCK;
        if (y < plotY) {
            if (layer != null && y >= plotY - LAYER_DEPTH) return layer.pick(x, y, z);
            return filling.pick(x, y, z);
        }
        if (y == plotY) return floor.pick(x, y, z);
        return Material.AIR;
    }

    /** Coluna de rua (sem muro). */
    public Material roadBlockAt(int x, int y, int z) {
        if (y < genMin || y > topY()) return Material.AIR;
        if (y == genMin && bedrock) return Material.BEDROCK;
        if (y < roadY) return filling.pick(x, y, z);
        if (y == roadY) return roadBlock.pick(x, y, z);
        return Material.AIR;
    }

    /** Anel de muro em volta do terreno (antes de ser adquirido). */
    public Material ringBlock(int x, int y, int z) {
        if (y < genMin || y > topY()) return Material.AIR;
        if (y == genMin && bedrock) return Material.BEDROCK;
        if (y <= wallY) return wallFilling.pick(x, y, z);
        if (y == wallY + 1 && placeTopBlock) return wallFree.pick(x, y, z);
        return Material.AIR;
    }

    /** Y onde fica o bloco de topo do muro. */
    public int wallTopY() { return wallY + 1; }

    // ------------------------------------------------------------------ config.yml

    /** Valores iniciais: lê o mundo.yml. */
    public static WorldSpec fromConfig(ConfigurationSection c) {
        WorldSpec s = new WorldSpec();
        ConfigurationSection b = c.getConfigurationSection("blocos");
        s.size = c.getInt("tamanho-plot", 42);
        s.road = c.getInt("largura-rua", 7);
        s.offX = c.getInt("deslocamento-x", 0);
        s.offZ = c.getInt("deslocamento-z", 0);
        s.plotY = c.getInt("altura-chao", 64);
        s.roadY = c.getInt("altura-rua", s.plotY);
        s.wallY = c.getInt("altura-muro", s.plotY);
        s.genMin = c.getInt("altura-min-geracao", WORLD_MIN);
        s.genMax = c.getInt("altura-max-geracao", WORLD_MAX);
        s.bedrock = c.getBoolean("bedrock", true);
        s.placeTopBlock = c.getBoolean("topo-do-muro", true);
        s.biome = biome(c.getString("bioma", "PLAINS"));
        s.filling = mix(b, "base", s.filling);
        s.floor = mix(b, "chao", s.floor);
        String layerTxt = b == null ? "DIRT" : b.getString("camada", "DIRT");
        s.layer = layerTxt == null || layerTxt.trim().isEmpty() ? null : BlockMix.parse(layerTxt, null);
        s.roadBlock = mix(b, "rua", s.roadBlock);
        s.wallFilling = mix(b, "muro-enchimento", s.wallFilling);
        s.wallFree = mix(b, "muro-livre", s.wallFree);
        s.wallClaimed = mix(b, "muro-ocupado", s.wallClaimed);
        return s.normalize();
    }

    private static BlockMix mix(ConfigurationSection b, String key, BlockMix def) {
        return b == null ? def : BlockMix.parse(b.getString(key), def);
    }

    public static Biome biome(String name) {
        try {
            return Biome.valueOf(name.trim().toUpperCase());
        } catch (Exception ex) {
            return Biome.PLAINS;
        }
    }

    // ------------------------------------------------------------------ banco (tabela meta)

    private static String m(Database db, String k) throws SQLException { return db.meta("mundo." + k); }

    private static int i(String v, int def) {
        try {
            return v == null ? def : Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static BlockMix bm(String v, BlockMix def) { return v == null ? def : BlockMix.parse(v, def); }

    /**
     * Lê o mundo gravado no banco. null = ainda não foi criado.
     * Mundos criados por versões antigas (só tamanho/rua/altura gravados) mantêm o visual de antes
     * e são migrados para o formato novo na hora.
     */
    public static WorldSpec load(ConfigurationSection cfg, Database db) throws SQLException {
        String size = m(db, "tamanho");
        if (size == null) return null;
        WorldSpec s = fromConfig(cfg);
        s.size = i(size, s.size);
        s.road = i(m(db, "rua"), s.road);
        s.plotY = i(m(db, "altura"), s.plotY);
        if ("2".equals(m(db, "v"))) {
            s.offX = i(m(db, "offx"), 0);
            s.offZ = i(m(db, "offz"), 0);
            s.roadY = i(m(db, "altura-rua"), s.plotY);
            s.wallY = i(m(db, "altura-muro"), s.plotY);
            s.genMin = i(m(db, "gen-min"), WORLD_MIN);
            s.genMax = i(m(db, "gen-max"), WORLD_MAX);
            s.filling = bm(m(db, "bl-enchimento"), s.filling);
            s.floor = bm(m(db, "bl-piso"), s.floor);
            String layer = m(db, "bl-camada");
            if (layer != null) s.layer = layer.isEmpty() ? null : BlockMix.parse(layer, null);
            s.roadBlock = bm(m(db, "bl-rua"), s.roadBlock);
            s.wallFilling = bm(m(db, "bl-muro-enchimento"), s.wallFilling);
            s.wallFree = bm(m(db, "bl-muro-livre"), s.wallFree);
            s.wallClaimed = bm(m(db, "bl-muro-ocupado"), s.wallClaimed);
            s.bedrock = !"0".equals(m(db, "bedrock"));
            s.placeTopBlock = !"0".equals(m(db, "topo-muro"));
            String bio = m(db, "bioma");
            if (bio != null) s.biome = biome(bio);
            return s.normalize();
        }
        // mundo antigo: muro de rua com o mesmo bloco da rua, tudo na altura do chão
        s.offX = 0;
        s.offZ = 0;
        s.roadY = s.plotY;
        s.wallY = s.plotY;
        s.wallFilling = s.roadBlock;
        s.normalize();
        s.save(db);
        return s;
    }

    private static void put(Database db, String k, String v) throws SQLException { db.setMeta("mundo." + k, v); }

    private static String mixText(BlockMix mix, String name) {
        String t = mix.serialize();
        if (t.length() > 250) return mix.first().name(); // coluna do banco é VARCHAR(255)
        return t;
    }

    public void save(Database db) throws SQLException {
        put(db, "tamanho", String.valueOf(size));
        put(db, "rua", String.valueOf(road));
        put(db, "altura", String.valueOf(plotY));
        put(db, "offx", String.valueOf(offX));
        put(db, "offz", String.valueOf(offZ));
        put(db, "altura-rua", String.valueOf(roadY));
        put(db, "altura-muro", String.valueOf(wallY));
        put(db, "gen-min", String.valueOf(genMin));
        put(db, "gen-max", String.valueOf(genMax));
        put(db, "bl-enchimento", mixText(filling, "enchimento"));
        put(db, "bl-piso", mixText(floor, "piso"));
        // valor vazio não pode ser NULL na coluna: "" significa "sem camada"
        put(db, "bl-camada", layer == null ? "" : mixText(layer, "camada"));
        put(db, "bl-rua", mixText(roadBlock, "rua"));
        put(db, "bl-muro-enchimento", mixText(wallFilling, "muro-enchimento"));
        put(db, "bl-muro-livre", mixText(wallFree, "muro-livre"));
        put(db, "bl-muro-ocupado", mixText(wallClaimed, "muro-ocupado"));
        put(db, "bedrock", bedrock ? "1" : "0");
        put(db, "topo-muro", placeTopBlock ? "1" : "0");
        put(db, "bioma", biome.name());
        put(db, "v", "2"); // por último: só vale como "completo" se tudo acima foi gravado
    }
}
